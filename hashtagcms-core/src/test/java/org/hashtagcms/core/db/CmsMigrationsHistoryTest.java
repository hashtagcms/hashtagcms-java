package org.hashtagcms.core.db;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The CMS keeps its own Flyway history and lives beside the host app's tables. */
class CmsMigrationsHistoryTest {

    @TempDir
    Path dir;

    private SqliteDataSource db(String name) {
        return new SqliteDataSource("jdbc:sqlite:" + dir.resolve(name));
    }

    @Test
    void installsBesideTheHostsTablesAndHistory() {
        SqliteDataSource ds = db("host.db");
        JdbcTemplate jdbc = new JdbcTemplate(ds);
        // The host app's own Flyway history and table.
        jdbc.execute("CREATE TABLE orders (id INTEGER PRIMARY KEY, total INTEGER)");
        jdbc.execute("CREATE TABLE flyway_schema_history (installed_rank INT, version VARCHAR(50), description VARCHAR(200),"
                + " type VARCHAR(20), script VARCHAR(1000), checksum INT, installed_by VARCHAR(100),"
                + " installed_on TIMESTAMP, execution_time INT, success BOOLEAN)");
        jdbc.update("INSERT INTO flyway_schema_history VALUES (1, '1', 'orders', 'SQL', 'V1__orders.sql', 0, 'x',"
                + " CURRENT_TIMESTAMP, 1, 1)");

        CmsMigrations.flyway(ds).migrate();

        assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM sites", Integer.class) >= 0);
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM flyway_schema_history", Integer.class),
                "the host's history is left alone");
        List<String> cms = jdbc.queryForList("SELECT version FROM " + CmsMigrations.HISTORY_TABLE
                + " WHERE type = 'SQL' ORDER BY installed_rank", String.class);
        assertEquals(List.of("1", "2", "3"), cms);
        // Running it again changes nothing.
        assertEquals(0, CmsMigrations.flyway(ds).migrate().migrationsExecuted);
    }

    @Test
    void adoptsTheHistoryOfAnOlderInstall() {
        SqliteDataSource ds = db("old.db");
        // An install made before 1.0.0: CMS history in flyway_schema_history, up to V2.
        org.flywaydb.core.Flyway.configure().dataSource(ds)
                .locations(SqlDialect.of(ds).migrationLocation()).target("2").load().migrate();
        JdbcTemplate jdbc = new JdbcTemplate(ds);

        var result = CmsMigrations.flyway(ds).migrate();

        assertEquals(1, result.migrationsExecuted, "only V3 runs; V1 and V2 are not repeated");
        assertEquals("2", jdbc.queryForObject("SELECT version FROM " + CmsMigrations.HISTORY_TABLE
                + " WHERE type = 'BASELINE'", String.class));
    }
}
