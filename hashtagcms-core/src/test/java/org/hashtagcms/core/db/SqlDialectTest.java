package org.hashtagcms.core.db;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SqlDialectTest {

    private final SqlDialect mysql = SqlDialect.of(DatabaseVendor.MYSQL);
    private final SqlDialect postgres = SqlDialect.of(DatabaseVendor.POSTGRESQL);

    @Test
    void vendorFromProductName() {
        assertEquals(DatabaseVendor.MYSQL, DatabaseVendor.fromProductName("MySQL"));
        assertEquals(DatabaseVendor.MARIADB, DatabaseVendor.fromProductName("MariaDB"));
        assertEquals(DatabaseVendor.POSTGRESQL, DatabaseVendor.fromProductName("PostgreSQL"));
        assertEquals(DatabaseVendor.H2, DatabaseVendor.fromProductName("H2"));
        assertEquals(DatabaseVendor.MYSQL, DatabaseVendor.fromProductName(null));
    }

    @Test
    void mariadbAndH2UseTheMysqlMigrations() {
        assertEquals("classpath:db/hashtagcms/mysql", SqlDialect.of(DatabaseVendor.MARIADB).migrationLocation());
        assertEquals("classpath:db/hashtagcms/mysql", SqlDialect.of(DatabaseVendor.H2).migrationLocation());
        assertEquals("classpath:db/hashtagcms/postgresql", postgres.migrationLocation());
    }

    @Test
    void quotesIdentifiers() {
        assertEquals("`group`", mysql.quote("group"));
        assertEquals("\"group\"", postgres.quote("group"));
        assertEquals("\"group\"", postgres.quote("`group`"));
    }

    @Test
    void catalogQueriesUseTheCurrentSchema() {
        assertTrue(mysql.listTablesSql(false).contains("table_schema = DATABASE()"));
        assertTrue(postgres.listTablesSql(true).contains("table_schema = current_schema()"));
        assertTrue(postgres.listTablesSql(true).contains("table_name LIKE ?"));
        assertTrue(postgres.listColumnsSql().contains("table_name = ?"));
    }

    @Test
    void insertIgnore() {
        String sql = "INSERT INTO hook_site (hook_id, site_id) VALUES (?, ?)";
        assertEquals("INSERT IGNORE INTO hook_site (hook_id, site_id) VALUES (?, ?)", mysql.insertIgnore(sql));
        assertEquals(sql + " ON CONFLICT DO NOTHING", postgres.insertIgnore(sql));
        assertThrows(IllegalArgumentException.class, () -> mysql.insertIgnore("UPDATE x SET y = 1"));
    }

    @Test
    void upsert() {
        String sql = "INSERT INTO category_site (category_id, site_id, platform_id, theme_id) VALUES (?, ?, ?, ?)";
        List<String> key = List.of("category_id", "platform_id", "site_id");
        List<String> update = List.of("theme_id", "updated_at");
        assertEquals(sql + " ON DUPLICATE KEY UPDATE theme_id = VALUES(theme_id), updated_at = VALUES(updated_at)",
                mysql.upsert(sql, key, update));
        assertEquals(sql + " ON CONFLICT (category_id, platform_id, site_id) DO UPDATE SET "
                        + "theme_id = EXCLUDED.theme_id, updated_at = EXCLUDED.updated_at",
                postgres.upsert(sql, key, update));
    }

    @Test
    void currentDefaultsToMysqlWithoutADataSource() {
        SqlDialect before = SqlDialect.current();
        try {
            SqlDialect.setCurrent(null);
            assertSame(mysql, SqlDialect.current());
            assertSame(mysql, SqlDialect.of((javax.sql.DataSource) null));
        } finally {
            SqlDialect.setCurrent(before);
        }
    }
}
