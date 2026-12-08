package org.hashtagcms.app.cli;

import tools.jackson.databind.ObjectMapper;
import org.hashtagcms.core.repo.jparepos.UserRepository;
import org.flywaydb.core.Flyway;
import org.hashtagcms.core.db.CmsMigrations;
import org.hashtagcms.core.event.HashtagCmsInstalledEvent;
import org.springframework.core.io.Resource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.hashtagcms.app.install.AdminAccountProvisioner;
import org.hashtagcms.app.install.InstallClaim;
import org.hashtagcms.app.install.LanguageInstaller;
import org.hashtagcms.app.install.SeedLoader;
import org.springframework.shell.core.command.annotation.Argument;
import org.springframework.shell.core.command.annotation.Command;
import org.springframework.shell.core.command.annotation.Option;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.util.List;
import java.util.Map;

/**
 * {@code cms:install} — the Java counterpart of the PHP install command: it
 * <b>creates the schema</b> (runs the bundled Flyway baseline migration) and
 * <b>seeds</b> the database from the JSON snapshots bundled at
 * {@code classpath:db/seed/*.json}.
 *
 * <p>Idempotent: the schema step uses {@code CREATE TABLE IF NOT EXISTS} + Flyway
 * history, and seeding skips any table that already has rows (use {@code --force}
 * to seed populated tables anyway). Point it at a fresh database by setting
 * {@code SPRING_DATASOURCE_URL} (and credentials) in the environment.</p>
 */
@Component
public class CmsInstallCommands {

    private final DataSource dataSource;
    private final ObjectMapper objectMapper;
    private final UserRepository userRepository;

    /** Publishes {@link HashtagCmsInstalledEvent} so add-ons can register their admin modules and permissions. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.context.ApplicationEventPublisher events;

    // BCrypt rounds mirror the PHP counterpart's BCRYPT_ROUNDS (default 12).
    @org.springframework.beans.factory.annotation.Value("${htcms.security.bcrypt-rounds:${BCRYPT_ROUNDS:12}}")
    private int bcryptRounds;

    // Built on demand (not injected) so it works in CLI mode, matching the web
    // security config and the PHP edition ($2y format + configured rounds).
    private PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(BCryptPasswordEncoder.BCryptVersion.$2Y, bcryptRounds);
    }

    public CmsInstallCommands(DataSource dataSource, ObjectMapper objectMapper, UserRepository userRepository) {
        this.dataSource = dataSource;
        this.objectMapper = objectMapper;
        this.userRepository = userRepository;
    }

    @Command(name = "cms:install", description = "[#CMS]: Install Hashtag CMS — create schema and seed data", group = "HashtagCMS")
    public String install(
            @Option(longName = "langs", description = "Comma-separated ISO language codes to install (default en)", defaultValue = "en") String langs,
            @Option(longName = "schema-only", description = "Skip the seed step (schema only)", defaultValue = "false") boolean schemaOnly,
            @Option(longName = "force", description = "Seed even tables that already have rows", defaultValue = "false") boolean force,
            @Option(longName = "admin-email", description = "Reset/create this admin after seeding") String adminEmail,
            @Option(longName = "admin-password", description = "Password for --admin-email") String adminPassword,
            @Option(longName = "admin-name", description = "The admin's name (with --admin-email)", defaultValue = "Admin") String adminName,
            @Option(longName = "site-name", description = "Site name (with --admin-email; default HashtagCMS)") String siteName,
            @Option(longName = "site-title", description = "Site title (default: the site name)") String siteTitle,
            @Option(longName = "site-domain", description = "Site domain, scheme://host[:port] (default: htcms.admin.app-url / APP_URL, else http://localhost:<server.port>)") String siteDomain,
            @Option(longName = "site-context", description = "Site context (default: a new UUID)") String siteContext) {

        StringBuilder out = new StringBuilder();

        // 1) Connection check
        String db;
        try (Connection c = dataSource.getConnection()) {
            db = c.getCatalog();
            out.append("Connected to database: ").append(db).append('\n');
        } catch (Exception e) {
            return "Cannot connect to the database: " + e.getMessage();
        }

        // 2) Schema (Flyway baseline)
        try {
            Flyway flyway = CmsMigrations.flyway(dataSource);
            var result = flyway.migrate();
            out.append("Schema: applied ").append(result.migrationsExecuted)
               .append(" migration(s); schema is up to date.\n");
        } catch (Exception e) {
            return out + "Schema creation failed: " + e.getMessage();
        }

        if (schemaOnly) {
            resetAdmin(out, adminEmail, adminPassword, adminName);
            return out + "Done (schema only; seeding skipped).";
        }

        // 3) Seed from classpath:db/seed/*.json
        Resource[] seeds;
        try {
            seeds = SeedLoader.bundledSeeds();
        } catch (Exception e) {
            return out + "Could not locate seed resources: " + e.getMessage();
        }
        if (seeds.length == 0) {
            return out + "No seed files bundled (classpath:db/seed/*.json). Schema is ready; nothing seeded.";
        }
        List<SeedLoader.TableResult> results;
        try {
            results = new SeedLoader(dataSource, objectMapper).load(seeds, force);
        } catch (Exception e) {
            return out + "Seeding failed: " + e.getMessage();
        }
        for (SeedLoader.TableResult r : results) {
            if (r.error() != null) {
                out.append("  WARNING seeding ").append(r.table()).append(": ").append(r.error()).append('\n');
            } else if (!r.skipped() && r.rows() > 0) {
                out.append("  seeded ").append(r.table()).append(" (").append(r.rows()).append(" rows)\n");
            }
        }
        Map<String, Integer> t = SeedLoader.totals(results);
        out.append("Seed: ").append(t.get("seededTables")).append(" table(s) populated (")
           .append(t.get("totalRows")).append(" rows), ").append(t.get("skippedTables"))
           .append(" already-populated table(s) skipped.\n");
        if (adminEmail != null && !adminEmail.isBlank()) {
            // As PHP's cms:install --admin-email: finish the install here, site details included.
            configureSite(out, siteName, siteTitle, siteDomain, siteContext);
        }
        resetAdmin(out, adminEmail, adminPassword, adminName);
        installLanguages(out, langs);
        if (results.stream().anyMatch(r -> r.error() != null)) {
            // As in PHP, add-ons are told only after a clean seed; fix the warnings above and run it again.
            return out + "Install finished with seed warnings; add-ons were not told to register. Fix them and run "
                    + "cms:install again, or run cms:packages-register.";
        }
        String failed = announce(out, HashtagCmsInstalledEvent.CONSOLE);
        if (failed != null) {
            return out + failed;
        }
        out.append("Install complete.");
        return out.toString();
    }

    /**
     * {@code cms:packages-register} (PHP: the same command): for an add-on added to a site that is already
     * installed. Publishes {@link HashtagCmsInstalledEvent} so it adds its admin modules and permissions the same way
     * it would during {@code cms:install}. Java add-ons bring their own schema, so there are no package migrations
     * to run first, unlike PHP.
     */
    @Command(name = "cms:packages-register", description = "[#CMS]: Let add-ons register their admin modules and permissions", group = "HashtagCMS")
    public String packagesRegister() {
        try {
            Long sites = new JdbcTemplate(dataSource).queryForObject("SELECT COUNT(*) FROM sites", Long.class);
            if (sites == null || sites == 0) {
                return "HashtagCMS is not installed yet: run ./htcms cms:install first.";
            }
        } catch (Exception e) {
            return "HashtagCMS is not installed yet (" + e.getMessage() + "): run ./htcms cms:install first.";
        }
        StringBuilder out = new StringBuilder();
        String failed = announce(out, HashtagCmsInstalledEvent.PACKAGES_REGISTER);
        return failed != null ? out + failed : out + "Add-ons were told to register their admin modules.";
    }

