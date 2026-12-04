package hashtag.cms.app.cli;

import com.fasterxml.jackson.databind.ObjectMapper;
import hashtag.cms.core.repo.jparepos.UserRepository;
import org.flywaydb.core.Flyway;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.jdbc.core.JdbcTemplate;
import hashtag.cms.app.install.AdminAccountProvisioner;
import org.springframework.shell.standard.ShellComponent;
import org.springframework.shell.standard.ShellMethod;
import org.springframework.shell.standard.ShellOption;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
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
@ShellComponent
public class CmsInstallCommands {

    private final DataSource dataSource;
    private final ObjectMapper objectMapper;
    private final UserRepository userRepository;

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

    @ShellMethod(key = "cms:install", value = "[#CMS]: Install Hashtag CMS — create schema and seed data")
    public String install(
            @ShellOption(help = "Comma-separated ISO language codes (informational)", defaultValue = "en") String langs,
            @ShellOption(help = "Skip the seed step (schema only)", defaultValue = "false") boolean schemaOnly,
            @ShellOption(help = "Seed even tables that already have rows", defaultValue = "false") boolean force,
            @ShellOption(value = "--admin-email", help = "Reset/create this admin after seeding", defaultValue = ShellOption.NULL) String adminEmail,
            @ShellOption(value = "--admin-password", help = "Password for --admin-email", defaultValue = ShellOption.NULL) String adminPassword) {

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
            Flyway flyway = Flyway.configure()
                    .dataSource(dataSource)
                    .locations("classpath:db/migration")
                    .baselineOnMigrate(true)
                    .load();
            var result = flyway.migrate();
            out.append("Schema: applied ").append(result.migrationsExecuted)
               .append(" migration(s); schema is up to date.\n");
        } catch (Exception e) {
            return out + "Schema creation failed: " + e.getMessage();
        }

        if (schemaOnly) {
            resetAdmin(out, adminEmail, adminPassword);
            return out + "Done (schema only; seeding skipped).";
        }

        // 3) Seed from classpath:db/seed/*.json
        Resource[] seeds;
        try {
            seeds = new PathMatchingResourcePatternResolver().getResources("classpath*:db/seed/*.json");
        } catch (Exception e) {
            return out + "Could not locate seed resources: " + e.getMessage();
        }
        if (seeds.length == 0) {
            return out + "No seed files bundled (classpath:db/seed/*.json). Schema is ready; nothing seeded.";
        }

        int seeded = 0, skipped = 0, totalRows = 0;
        for (Resource res : seeds) {
            String file = res.getFilename();
            if (file == null) {
                continue;
            }
            String table = file.replaceFirst("\\.json$", "");
            if (!table.matches("[A-Za-z0-9_]+")) {
                continue;
            }
            try {
                if (!force && rowCount(table) > 0) {
                    skipped++;
                    continue;
                }
                List<Map<String, Object>> rows;
                try (var in = res.getInputStream()) {
                    rows = objectMapper.readValue(in,
                            objectMapper.getTypeFactory().constructCollectionType(List.class, Map.class));
                }
                if (rows.isEmpty()) {
                    continue;
                }
                int n = insertRows(table, rows);
                totalRows += n;
                seeded++;
                out.append("  seeded ").append(table).append(" (").append(n).append(" rows)\n");
            } catch (Exception e) {
                out.append("  WARNING seeding ").append(table).append(": ").append(e.getMessage()).append('\n');
            }
        }
        out.append("Seed: ").append(seeded).append(" table(s) populated (")
           .append(totalRows).append(" rows), ").append(skipped).append(" already-populated table(s) skipped.\n");
        resetAdmin(out, adminEmail, adminPassword);
        out.append("Install complete. Languages requested: ").append(langs).append('.');
        return out.toString();
    }

    /** Email used for the first admin when {@code cms:install} is run without {@code --admin-email}. */
    static final String DEFAULT_ADMIN_EMAIL = "admin@example.com";

    /**
     * Creates or resets the admin after seeding. The seed carries no user accounts, so:
     * with {@code --admin-email} that account is created or reset (a random password is
     * generated when {@code --admin-password} is missing); without it, and when no Staff user
     * exists yet, {@value #DEFAULT_ADMIN_EMAIL} is created with a random password. A generated
     * password is printed once and never stored in plain text.
     */
    private void resetAdmin(StringBuilder out, String email, String password) {
        try {
            if (email == null || email.isBlank()) {
                if (staffUserExists()) {
                    return;
                }
                email = DEFAULT_ADMIN_EMAIL;
            }
            AdminAccountProvisioner.Result r = AdminAccountProvisioner.provision(
                    userRepository, new JdbcTemplate(dataSource), passwordEncoder(), email, password);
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

    private boolean staffUserExists() {
        Long n = new JdbcTemplate(dataSource).queryForObject(
                "SELECT COUNT(*) FROM users WHERE user_type = 'Staff'", Long.class);
        return n != null && n > 0;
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
            // The schema has FK constraints; seeds are loaded table-by-table in no
            // particular order, so disable FK checks for this connection's inserts.
            try (var off = c.prepareStatement("SET FOREIGN_KEY_CHECKS=0")) {
                off.execute();
            }
            try (PreparedStatement ps = c.prepareStatement(sql)) {
            for (Map<String, Object> row : rows) {
                for (int i = 0; i < cols.size(); i++) {
                    ps.setObject(i + 1, row.get(cols.get(i)));
                }
                ps.addBatch();
            }
            for (int r : ps.executeBatch()) {
                if (r >= 0 || r == PreparedStatement.SUCCESS_NO_INFO) {
                    inserted++;
                }
            }
            }
        }
        return inserted;
    }
}
