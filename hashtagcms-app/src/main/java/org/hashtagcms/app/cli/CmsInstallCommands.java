package org.hashtagcms.app.cli;

import tools.jackson.databind.ObjectMapper;
import org.hashtagcms.core.repo.jparepos.UserRepository;
import org.hashtagcms.core.event.HashtagCmsInstalledEvent;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.hashtagcms.app.install.InstallClaim;
import org.hashtagcms.core.install.CmsInstaller;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.shell.core.command.annotation.Argument;
import org.springframework.shell.core.command.annotation.Command;
import org.springframework.shell.core.command.annotation.Option;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;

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

        return installer().install(new CmsInstaller.Options(langs, schemaOnly, force, adminEmail, adminPassword,
                adminName, siteName, siteTitle, siteDomain, siteContext));
    }

    /** The install steps, shared with module apps (core). */
    CmsInstaller installer() {
        return new CmsInstaller(dataSource, objectMapper, userRepository, events, passwordEncoder(), appUrl, serverPort);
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
        return installer().announce(out, source);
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
    static final String FINISH_IN_BROWSER = CmsInstaller.FINISH_IN_BROWSER;

    /** APP_URL's counterpart: the default site domain for {@code cms:install --admin-email}. */
    @org.springframework.beans.factory.annotation.Value("${htcms.admin.app-url:${APP_URL:}}")
    private String appUrl = "";

    @org.springframework.beans.factory.annotation.Value("${server.port:8080}")
    private int serverPort = 8080;

    /** See {@link CmsInstaller#configureSite}. */
    void configureSite(StringBuilder out, String siteName, String siteTitle, String siteDomain, String siteContext) {
        installer().configureSite(out, siteName, siteTitle, siteDomain, siteContext);
    }

    /** See {@link CmsInstaller#defaultDomain}. */
    String defaultDomain() {
        return installer().defaultDomain();
    }

    /** See {@link CmsInstaller#installLanguages}. */
    void installLanguages(StringBuilder out, String langs) {
        installer().installLanguages(out, langs);
    }
}
