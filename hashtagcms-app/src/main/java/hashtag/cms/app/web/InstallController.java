package hashtag.cms.app.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import hashtag.cms.core.repo.jparepos.UserRepository;
import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import hashtag.cms.app.install.AdminAccountProvisioner;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.*;

/**
 * Browser-based installer — Java counterpart of the PHP {@code Installer\InstallController}.
 * Wraps the same steps as the {@code cms:install} CLI (Flyway schema + JSON seeding +
 * admin creation) behind HTTP endpoints, plus a minimal status page. Reachable pre-auth
 * ({@code /install/**} is not under {@code /admin/**}).
 *
 * <p>PHP's {@code runPublish} (publishing package assets) has no Java analogue — assets
 * ship inside the JARs — so it is a no-op here.</p>
 */
@RestController
@RequestMapping("/install")
public class InstallController {

    static final int MIN_ADMIN_PASSWORD_LENGTH = 8;

    private final DataSource dataSource;
    private final ObjectMapper objectMapper;
    private final UserRepository userRepository;

    @Value("${htcms.security.bcrypt-rounds:${BCRYPT_ROUNDS:12}}")
    private int bcryptRounds;

    public InstallController(DataSource dataSource, ObjectMapper objectMapper, UserRepository userRepository) {
        this.dataSource = dataSource;
        this.objectMapper = objectMapper;
        this.userRepository = userRepository;
    }

