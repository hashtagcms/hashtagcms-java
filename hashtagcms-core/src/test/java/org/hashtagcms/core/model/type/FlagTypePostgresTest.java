package org.hashtagcms.core.model.type;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Date;
import java.util.Properties;
import org.hashtagcms.core.model.Festival;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/**
 * A festival saved and read through Hibernate on a real PostgreSQL, once with the PHP schema ({@code boolean} flags)
 * and once with the library's baseline ({@code smallint} flags).
 *
 * <p>Needs a PostgreSQL database it may create tables in: set {@code HTCMS_TEST_POSTGRES_URL} (and
 * {@code HTCMS_TEST_POSTGRES_USER} / {@code HTCMS_TEST_POSTGRES_PASSWORD}). Skipped without it.</p>
 */
@EnabledIfEnvironmentVariable(named = "HTCMS_TEST_POSTGRES_URL", matches = ".+")
class FlagTypePostgresTest {

    private static final String URL = System.getenv("HTCMS_TEST_POSTGRES_URL");
    private static final String USER = System.getenv().getOrDefault("HTCMS_TEST_POSTGRES_USER", "postgres");
    private static final String PASSWORD = System.getenv().getOrDefault("HTCMS_TEST_POSTGRES_PASSWORD", "");

    private static JdbcTemplate jdbc;

    @BeforeAll
    static void connect() {
        jdbc = new JdbcTemplate(new DriverManagerDataSource(URL, USER, PASSWORD));
    }

    @AfterAll
    static void dropTable() {
        jdbc.execute("DROP TABLE IF EXISTS festivals");
    }

    private static void createFestivals(String flagType) {
        jdbc.execute("DROP TABLE IF EXISTS festivals");
        jdbc.execute("CREATE TABLE festivals (id bigserial PRIMARY KEY, site_id bigint NOT NULL, name varchar(255) NOT NULL,"
                + " image varchar(255), body_css varchar(255), lottie varchar(255), width varchar(50), height varchar(50),"
                + " background varchar(50), speed integer, position_css varchar(50), top varchar(50), \"left\" varchar(50),"
                + " z_index integer, play_mode varchar(50), direction integer,"
                + " autoplay " + flagType + ", \"loop\" " + flagType + ", hover " + flagType + ", controls " + flagType + ","
                + " hide_on_complete " + flagType + ", extra text, start_date timestamp NOT NULL, end_date timestamp NOT NULL,"
                + " publish_status integer, position integer,"
                + " created_at timestamp, updated_at timestamp, deleted_at timestamp)");
    }

    private static SessionFactory sessionFactory() {
        Properties p = new Properties();
        p.put("hibernate.connection.url", URL);
        p.put("hibernate.connection.username", USER);
        p.put("hibernate.connection.password", PASSWORD);
        p.put("hibernate.hbm2ddl.auto", "none");
        return new Configuration().addProperties(p).addAnnotatedClass(Festival.class).buildSessionFactory();
    }

    private static void roundTrip(String flagType) {
        createFestivals(flagType);
        try (SessionFactory sf = sessionFactory()) {
            Festival saved = Festival.builder().siteId(1L).name("Diwali").autoplay(1).loop(0).hover(1).controls(0)
                    .hideOnComplete(null).startDate(new Date()).endDate(new Date()).build();
            sf.inTransaction(s -> s.persist(saved));
            assertNotNull(saved.getId());

            Festival read = sf.fromSession(s -> s.find(Festival.class, saved.getId()));
            assertEquals(1, read.getAutoplay(), flagType);
            assertEquals(0, read.getLoop(), flagType);
            assertEquals(1, read.getHover(), flagType);
            assertEquals(0, read.getControls(), flagType);
            assertNull(read.getHideOnComplete(), flagType);

            read.setAutoplay(0);
            read.setHideOnComplete(1);
            sf.inTransaction(s -> s.merge(read));
            Festival again = sf.fromSession(s -> s.find(Festival.class, saved.getId()));
            assertEquals(0, again.getAutoplay(), flagType);
            assertEquals(1, again.getHideOnComplete(), flagType);
        }
    }

    @Test
    void booleanColumnsAsBuiltByHashtagCmsPhp() {
        roundTrip("boolean");
        assertEquals(Boolean.FALSE, jdbc.queryForObject("SELECT autoplay FROM festivals", Boolean.class));
    }

    @Test
    void smallintColumnsAsInTheLibraryBaseline() {
        roundTrip("smallint");
        assertEquals(0, jdbc.queryForObject("SELECT autoplay FROM festivals", Integer.class));
    }
}
