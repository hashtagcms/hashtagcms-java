package org.hashtagcms.core.db;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.configuration.FluentConfiguration;

import javax.sql.DataSource;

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
 */
public final class CmsMigrations {

    /** Where HashtagCMS records its own migrations. */
    public static final String HISTORY_TABLE = "htcms_schema_history";

    private CmsMigrations() {
    }

    /** Flyway over the CMS migrations for the database behind {@code dataSource}, history in {@value #HISTORY_TABLE}. */
    public static Flyway flyway(DataSource dataSource) {
        String location = SqlDialect.of(dataSource).migrationLocation();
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
}