    /** Publishes the installed event; returns a failure line when a listener threw, else null. */
    String announce(StringBuilder out, String source) {
        if (events == null) {
            return null;
        }
        try {
            events.publishEvent(new HashtagCmsInstalledEvent(source));
            return null;
        } catch (RuntimeException e) {
            return "An add-on failed to register its modules: " + e.getMessage();
        }
    }

    @org.springframework.beans.factory.annotation.Value("${spring.datasource.url:}")
    private String datasourceUrl = "";

    @org.springframework.beans.factory.annotation.Value("${htcms.installer.claim-file:}")
    private String claimFile = "";

    @org.springframework.beans.factory.annotation.Value("${htcms.installer.claim-minutes:30}")
    private long claimMinutes = 30;

    /**
     * {@code cms:install-unlock}: frees the web installer when the browser that opened it first is gone, so the
     * next one to open {@code /install} gets it (PHP: {@code cms:install-unlock}).
     */
    @Command(name = "cms:install-unlock", description = "[#CMS]: Free the web installer held by another browser", group = "HashtagCMS")
    public String installUnlock() {
        InstallClaim claim = InstallClaim.forDatabase(datasourceUrl, claimFile, claimMinutes);
        return claim.release()
                ? "Installer unlocked. The next browser to open /install gets it."
                : "The installer was not locked.";
    }

    /** Printed by {@code cms:install} without {@code --admin-email} when there is no admin yet (PHP parity). */
    static final String FINISH_IN_BROWSER = "No admin account was created. Open /install in a browser to create it "
            + "and finish the setup, or run cms:install again with --admin-email.\n";

    /** APP_URL's counterpart: the default site domain for {@code cms:install --admin-email}. */
    @org.springframework.beans.factory.annotation.Value("${htcms.admin.app-url:${APP_URL:}}")
    private String appUrl = "";

    @org.springframework.beans.factory.annotation.Value("${server.port:8080}")
    private int serverPort = 8080;

