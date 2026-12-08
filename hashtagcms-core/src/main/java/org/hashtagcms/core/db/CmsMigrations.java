package org.hashtagcms.core.db;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.MigrationVersion;
import org.flywaydb.core.api.configuration.FluentConfiguration;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * The Flyway setup for HashtagCMS's own tables, shared by {@code cms:install}, the web installer, {@code cms:upgrade}
 * and {@code htcms.db.migrate=true}. It is kept apart from the host application's own Flyway:
 *
 * <ul>
 *   <li>the scripts are in {@code classpath:db/hashtagcms/<vendor>}, so Spring Boot's Flyway, which reads
 *       {@code classpath:db/migration}, never sees them;</li>
 *   <li>the history is in its own table, {@value #HISTORY_TABLE}, so it never mixes with the host's
 *       {@code flyway_schema_history};</li>
 *   <li>on a database that already has the host's tables, the baseline is version 0, so the CMS's first script still
 *       runs and creates the CMS tables;</li>
 *   <li>versions may arrive out of order, so a module app's own CMS scripts (from {@code cms:module}) and newer core
 *       scripts can both apply.</li>
 * </ul>
 *
 * <p>Databases installed before 1.0.0 kept the CMS history in {@code flyway_schema_history}. The first time
 * {@link #flyway} meets one (CMS tables present, no {@value #HISTORY_TABLE}), it starts {@value #HISTORY_TABLE} at the
 * last CMS version recorded there, so nothing runs twice.</p>
 */
public final class CmsMigrations {

    /** Where HashtagCMS records its own migrations. */
    public static final String HISTORY_TABLE = "htcms_schema_history";

    /** The table the CMS used before 1.0.0 (Flyway's default). */
    static final String LEGACY_HISTORY_TABLE = "flyway_schema_history";

    /** A table every CMS install has; its presence means the CMS schema is already there. */
    static final String CMS_MARKER_TABLE = "cms_modules";

    private CmsMigrations() {
    }

    /** Flyway over the CMS migrations for the database behind {@code dataSource}, history in {@value #HISTORY_TABLE}. */
    public static Flyway flyway(DataSource dataSource) {
        String location = SqlDialect.of(dataSource).migrationLocation();
        adoptLegacyHistory(dataSource, location);
        return configure(dataSource, location)
                .baselineOnMigrate(true)
                .baselineVersion("0")
                .load();
    }

    private static FluentConfiguration configure(DataSource dataSource, String location) {
        return Flyway.configure()
                .dataSource(dataSource)
                .locations(location)
                .table(HISTORY_TABLE)
                .outOfOrder(true);
    }

    /**
     * For a database installed before the CMS had its own history table: starts {@value #HISTORY_TABLE} at the last
     * CMS version found in {@code flyway_schema_history}. Does nothing on a new database, or once the table exists.
     */
    static void adoptLegacyHistory(DataSource dataSource, String location) {
        String version;
        try (Connection c = dataSource.getConnection()) {
            if (tableExists(c, HISTORY_TABLE) || !tableExists(c, CMS_MARKER_TABLE)) {
                return;
            }
            version = tableExists(c, LEGACY_HISTORY_TABLE) ? lastCmsVersion(dataSource, c, location) : null;
        } catch (SQLException e) {
            throw new IllegalStateException("Could not read the database to prepare the HashtagCMS migrations: "
                    + e.getMessage(), e);
        }
        // CMS tables but no record of them: they came from the first script.
        configure(dataSource, location)
                .baselineVersion(version != null ? version : "1")
                .baselineDescription("HashtagCMS history moved from " + LEGACY_HISTORY_TABLE)
                .load()
                .baseline();
    }

    /** The highest successful CMS version in the legacy history: a CMS script by name, or Flyway's baseline row. */
    private static String lastCmsVersion(DataSource dataSource, Connection c, String location) throws SQLException {
        Set<String> cmsScripts = new HashSet<>();
        for (MigrationInfo info : configure(dataSource, location).table(LEGACY_HISTORY_TABLE).load().info().all()) {
            if (info.getScript() != null) {
                cmsScripts.add(info.getScript());
            }
        }
        MigrationVersion best = null;
        try (var st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT version, script, type, success FROM " + LEGACY_HISTORY_TABLE)) {
            while (rs.next()) {
                String version = rs.getString(1);
                String script = rs.getString(2);
                String type = rs.getString(3);
                if (version == null || !rs.getBoolean(4)) continue;
                if (!cmsScripts.contains(script) && !"BASELINE".equals(type)) continue;
                MigrationVersion v = MigrationVersion.fromVersion(version);
                if (best == null || v.compareTo(best) > 0) best = v;
            }
        }
        return best != null ? best.getVersion() : null;
    }

    static boolean tableExists(Connection c, String table) throws SQLException {
        DatabaseMetaData md = c.getMetaData();
        for (String name : new String[]{table, table.toUpperCase(Locale.ROOT)}) {
            try (ResultSet rs = md.getTables(c.getCatalog(), c.getSchema(), name, new String[]{"TABLE"})) {
                if (rs.next()) return true;
            }
        }
        return false;
    }
}
