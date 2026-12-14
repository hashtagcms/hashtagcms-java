package org.hashtagcms.admin.jobs;

import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

import javax.sql.DataSource;
import java.sql.Connection;

/** Creates the job tables in a test database (an installed CMS gets them from the baseline migration). */
final class JobTables {

    private JobTables() {
    }

    static void create(DataSource dataSource) {
        try (Connection connection = dataSource.getConnection()) {
            ScriptUtils.executeSqlScript(connection, new ClassPathResource("db/job-tables.sql"));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
