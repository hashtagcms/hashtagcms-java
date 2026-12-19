package org.hashtagcms.core.session;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import javax.sql.DataSource;
import org.hashtagcms.core.db.CmsMigrations;
import org.hashtagcms.core.db.SqliteDataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.beans.factory.support.AbstractBeanDefinition;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Which table and which DataSource the database session store uses: {@code htcms.session.table} (default
 * {@code sessions}) and an optional {@code htcmsSessionDataSource} bean, so a site whose main pool is read-only can
 * still write its sessions.
 */
class DatabaseSessionConfigurationTest {

    @TempDir
    Path dir;

    private DataSource main;
    private DataSource sessionsOnly;

    private WebApplicationContextRunner runner() {
        main = new SqliteDataSource("jdbc:sqlite:" + dir.resolve("main.db"));
        CmsMigrations.flyway(main).migrate();
        sessionsOnly = new SqliteDataSource("jdbc:sqlite:" + dir.resolve("sessions.db"));
        new JdbcTemplate(sessionsOnly).execute("CREATE TABLE site_sessions (id varchar(255) PRIMARY KEY,"
                + " user_id integer, ip_address varchar(45), user_agent text, payload text NOT NULL,"
                + " last_activity integer NOT NULL)");
        return new WebApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(DatabaseSessionConfiguration.class))
                .withBean("dataSource", DataSource.class, () -> main, d -> d.setPrimary(true));
    }

    private static int count(DataSource ds, String table) {
        return new JdbcTemplate(ds).queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }

    private static void saveOne(DatabaseSessionRepository repo) {
        DatabaseSession session = repo.createSession();
        session.setAttribute("k", "v");
        repo.save(session);
    }

    @Test
    void byDefaultTheSessionsTableOnTheMainDataSource() {
        runner().run(ctx -> {
            DatabaseSessionRepository repo = ctx.getBean(DatabaseSessionRepository.class);
            assertThat(repo.table()).isEqualTo("sessions");
            saveOne(repo);
            assertThat(count(main, "sessions")).isEqualTo(1);
        });
    }

    @Test
    void theConfiguredTableOnTheSessionDataSourceWhenThereIsOne() {
        runner().withPropertyValues("htcms.session.table=site_sessions")
                // As an app declares it: @Bean(name = "htcmsSessionDataSource", defaultCandidate = false), so it
                // is never injected as "the" DataSource and Boot's own DataSource still comes up.
                .withBean(DatabaseSessionConfiguration.SESSION_DATA_SOURCE, DataSource.class, () -> sessionsOnly,
                        d -> ((AbstractBeanDefinition) d).setDefaultCandidate(false))
                .run(ctx -> {
                    DatabaseSessionRepository repo = ctx.getBean(DatabaseSessionRepository.class);
                    assertThat(repo.table()).isEqualTo("site_sessions");
                    saveOne(repo);
                    assertThat(count(sessionsOnly, "site_sessions")).isEqualTo(1);
                    assertThat(count(main, "sessions")).isZero();
                    assertThat(ctx.getBean(DataSource.class)).as("the main pool stays the primary DataSource")
                            .isSameAs(main);
                });
    }

    @Test
    void aTableNameThatIsNotAPlainIdentifierStopsStartup() {
        runner().withPropertyValues("htcms.session.table=sessions;drop table users")
                .run(ctx -> assertThat(ctx).hasFailed().getFailure().rootCause()
                        .hasMessageContaining("htcms.session.table"));
    }
}
