package org.hashtagcms.admin.jobs;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.Statement;

/**
 * Checks for the tables the background jobs need. The job tables ({@code scheduled_tasks},
 * {@code background_jobs}) are created by the CMS baseline migration ({@code V1__baseline.sql}),
 * so an installed CMS always has them.
 */
public final class BackgroundJobSchema {

    private BackgroundJobSchema() {
    }

    /** True when the CMS schema is there (the {@code sites} table exists). */
    public static boolean cmsInstalled(DataSource dataSource) {
        return tableExists(dataSource, "sites");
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
