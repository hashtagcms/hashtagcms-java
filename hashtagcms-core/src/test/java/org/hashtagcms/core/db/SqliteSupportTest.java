package org.hashtagcms.core.db;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Date;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** SQLite support, against a real SQLite file. */
class SqliteSupportTest {

    private final SqlDialect sqlite = SqlDialect.of(DatabaseVendor.SQLITE);

    @TempDir
    Path dir;

    @Test
    void dialectStrings() {
        assertEquals(DatabaseVendor.SQLITE, DatabaseVendor.fromProductName("SQLite"));
        assertFalse(sqlite.isMySqlFamily());
        assertEquals("classpath:db/hashtagcms/sqlite", sqlite.migrationLocation());
        assertEquals("\"group\"", sqlite.quote("`group`"));
        assertEquals("platform_id IS ?", sqlite.nullSafeEquals("platform_id"));
        assertEquals(" LIMIT -1", sqlite.noLimit());
        assertEquals("INSERT OR IGNORE INTO hook_site (hook_id, site_id) VALUES (?, ?)",
                sqlite.insertIgnore("INSERT INTO hook_site (hook_id, site_id) VALUES (?, ?)"));
        assertEquals("INSERT INTO t (a, b) VALUES (?, ?) ON CONFLICT (a) DO UPDATE SET b = EXCLUDED.b",
                sqlite.upsert("INSERT INTO t (a, b) VALUES (?, ?)", List.of("a"), List.of("b")));
    }

    @Test
    void migrationsCatalogAndWritesWorkOnSqlite() throws Exception {
        SqliteDataSource ds = new SqliteDataSource("jdbc:sqlite:" + dir.resolve("cms.db"));
        CmsMigrations.flyway(ds).migrate();
        JdbcTemplate jdbc = new JdbcTemplate(ds);
        assertEquals(sqlite, SqlDialect.of(ds));

        List<String> tables = jdbc.queryForList(sqlite.listTablesSql(false), String.class);
        assertTrue(tables.contains("sites") && tables.contains("users"));
        assertFalse(tables.contains("htcms_schema_history") || tables.contains("scheduled_tasks"));
        assertEquals(List.of("hooks"), jdbc.queryForList(sqlite.listTablesSql(true), String.class, "hook%")
                .stream().filter(t -> t.equals("hooks")).toList());
        assertEquals("id", jdbc.queryForList(sqlite.listColumnsSql(), String.class, "sites").get(0));
        List<String> langTables = jdbc.queryForList(sqlite.listTablesSql(true), String.class, "%\\_langs");
        assertTrue(langTables.contains("category_langs") && !langTables.contains("langs"));

        // Generated ids start where the other baselines start them.
        jdbc.update("INSERT INTO langs (name, iso_code, language_code, created_at) VALUES ('English', 'en', 'en', NOW())");
        assertEquals(2L, jdbc.queryForObject("SELECT id FROM langs WHERE iso_code = 'en'", Long.class));

        jdbc.update(sqlite.insertIgnore("INSERT INTO langs (id, name, iso_code, language_code) VALUES (2, 'x', 'x', 'x')"));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM langs", Integer.class));

        // Dates come back typed, as on MySQL and PostgreSQL.
        Map<String, Object> row = jdbc.queryForMap("SELECT created_at, name FROM langs WHERE id = 2");
        assertInstanceOf(Timestamp.class, row.get("created_at"));
        assertInstanceOf(String.class, row.get("name"));
        // Also through the user name and password a pool passes (SQLite ignores them).
        try (Connection c = ds.getConnection("root", "ignored"); Statement st = c.createStatement();
             var rs = st.executeQuery("SELECT created_at FROM langs")) {
            assertTrue(rs.next());
            assertInstanceOf(Timestamp.class, rs.getObject(1));
            assertInstanceOf(Timestamp.class, rs.getObject("created_at"));
        }
    }

    @Test
    void foreignKeysCanBeRelaxedForBulkLoads() throws Exception {
        SqliteDataSource ds = new SqliteDataSource("jdbc:sqlite:" + dir.resolve("fk.db"));
        CmsMigrations.flyway(ds).migrate();
        try (Connection c = ds.getConnection()) {
            sqlite.withForeignKeysRelaxed(c, conn -> {
                try (Statement st = conn.createStatement()) {
                    // themes.site_id references a site that does not exist yet.
                    st.execute("INSERT INTO themes (id, site_id, name, alias, directory, skeleton) VALUES (1, 99, 't', 't', 't', '')");
                }
                return null;
            });
            try (Statement st = c.createStatement(); var rs = st.executeQuery("PRAGMA foreign_keys")) {
                assertTrue(rs.next());
                assertEquals(1, rs.getInt(1));
            }
        }
    }

    @Test
    void convertsDateText() {
        assertEquals(Timestamp.valueOf("2026-12-06 09:22:06"), SqliteDates.convert("2026-12-06 09:22:06", Types.TIMESTAMP));
        assertEquals(Timestamp.valueOf("2026-12-06 09:22:06.5"), SqliteDates.convert("2026-12-06T09:22:06.5", Types.TIMESTAMP));
        assertEquals(Timestamp.valueOf("2026-12-06 00:00:00"), SqliteDates.convert("2026-12-06", Types.TIMESTAMP));
        assertEquals(Date.valueOf("1990-02-03"), SqliteDates.convert("1990-02-03", Types.DATE));
        assertEquals("not a date", SqliteDates.convert("not a date", Types.TIMESTAMP));
        assertEquals(5L, SqliteDates.convert(5L, Types.TIMESTAMP));
    }
}
