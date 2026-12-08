package org.hashtagcms.core.install;

import org.flywaydb.core.Flyway;
import org.hashtagcms.core.db.CmsMigrations;
import org.hashtagcms.core.event.HashtagCmsInstalledEvent;
import org.hashtagcms.core.repo.jparepos.UserRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.io.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import tools.jackson.databind.ObjectMapper;

import javax.sql.DataSource;
import java.sql.Connection;
import java.util.List;
import java.util.Map;

/**
 * What {@code cms:install} does, in core so every HashtagCMS app can run it, not only the bundle: it creates the
 * tables (the CMS migrations, see {@link CmsMigrations}), loads the CMS data from {@code classpath:db/seed/*.json},
 * names the site, creates the admin, adds languages and tells add-ons ({@link HashtagCmsInstalledEvent}).
 *
 * <p>The bundle's {@code ./htcms cms:install} and a module app's {@code java -jar app.jar cms:install}
 * ({@link CmsInstallRunner}) both call {@link #install}. Idempotent: tables that already have rows are skipped
 * unless {@code force}.</p>
 */
public class CmsInstaller {

    /** Printed by {@code cms:install} without {@code --admin-email} when there is no admin yet (PHP parity). */
    public static final String FINISH_IN_BROWSER = "No admin account was created. Open /install in a browser to create it "
            + "and finish the setup, or run cms:install again with --admin-email.\n";

    /** The options of {@code cms:install}. {@code langs} defaults to {@code en}, {@code adminName} to {@code Admin}. */
    public record Options(String langs, boolean schemaOnly, boolean force, String adminEmail, String adminPassword,
                          String adminName, String siteName, String siteTitle, String siteDomain, String siteContext) {
    }

    private final DataSource dataSource;
    private final ObjectMapper objectMapper;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher events;
    private final PasswordEncoder passwordEncoder;
    private final String appUrl;
    private final int serverPort;

    /**
     * @param events     may be null (then add-ons are not told)
     * @param appUrl     {@code htcms.admin.app-url} / {@code APP_URL}, for the default site domain; may be blank
     * @param serverPort this app's port, for the default site domain when {@code appUrl} is blank
     */
    public CmsInstaller(DataSource dataSource, ObjectMapper objectMapper, UserRepository userRepository,
                        ApplicationEventPublisher events, PasswordEncoder passwordEncoder, String appUrl, int serverPort) {
        this.dataSource = dataSource;
        this.objectMapper = objectMapper;
        this.userRepository = userRepository;
        this.events = events;
        this.passwordEncoder = passwordEncoder;
        this.appUrl = appUrl == null ? "" : appUrl;
        this.serverPort = serverPort;
    }

    /** Runs the install and returns the report, line by line, as the console prints it. */
    public String install(Options o) {
        String langs = o.langs();
        boolean schemaOnly = o.schemaOnly();
        boolean force = o.force();
        String adminEmail = o.adminEmail();
        String adminPassword = o.adminPassword();
        String adminName = o.adminName() == null || o.adminName().isBlank() ? "Admin" : o.adminName();
        String siteName = o.siteName();
        String siteTitle = o.siteTitle();
        String siteDomain = o.siteDomain();
        String siteContext = o.siteContext();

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


    /** Publishes the installed event; returns a failure line when a listener threw, else null. */
    public String announce(StringBuilder out, String source) {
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

    /**
     * PHP: {@code InstallSteps::configureSite}. Names the seeded site and sets its domain and context, once: when
     * {@code site_installed} is already 1 (the browser installer or an earlier run did it) the site is left alone.
     */
    public void configureSite(StringBuilder out, String siteName, String siteTitle, String siteDomain, String siteContext) {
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
            SiteInstalledMarker.mark(jdbc);
            out.append("Site: ").append(name).append(" at ").append(domain).append(" (context ").append(context).append(").\n");
        } catch (Exception e) {
            out.append("WARNING: site details not set: ").append(e.getMessage()).append('\n');
        }
    }

    /** Scheme, host and port of APP_URL, as the browser installer stores it; else this server on localhost. */
    public String defaultDomain() {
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
                    userRepository, new JdbcTemplate(dataSource), passwordEncoder, name, email, password);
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
    public void installLanguages(StringBuilder out, String langs) {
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
