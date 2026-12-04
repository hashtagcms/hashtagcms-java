package org.hashtagcms.core.db;

import org.flywaydb.core.Flyway;

import javax.sql.DataSource;

/** The Flyway setup the installer, the web installer and {@code cms:upgrade} share. */
public final class CmsMigrations {

    private CmsMigrations() {
    }

    /** Flyway over the migrations for the database behind {@code dataSource}. */
    public static Flyway flyway(DataSource dataSource) {
        return Flyway.configure()
                .dataSource(dataSource)
                .locations(SqlDialect.of(dataSource).migrationLocation())
                .baselineOnMigrate(true)
                .load();
    }
}
