package org.hashtagcms.admin.jobs;

import org.hashtagcms.core.db.SqlDialect;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.io.Resource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.Statement;

/**
 * Creates the background-job tables ({@code scheduled_tasks}, {@code background_jobs})
 * when they are missing, by running the same {@code V2__background_jobs.sql} migration
 * the installer and {@code cms:upgrade} apply. Every statement in it is
 * {@code IF NOT EXISTS}, so running it again (or Flyway running it later) is harmless.
 *
 * <p>Only called once the CMS is installed: creating tables in an empty database would
 * make Flyway treat it as an existing install and skip the baseline.</p>
 */
public final class BackgroundJobSchema {

    static final String MIGRATION = "V2__background_jobs.sql";

    private BackgroundJobSchema() {
    }

    /** True when the CMS schema is there (the {@code sites} table exists). */
    public static boolean cmsInstalled(DataSource dataSource) {
        return tableExists(dataSource, "sites");
    }

    /** Creates the job tables if either is missing. */
    public static void ensure(DataSource dataSource) {
        if (jobTablesExist(dataSource)) {
            return;
        }
        String location = SqlDialect.of(dataSource).migrationLocation() + "/" + MIGRATION;
        Resource script = new DefaultResourceLoader().getResource(location);
        try (Connection connection = dataSource.getConnection()) {
            ScriptUtils.executeSqlScript(connection, script);
        } catch (Exception e) {
            // Servers starting together race to create the tables, and IF NOT EXISTS is not
            // race-safe on PostgreSQL. Losing that race is fine as long as the tables exist.
            if (jobTablesExist(dataSource)) return;
            Throwable cause = e;
            while (cause.getCause() != null) cause = cause.getCause();
            throw new IllegalStateException("Could not create the background job tables: " + cause.getMessage(), e);
        }
    }

    private static boolean jobTablesExist(DataSource dataSource) {
        return tableExists(dataSource, "scheduled_tasks") && tableExists(dataSource, "background_jobs");
    }

    static boolean tableExists(DataSource dataSource, String table) {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.executeQuery("SELECT 1 FROM " + table + " WHERE 1 = 0").close();
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