    private PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(BCryptPasswordEncoder.BCryptVersion.$2Y, bcryptRounds);
    }

    /** Minimal install landing page showing status and the available actions. */
    @GetMapping(produces = "text/html")
    public String index() {
        Map<String, Object> s = statusMap();
        return "<!doctype html><html><head><meta charset='utf-8'><title>HashtagCMS Installer</title>"
                + "<style>body{font-family:system-ui;margin:3rem auto;max-width:640px}code{background:#f4f4f5;padding:.1rem .3rem;border-radius:4px}"
                + ".ok{color:#1b7a3d}.no{color:#b02a2a}</style></head><body>"
                + "<h1>HashtagCMS — Installer</h1>"
                + "<p>Database connected: <b class='" + (Boolean.TRUE.equals(s.get("connected")) ? "ok'>yes" : "no'>no") + "</b></p>"
                + "<p>Installed: <b class='" + (Boolean.TRUE.equals(s.get("installed")) ? "ok'>yes" : "no'>no") + "</b></p>"
                + "<h3>Steps</h3><ul>"
                + "<li><code>POST /install/migrate</code> — create/upgrade schema (Flyway)</li>"
                + "<li><code>POST /install/seed</code> — seed bundled data</li>"
                + "<li><code>POST /install/run</code> — migrate + seed</li>"
                + "<li><code>POST /install/save</code> — create admin (params: adminEmail, adminPassword)</li>"
                + "<li><code>GET /install/status</code> — JSON status</li></ul>"
                + "</body></html>";
    }

    /** PHP: {@code status} — JSON connection + installed flags. */
    @GetMapping("/status")
    public ResponseEntity<?> status() {
        return ResponseEntity.ok(statusMap());
    }

    /** PHP: {@code runMigrate} — apply the bundled Flyway migrations. */
    @PostMapping("/migrate")
    public ResponseEntity<?> runMigrate() {
        ensureNotInstalled();
        try {
            int n = migrate();
            return ResponseEntity.ok(Map.of("success", true, "migrationsExecuted", n, "message", "Schema is up to date."));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(Map.of("success", false, "message", e.getMessage()));
        }
    }

    /** PHP: {@code runSeed} — seed from classpath:db/seed/*.json (skips populated tables unless force). */
    @PostMapping("/seed")
    public ResponseEntity<?> runSeed(@RequestParam(defaultValue = "false") boolean force) {
        ensureNotInstalled();
        try {
            return ResponseEntity.ok(seed(force));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(Map.of("success", false, "message", e.getMessage()));
        }
    }

    /** PHP: {@code runPublish} — no-op in Java (assets ship in the JARs). */
    @PostMapping("/publish")
    public ResponseEntity<?> runPublish() {
        return ResponseEntity.ok(Map.of("success", true, "message", "Assets are bundled in the JARs; nothing to publish."));
    }

    /** PHP: {@code runInstall} — migrate then seed in one call. */
    @PostMapping("/run")
    public ResponseEntity<?> runInstall(@RequestParam(defaultValue = "false") boolean force) {
        ensureNotInstalled();
        try {
            int migrations = migrate();
            Map<String, Object> seed = seed(force);
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("success", true);
            out.put("migrationsExecuted", migrations);
            out.putAll(seed);
            return ResponseEntity.ok(out);
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(Map.of("success", false, "message", e.getMessage()));
        }
    }

    /** PHP: {@code save} — create/reset the admin (Staff) user. */
    @PostMapping("/save")
    public ResponseEntity<?> save(@RequestParam String adminEmail, @RequestParam String adminPassword) {
        ensureNotInstalled();
        if (adminEmail.isBlank() || adminPassword.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", "adminEmail and adminPassword are required"));
        }
        if (adminPassword.length() < MIN_ADMIN_PASSWORD_LENGTH) {
            return ResponseEntity.badRequest().body(Map.of("success", false,
                    "message", "adminPassword must be at least " + MIN_ADMIN_PASSWORD_LENGTH + " characters"));
        }
        try {
            AdminAccountProvisioner.Result r = AdminAccountProvisioner.provision(
                    userRepository, new JdbcTemplate(dataSource), passwordEncoder(), adminEmail, adminPassword);
            return ResponseEntity.ok(Map.of("success", true,
                    "message", (r.created() ? "Admin account created" : "Admin password reset") + " for " + r.email()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(Map.of("success", false, "message", e.getMessage()));
        }
    }

    private void ensureNotInstalled() {
        if (Boolean.TRUE.equals(statusMap().get("installed"))) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.FORBIDDEN,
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

    /**
     * Installed means an administrator exists: at least one Staff user. Visitors who register
     * on the frontend before the admin is created don't count. A missing users table (schema
     * not migrated yet) means not installed; any other error is treated as installed.
     */
    static boolean hasStaffUser(Connection c) {
        try (PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM users WHERE user_type = 'Staff'");
             ResultSet rs = ps.executeQuery()) {
            return rs.next() && rs.getLong(1) > 0;
        } catch (java.sql.SQLSyntaxErrorException tableMissing) {
            return false;
        } catch (Exception other) {
            return true;
        }
    }

    private int migrate() {
        Flyway flyway = Flyway.configure().dataSource(dataSource)
                .locations("classpath:db/migration").baselineOnMigrate(true).load();
        return flyway.migrate().migrationsExecuted;
    }

    private Map<String, Object> seed(boolean force) throws Exception {
        Resource[] seeds = new PathMatchingResourcePatternResolver().getResources("classpath*:db/seed/*.json");
        int seeded = 0, skipped = 0, totalRows = 0;
        List<String> details = new ArrayList<>();
        for (Resource res : seeds) {
            String file = res.getFilename();
            if (file == null) continue;
            String table = file.replaceFirst("\\.json$", "");
            if (!table.matches("[A-Za-z0-9_]+")) continue;
            if (!force && rowCount(table) > 0) { skipped++; continue; }
            List<Map<String, Object>> rows;
            try (var in = res.getInputStream()) {
                rows = objectMapper.readValue(in, objectMapper.getTypeFactory().constructCollectionType(List.class, Map.class));
            }
            if (rows.isEmpty()) continue;
            int n = insertRows(table, rows);
            totalRows += n; seeded++;
            details.add(table + " (" + n + " rows)");
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("success", true);
        out.put("seededTables", seeded);
        out.put("skippedTables", skipped);
        out.put("totalRows", totalRows);
        out.put("details", details);
        return out;
    }

    private long rowCount(String table) throws Exception {
        try (Connection c = dataSource.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM " + table);
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getLong(1) : 0L;
        }
    }

    private int insertRows(String table, List<Map<String, Object>> rows) throws Exception {
        List<String> cols = new ArrayList<>(rows.get(0).keySet());
        String sql = "INSERT INTO " + table + " (" + String.join(",", cols) + ") VALUES ("
                + String.join(",", cols.stream().map(x -> "?").toList()) + ")";
        int inserted = 0;
        try (Connection c = dataSource.getConnection()) {
            try (var off = c.prepareStatement("SET FOREIGN_KEY_CHECKS=0")) { off.execute(); }
            try {
                try (PreparedStatement ps = c.prepareStatement(sql)) {
                    for (Map<String, Object> row : rows) {
                        for (int i = 0; i < cols.size(); i++) ps.setObject(i + 1, row.get(cols.get(i)));
                        ps.addBatch();
                    }
                    for (int r : ps.executeBatch()) {
                        if (r >= 0 || r == PreparedStatement.SUCCESS_NO_INFO) inserted++;
                    }
                }
            } finally {
                // A pooled connection returns to the pool with this session variable
                // still set unless we restore it here — silently disabling FK checks
                // for whichever caller borrows this connection next.
                try (var on = c.prepareStatement("SET FOREIGN_KEY_CHECKS=1")) { on.execute(); }
            }
        }
        return inserted;
    }
}
