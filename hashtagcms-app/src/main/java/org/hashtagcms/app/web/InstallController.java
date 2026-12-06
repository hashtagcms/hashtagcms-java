package org.hashtagcms.app.web;

import jakarta.servlet.http.HttpServletRequest;
import org.flywaydb.core.Flyway;
import org.hashtagcms.app.install.AdminAccountProvisioner;
import org.hashtagcms.app.install.SeedLoader;
import org.hashtagcms.core.db.CmsMigrations;
import org.hashtagcms.core.repo.jparepos.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Browser-based installer: the Java counterpart of the PHP {@code Installer\InstallController}.
 *
 * <p>{@code GET /install} serves the same wizard as PHP: when the tables are missing it
 * creates the schema and loads the CMS data, then asks for the site (title, name, domain,
 * context) and the first admin (name, email, password). {@code POST /install/save}
 * applies them to site 1 and creates the admin. The installer stays open only while no
 * Staff account exists; after that every endpoint returns 403 and {@code GET /install}
 * redirects to the site. It is reachable before login ({@code /install/**} is outside
 * {@code /admin/**}).</p>
 *
 * <p><b>Install code.</b> Until an admin exists anyone who can reach the server could finish
 * the install, so every action needs a one-time install code, sent as the
 * {@code X-Install-Code} header or the {@code install_code} parameter. The code is written
 * to the server log at startup (and when the wizard is opened) while the site is not
 * installed. Set {@code htcms.installer.code} ({@code HTCMS_INSTALLER_CODE}) to choose it,
 * for example when several instances share one database; otherwise each start makes a new
 * random one.</p>
 *
 * <p><b>Switch.</b> {@code htcms.installer.enabled=false} ({@code HTCMS_INSTALLER_ENABLED})
 * removes the installer entirely; install with {@code ./htcms cms:install} instead.</p>
 *
 * <p>PHP's {@code runPublish} (publishing package assets) has no Java analogue (assets ship
 * inside the JARs), so it is a no-op here.</p>
 */
@RestController
@RequestMapping("/install")
@ConditionalOnProperty(name = "htcms.installer.enabled", havingValue = "true", matchIfMissing = true)
public class InstallController {

    /** Writes the install code to the local log only: never shipped to Graylog/Last9. */
    private static final org.slf4j.Logger codeLog = org.slf4j.LoggerFactory.getLogger(
            org.hashtagcms.core.logging.LogShipper.LOCAL_ONLY_LOGGER + ".installer");
    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    static final String CODE_HEADER = "X-Install-Code";

    static final int MIN_ADMIN_PASSWORD_LENGTH = 8;
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final String STATE_PLACEHOLDER = "/*__INSTALL_STATE__*/null";

    private final DataSource dataSource;
    private final ObjectMapper objectMapper;
    private final UserRepository userRepository;

    @Value("${htcms.security.bcrypt-rounds:${BCRYPT_ROUNDS:12}}")
    private int bcryptRounds;

    /** Site context the frontend is configured for ({@code htcms.frontend.site}). */
    @Value("${htcms.frontend.site:}")
    private String configuredContext = "";

    @Autowired(required = false)
    private CacheManager cacheManager;

    /** The one-time code every installer action needs. */
    private String installCode = generateCode();

    /** A fixed install code from {@code htcms.installer.code}; blank keeps the random one. */
    @Value("${htcms.installer.code:}")
    void setConfiguredCode(String code) {
        if (code != null && !code.isBlank()) {
            this.installCode = code.trim();
        }
    }

    static String generateCode() {
        SecureRandom random = new SecureRandom();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 12; i++) {
            if (i > 0 && i % 4 == 0) {
                sb.append('-');
            }
            sb.append(CODE_ALPHABET.charAt(random.nextInt(CODE_ALPHABET.length())));
        }
        return sb.toString();
    }

    /** Writes the install code to the log when the app starts on a site that is not installed. */
    @EventListener(ApplicationReadyEvent.class)
    public void announceCode() {
        Map<String, Object> status = statusMap();
        if (Boolean.TRUE.equals(status.get("connected")) && !Boolean.TRUE.equals(status.get("installed"))) {
            logCode();
        }
    }

    private void logCode() {
        codeLog.warn("HashtagCMS is not installed yet. Open /install in your browser and enter this install code: {}", installCode);
    }

    /** Constant-time check of the code a request carries; normalises case, spaces and dashes. */
    boolean codeMatches(String given) {
        if (given == null) {
            return false;
        }
        byte[] a = normalise(given).getBytes(StandardCharsets.UTF_8);
        byte[] b = normalise(installCode).getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(a, b);
    }

    private static String normalise(String code) {
        return code.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
    }

    private void requireCode(String header, String param) {
        if (!codeMatches(header != null && !header.isBlank() ? header : param)) {
            throw new InstallerLocked(false, "The install code is missing or wrong. It is printed in the server log.");
        }
    }

    public InstallController(DataSource dataSource, ObjectMapper objectMapper, UserRepository userRepository) {
        this.dataSource = dataSource;
        this.objectMapper = objectMapper;
        this.userRepository = userRepository;
    }

    private PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(BCryptPasswordEncoder.BCryptVersion.$2Y, bcryptRounds);
    }

    /** PHP: {@code index}. The install wizard, or a redirect to the site once installed. */
    @GetMapping(produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> index(HttpServletRequest request) throws Exception {
        Map<String, Object> status = statusMap();
        boolean connected = Boolean.TRUE.equals(status.get("connected"));
        String base = request.getContextPath() == null ? "" : request.getContextPath();
        if (connected && Boolean.TRUE.equals(status.get("installed"))) {
            return ResponseEntity.status(HttpStatus.FOUND)
                    .header(HttpHeaders.LOCATION, base + "/").build();
        }

        if (connected) {
            logCode();
        }
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("connected", connected);
        state.put("installUrl", base + "/install");
        state.put("siteUrl", base + "/");
        state.put("loginUrl", base + "/login");
        boolean ready = connected && siteDataExists();
        state.put("needsDbSetup", connected && !ready);
        state.put("siteInfo", siteInfo(request, ready));
        state.put("configuredContext", configuredContext);

        String json = objectMapper.writeValueAsString(state).replace("</", "<\\/");
        String html = new String(new ClassPathResource("installer/index.html").getInputStream().readAllBytes(),
                StandardCharsets.UTF_8).replace(STATE_PLACEHOLDER, json);
        return ResponseEntity.ok()
                .contentType(MediaType.TEXT_HTML)
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(html);
    }

    /** PHP: {@code status}. JSON connection and installed flags. */
    @GetMapping("/status")
    public ResponseEntity<?> status() {
        return ResponseEntity.ok(statusMap());
    }

    /** Checks an install code, so the wizard can ask for it before doing anything. */
    @PostMapping("/verify")
    public ResponseEntity<?> verify(@RequestHeader(value = CODE_HEADER, required = false) String header,
                                    @RequestParam(value = "install_code", required = false) String param) {
        ensureNotInstalled();
        requireCode(header, param);
        return ResponseEntity.ok(Map.of("success", true));
    }

    /** PHP: {@code runMigrate}. Applies the bundled Flyway migrations. */
    @PostMapping("/migrate")
    public ResponseEntity<?> runMigrate(@RequestHeader(value = CODE_HEADER, required = false) String header,
                                        @RequestParam(value = "install_code", required = false) String param) {
        ensureNotInstalled();
        requireCode(header, param);
        try {
            int n = migrate();
            return ResponseEntity.ok(Map.of("success", true, "step", "migrate", "migrationsExecuted", n,
                    "message", "Schema is up to date."));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(Map.of("success", false, "step", "migrate",
                    "message", String.valueOf(e.getMessage())));
        }
    }

    /** PHP: {@code runSeed}. Seeds from classpath:db/seed/*.json (skips populated tables unless force). */
    @PostMapping("/seed")
    public ResponseEntity<?> runSeed(@RequestParam(defaultValue = "false") boolean force,
                                     @RequestHeader(value = CODE_HEADER, required = false) String header,
                                     @RequestParam(value = "install_code", required = false) String param,
                                     HttpServletRequest request) {
        ensureNotInstalled();
        requireCode(header, param);
        try {
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("step", "seed");
            out.putAll(seed(force));
            if (request != null) {
                out.put("siteInfo", siteInfo(request, siteDataExists()));
            }
            return ResponseEntity.ok(out);
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(Map.of("success", false, "step", "seed",
                    "message", String.valueOf(e.getMessage())));
        }
    }

    /** PHP: {@code runPublish}. A no-op in Java (assets ship in the JARs). */
    @PostMapping("/publish")
    public ResponseEntity<?> runPublish() {
        return ResponseEntity.ok(Map.of("success", true, "step", "publish",
                "message", "Assets are bundled in the JARs; nothing to publish."));
    }

    /** Migrate then seed in one call. */
    @PostMapping("/run")
    public ResponseEntity<?> runInstall(@RequestParam(defaultValue = "false") boolean force,
                                        @RequestHeader(value = CODE_HEADER, required = false) String header,
                                        @RequestParam(value = "install_code", required = false) String param) {
        ensureNotInstalled();
        requireCode(header, param);
        try {
            int migrations = migrate();
            Map<String, Object> seed = seed(force);
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("success", true);
            out.put("migrationsExecuted", migrations);
            out.putAll(seed);
            return ResponseEntity.ok(out);
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(Map.of("success", false, "message", String.valueOf(e.getMessage())));
        }
    }

    /**
     * PHP: {@code save}. Applies the site details to site 1 and creates the first admin.
     *
     * <p>Takes the PHP field names ({@code site_name}, {@code site_title}, {@code site_domain},
     * {@code site_context}, {@code name}, {@code user_email}, {@code user_password}); the older
     * {@code adminEmail} / {@code adminPassword} still work and then only the admin is set.
     * Invalid input answers 400 with {@code errors} keyed by field.</p>
     */
    @PostMapping("/save")
    public synchronized ResponseEntity<?> save(@RequestHeader(value = CODE_HEADER, required = false) String header,
                                               @RequestParam Map<String, String> params) {
        ensureNotInstalled();
        requireCode(header, params.get("install_code"));
        String email = first(params, "user_email", "adminEmail");
        String password = first(params, "user_password", "adminPassword");
        String name = first(params, "name");
        String siteName = first(params, "site_name");
        String siteTitle = first(params, "site_title");
        String siteDomain = first(params, "site_domain");
        String siteContext = first(params, "site_context");
        boolean withSite = !(siteName.isEmpty() && siteTitle.isEmpty() && siteDomain.isEmpty() && siteContext.isEmpty());

        Map<String, String> errors = new LinkedHashMap<>();
        if (withSite) {
            check(errors, "site_title", siteTitle, 255);
            check(errors, "site_name", siteName, 100);
            check(errors, "site_domain", siteDomain, 255);
            check(errors, "site_context", siteContext, 40);
            check(errors, "name", name, 255);
        }
        if (email.isEmpty()) {
            errors.put("user_email", "The email is required.");
        } else if (email.length() > 255 || !EMAIL.matcher(email).matches()) {
            errors.put("user_email", "Enter a valid email address.");
        }
        if (password.isEmpty()) {
            errors.put("user_password", "The password is required.");
        } else if (password.length() < MIN_ADMIN_PASSWORD_LENGTH) {
            errors.put("user_password", "The password must be at least " + MIN_ADMIN_PASSWORD_LENGTH + " characters.");
        }
        if (!errors.isEmpty()) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("success", false);
            body.put("message", errors.values().iterator().next());
            body.put("errors", errors);
            return ResponseEntity.badRequest().body(body);
        }

        try {
            JdbcTemplate jdbc = new JdbcTemplate(dataSource);
            if (withSite) {
                if (!siteDataExists()) {
                    return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("success", false,
                            "message", "Set up the database first (POST /install/run)."));
                }
                // Site first, admin last: the admin is what closes the installer, so a failure
                // here leaves it open for another try.
                jdbc.update("UPDATE sites SET name = ?, domain = ?, context = ?, updated_at = CURRENT_TIMESTAMP WHERE id = 1",
                        siteName, siteDomain, siteContext);
                jdbc.update("UPDATE site_langs SET title = ?, updated_at = CURRENT_TIMESTAMP WHERE site_id = 1", siteTitle);
                jdbc.update("UPDATE site_props SET value = '1', updated_at = CURRENT_TIMESTAMP "
                        + "WHERE site_id = 1 AND name = 'site_installed'");
            }
            AdminAccountProvisioner.Result r = AdminAccountProvisioner.provision(
                    userRepository, jdbc, passwordEncoder(), name, email, password);
            clearCaches();

            Map<String, Object> body = new LinkedHashMap<>();
            body.put("success", true);
            body.put("isInstalled", true);
            body.put("message", (r.created() ? "Admin account created" : "Admin password reset") + " for " + r.email());
            boolean contextChanged = withSite && !configuredContext.isBlank() && !configuredContext.equals(siteContext);
            body.put("contextChanged", contextChanged);
            if (contextChanged) {
                body.put("siteContext", siteContext);
            }
            return ResponseEntity.ok(body);
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(Map.of("success", false, "message", String.valueOf(e.getMessage())));
        }
    }

    private static String first(Map<String, String> params, String... keys) {
        for (String k : keys) {
            String v = params.get(k);
            if (v != null && !v.isBlank()) {
                return v.trim();
            }
        }
        return "";
    }

    private static void check(Map<String, String> errors, String field, String value, int max) {
        if (value.isEmpty()) {
            errors.put(field, "This field is required.");
        } else if (value.length() > max) {
            errors.put(field, "Use at most " + max + " characters.");
        }
    }

    private void clearCaches() {
        if (cacheManager == null) {
            return;
        }
        for (String n : cacheManager.getCacheNames()) {
            try {
                Cache cache = cacheManager.getCache(n);
                if (cache != null) {
                    cache.clear();
                }
            } catch (RuntimeException ignored) {
                // a cache that cannot be cleared (Redis down) only delays the new site name
            }
        }
    }

    /** Refusal of an installer action: the site is installed, or the install code is wrong. */
    static final class InstallerLocked extends ResponseStatusException {
        final boolean installed;

        InstallerLocked(boolean installed, String message) {
            super(HttpStatus.FORBIDDEN, message);
            this.installed = installed;
        }
    }

    /** Answers a refusal as JSON the wizard can read (Spring's error page drops the message). */
    @ExceptionHandler(InstallerLocked.class)
    public ResponseEntity<Map<String, Object>> locked(InstallerLocked e) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", false);
        body.put("installed", e.installed);
        body.put("message", e.getReason());
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(body);
    }

    private void ensureNotInstalled() {
        if (Boolean.TRUE.equals(statusMap().get("installed"))) {
            throw new InstallerLocked(true,
                    "HashtagCMS is already installed; the HTTP installer is disabled. Use ./htcms cms:* commands for maintenance.");
        }
    }

    private Map<String, Object> statusMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        boolean connected = false;
        // Fail closed: anything other than "connected, and the users table is missing or has
        // no Staff account" counts as installed, so a database hiccup can't reopen the installer.
        boolean installed = true;
        try (Connection c = dataSource.getConnection()) {
            connected = true;
            installed = hasStaffUser(c);
        } catch (Exception ignored) { }
        m.put("connected", connected);
        m.put("installed", installed);
        return m;
    }

    /** True when the schema exists and site 1 has been seeded. */
    private boolean siteDataExists() {
        try (Connection c = dataSource.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM sites WHERE id = 1");
             ResultSet rs = ps.executeQuery()) {
            return rs.next() && rs.getLong(1) > 0;
        } catch (Exception e) {
            return false;
        }
    }

    /** Values to prefill the site form with: the seeded site, and this request's host as domain. */
    private Map<String, Object> siteInfo(HttpServletRequest request, boolean seeded) {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("name", "");
        info.put("title", "");
        info.put("context", configuredContext.isBlank() ? UUID.randomUUID().toString() : configuredContext);
        String port = (request.getServerPort() == 80 && "http".equals(request.getScheme()))
                || (request.getServerPort() == 443 && "https".equals(request.getScheme()))
                ? "" : ":" + request.getServerPort();
        info.put("domain", request.getScheme() + "://" + request.getServerName() + port);
        if (seeded) {
            try {
                JdbcTemplate jdbc = new JdbcTemplate(dataSource);
                jdbc.query("SELECT name FROM sites WHERE id = 1", rs -> { info.put("name", rs.getString(1)); });
                jdbc.query("SELECT title FROM site_langs WHERE site_id = 1 ORDER BY lang_id",
                        rs -> { if ("".equals(info.get("title"))) info.put("title", rs.getString(1)); });
            } catch (Exception ignored) {
                // prefill is a convenience
            }
        }
        return info;
    }

    /**
     * Installed means an administrator exists: at least one Staff user. Visitors who register
     * on the frontend before the admin is created don't count. A missing users table (schema
     * not migrated yet) means not installed; any other error is treated as installed.
     */
    static boolean hasStaffUser(Connection c) {
        try (PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM users WHERE user_type = 'Staff'");
             ResultSet rs = ps.executeQuery()) {
            return rs.next() && rs.getLong(1) > 0;
        } catch (java.sql.SQLException e) {
            // A missing users table (schema not migrated yet) is SQL state class 42 on every
            // supported database: MySQL 42S02, PostgreSQL 42P01. SQLite sends no SQL state, only
            // the message "no such table".
            if (e instanceof java.sql.SQLSyntaxErrorException
                    || (e.getSQLState() != null && e.getSQLState().startsWith("42"))
                    || (e.getMessage() != null && e.getMessage().contains("no such table"))) {
                return false;
            }
            return true;
        } catch (Exception other) {
            return true;
        }
    }

    private int migrate() {
        Flyway flyway = CmsMigrations.flyway(dataSource);
        return flyway.migrate().migrationsExecuted;
    }

    private Map<String, Object> seed(boolean force) throws Exception {
        List<SeedLoader.TableResult> results = new SeedLoader(dataSource, objectMapper)
                .load(SeedLoader.bundledSeeds(), force);
        List<String> details = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        for (SeedLoader.TableResult r : results) {
            if (r.error() != null) {
                errors.add(r.table() + ": " + r.error());
            } else if (!r.skipped() && r.rows() > 0) {
                details.add(r.table() + " (" + r.rows() + " rows)");
            }
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("success", errors.isEmpty());
        out.putAll(SeedLoader.totals(results));
        out.put("details", details);
        if (!errors.isEmpty()) {
            out.put("errors", errors);
        }
        return out;
    }
}