    /**
     * PHP: {@code InstallSteps::configureSite}. Names the seeded site and sets its domain and context, once: when
     * {@code site_installed} is already 1 (the browser installer or an earlier run did it) the site is left alone.
     */
    void configureSite(StringBuilder out, String siteName, String siteTitle, String siteDomain, String siteContext) {
        try {
            JdbcTemplate jdbc = new JdbcTemplate(dataSource);
            List<String> installed = jdbc.queryForList(
                    "SELECT value FROM site_props WHERE site_id = 1 AND name = 'site_installed'", String.class);
            if (!installed.isEmpty() && "1".equals(installed.get(0))) {
                out.append("The site was already configured, so its details were left as they are.\n");
                return;
            }
            String name = blankTo(siteName, "HashtagCMS");
            String title = blankTo(siteTitle, name);
            String domain = blankTo(siteDomain, defaultDomain());
            String context = blankTo(siteContext, java.util.UUID.randomUUID().toString());
            jdbc.update("UPDATE sites SET name = ?, domain = ?, context = ?, updated_at = CURRENT_TIMESTAMP WHERE id = 1",
                    name, domain, context);
            jdbc.update("UPDATE site_langs SET title = ?, updated_at = CURRENT_TIMESTAMP WHERE site_id = 1", title);
            org.hashtagcms.app.install.SiteInstalledMarker.mark(jdbc);
            out.append("Site: ").append(name).append(" at ").append(domain).append(" (context ").append(context).append(").\n");
        } catch (Exception e) {
            out.append("WARNING: site details not set: ").append(e.getMessage()).append('\n');
        }
    }

    /** Scheme, host and port of APP_URL, as the browser installer stores it; else this server on localhost. */
    String defaultDomain() {
        String url = appUrl == null ? "" : appUrl.trim();
        if (!url.isEmpty()) {
            try {
                java.net.URI u = java.net.URI.create(url);
                if (u.getHost() != null) {
                    String scheme = u.getScheme() == null ? "http" : u.getScheme();
                    return scheme + "://" + u.getHost() + (u.getPort() > 0 ? ":" + u.getPort() : "");
                }
            } catch (IllegalArgumentException ignored) {
                // fall through to localhost
            }
        }
        return "http://localhost:" + serverPort;
    }

    private static String blankTo(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private void resetAdmin(StringBuilder out, String email, String password) {
        resetAdmin(out, email, password, null);
    }

    /**
     * Creates or resets the admin after seeding. With {@code --admin-email} that account is created or reset (a random
     * password is generated when {@code --admin-password} is missing, printed once, never stored in plain text).
     * Without it no account is made, as in PHP: an admin would mark the site installed and lock /install, so the
     * browser installer finishes the setup instead.
     */
    private void resetAdmin(StringBuilder out, String email, String password, String name) {
        try {
            if (email == null || email.isBlank()) {
                if (!staffUserExists()) {
                    out.append(FINISH_IN_BROWSER);
                }
                return;
            }
            AdminAccountProvisioner.Result r = AdminAccountProvisioner.provision(
                    userRepository, new JdbcTemplate(dataSource), passwordEncoder(), name, email, password);
            out.append("Admin ").append(r.created() ? "account created" : "password reset")
               .append(" for ").append(r.email()).append(".\n");
            if (r.generatedPassword() != null) {
                out.append("Generated admin password (shown once, change it after signing in): ")
                   .append(r.generatedPassword()).append('\n');
            }
        } catch (Exception e) {
            out.append("WARNING: admin reset failed: ").append(e.getMessage()).append('\n');
        }
    }

    /**
     * PHP: {@code cms:install --langs=en,hi}. The seed carries the default language; any
     * other requested language is added to every seeded site with its {@code *_langs}
     * content copied from the default language (see {@link LanguageInstaller}).
     */
    void installLanguages(StringBuilder out, String langs) {
        List<String> isoCodes = LanguageInstaller.parse(langs);
        if (isoCodes.isEmpty()) {
            isoCodes = List.of("en");
        }
        try {
            JdbcTemplate jdbc = new JdbcTemplate(dataSource);
            List<Long> siteIds = jdbc.queryForList("SELECT id FROM sites ORDER BY id", Long.class);
            if (siteIds.isEmpty()) {
                out.append("Languages: no site to link ").append(String.join(",", isoCodes)).append(" to.\n");
                return;
            }
            LanguageInstaller installer = new LanguageInstaller(jdbc);
            for (Long siteId : siteIds) {
                out.append(installer.install(isoCodes, siteId)).append('\n');
            }
        } catch (Exception e) {
            out.append("WARNING: language install failed: ").append(e.getMessage()).append('\n');
        }
    }

    private boolean staffUserExists() {
        Long n = new JdbcTemplate(dataSource).queryForObject(
                "SELECT COUNT(*) FROM users WHERE user_type = 'Staff'", Long.class);
        return n != null && n > 0;
    }
}
