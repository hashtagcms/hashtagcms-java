package org.hashtagcms.core.db;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.stream.Collectors;

/**
 * The few pieces of SQL that differ between MySQL/MariaDB, PostgreSQL and SQLite. Code that
 * writes raw SQL (JdbcTemplate, native queries, the installer) asks this class instead
 * of hard-coding MySQL syntax such as {@code INSERT IGNORE}, {@code DATABASE()} or
 * {@code SET FOREIGN_KEY_CHECKS}.
 *
 * <p>Get one with {@link #of(DataSource)} (detected once per data source) or, from static
 * helpers that have no data source at hand, {@link #current()}: the dialect of the
 * application's main data source, set at startup, MySQL until then.</p>
 */
public final class SqlDialect {

    private static final SqlDialect MYSQL = new SqlDialect(DatabaseVendor.MYSQL);
    private static final SqlDialect MARIADB = new SqlDialect(DatabaseVendor.MARIADB);
    private static final SqlDialect POSTGRESQL = new SqlDialect(DatabaseVendor.POSTGRESQL);
    private static final SqlDialect H2 = new SqlDialect(DatabaseVendor.H2);
    private static final SqlDialect SQLITE = new SqlDialect(DatabaseVendor.SQLITE);

    private static final Map<DataSource, SqlDialect> DETECTED = Collections.synchronizedMap(new WeakHashMap<>());
    private static volatile SqlDialect current = MYSQL;

    private final DatabaseVendor vendor;

    private SqlDialect(DatabaseVendor vendor) {
        this.vendor = vendor;
    }

    public static SqlDialect of(DatabaseVendor vendor) {
        return switch (vendor) {
            case MYSQL -> MYSQL;
            case MARIADB -> MARIADB;
            case POSTGRESQL -> POSTGRESQL;
            case H2 -> H2;
            case SQLITE -> SQLITE;
        };
    }

    /** Detects the vendor from the connection metadata. */
    public static SqlDialect of(Connection connection) throws SQLException {
        return of(DatabaseVendor.fromProductName(connection.getMetaData().getDatabaseProductName()));
    }

    /**
     * Detects (once, then cached) the vendor behind a data source. When no connection can
     * be opened the MySQL dialect is returned and nothing is cached, so a later call retries.
     */
    public static SqlDialect of(DataSource dataSource) {
        if (dataSource == null) {
            return current;
        }
        SqlDialect known = DETECTED.get(dataSource);
        if (known != null) {
            return known;
        }
        try (Connection c = dataSource.getConnection()) {
            SqlDialect detected = of(c);
            DETECTED.put(dataSource, detected);
            return detected;
        } catch (SQLException | RuntimeException e) {
            return MYSQL;
        }
    }

    /** Dialect of the data source behind a {@link org.springframework.jdbc.core.JdbcTemplate}. */
    public static SqlDialect of(org.springframework.jdbc.core.JdbcTemplate jdbcTemplate) {
        return of(jdbcTemplate == null ? null : jdbcTemplate.getDataSource());
    }

    /** Dialect of the application's main data source (MySQL until it is detected at startup). */
    public static SqlDialect current() {
        return current;
    }

    public static void setCurrent(SqlDialect dialect) {
        current = dialect == null ? MYSQL : dialect;
    }

    public DatabaseVendor vendor() {
        return vendor;
    }

    public boolean isPostgres() {
        return vendor == DatabaseVendor.POSTGRESQL;
    }

    public boolean isSqlite() {
        return vendor == DatabaseVendor.SQLITE;
    }

    public boolean isMySqlFamily() {
        return vendor.isMySqlFamily();
    }

    // Identifiers ------------------------------------------------------------------------------

    /** Quotes an identifier: {@code `name`} on MySQL, {@code "name"} on PostgreSQL and SQLite. */
    public String quote(String identifier) {
        String bare = identifier.replace("`", "").replace("\"", "");
        return isMySqlFamily() ? '`' + bare + '`' : '"' + bare + '"';
    }

    /** SQL expression for the schema the connection works in ({@code 'main'} on SQLite). */
    public String currentSchemaExpression() {
        if (isSqlite()) return "'main'";
        return isPostgres() ? "current_schema()" : "DATABASE()";
    }

    /**
     * Null-safe equality with one parameter: {@code col <=> ?} on MySQL, {@code IS NOT DISTINCT FROM}
     * on PostgreSQL, {@code IS ?} on SQLite.
     */
    public String nullSafeEquals(String column) {
        if (isSqlite()) return column + " IS ?";
        return isPostgres() ? column + " IS NOT DISTINCT FROM ?" : column + " <=> ?";
    }

    /** {@code LIMIT} clause that lets an {@code OFFSET} follow without limiting the rows (MySQL and SQLite need one). */
    public String noLimit() {
        if (isSqlite()) return " LIMIT -1";
        return isMySqlFamily() ? " LIMIT 18446744073709551615" : "";
    }

    // Catalog queries ------------------------------------------------------------------------

    /**
     * Base tables of the current schema, ordered by name, without Flyway's history table
     * or the background-job tables ({@code scheduled_tasks}, {@code background_jobs}).
     * With {@code withNameLike} the query takes one parameter: a LIKE pattern for the name, in
     * which a backslash escapes {@code _} or {@code %} on every database.
     */
    public String listTablesSql(boolean withNameLike) {
        if (isSqlite()) {
            return "SELECT name AS table_name FROM sqlite_master WHERE type = 'table'"
                    + " AND name NOT LIKE 'sqlite\\_%' ESCAPE '\\'"
                    + " AND name NOT IN ('flyway_schema_history', 'htcms_schema_history', 'scheduled_tasks', 'background_jobs')"
                    + (withNameLike ? " AND name LIKE ? ESCAPE '\\'" : "")
                    + " ORDER BY name";
        }
        return "SELECT table_name FROM information_schema.tables WHERE table_schema = "
                + currentSchemaExpression() + " AND table_type = 'BASE TABLE'"
                + " AND table_name NOT IN ('flyway_schema_history', 'htcms_schema_history', 'scheduled_tasks', 'background_jobs')"
                + (withNameLike ? " AND table_name LIKE ?" : "")
                + " ORDER BY table_name";
    }

    /** Column names of one table (parameter: the table name), in declaration order. */
    public String listColumnsSql() {
        if (isSqlite()) {
            return "SELECT name AS column_name FROM pragma_table_info(?) ORDER BY cid";
        }
        return "SELECT column_name FROM information_schema.columns WHERE table_schema = "
                + currentSchemaExpression() + " AND table_name = ? ORDER BY ordinal_position";
    }

    // Writes -----------------------------------------------------------------------------------

    /**
     * Turns a plain {@code INSERT INTO t (...) VALUES (...)} into one that skips a row whose
     * primary or unique key already exists: {@code INSERT IGNORE} on MySQL,
     * {@code ON CONFLICT DO NOTHING} on PostgreSQL, {@code INSERT OR IGNORE} on SQLite.
     */
    public String insertIgnore(String insertSql) {
        String sql = requireInsert(insertSql);
        if (isSqlite()) return "INSERT OR IGNORE" + sql.substring("INSERT".length());
        return isPostgres() ? sql + " ON CONFLICT DO NOTHING" : "INSERT IGNORE" + sql.substring("INSERT".length());
    }

    /**
     * Turns a plain {@code INSERT INTO t (...) VALUES (...)} into an upsert that, when the row
     * exists, sets {@code updateColumns} to the values the insert carried.
     * {@code keyColumns} name the primary or unique key the conflict is found on; PostgreSQL
     * and SQLite need them, MySQL finds the key by itself.
     */
    public String upsert(String insertSql, List<String> keyColumns, List<String> updateColumns) {
        String sql = requireInsert(insertSql);
        if (!isMySqlFamily()) {
            return sql + " ON CONFLICT (" + String.join(", ", keyColumns) + ") DO UPDATE SET "
                    + updateColumns.stream().map(c -> c + " = EXCLUDED." + c).collect(Collectors.joining(", "));
        }
        return sql + " ON DUPLICATE KEY UPDATE "
                + updateColumns.stream().map(c -> c + " = VALUES(" + c + ")").collect(Collectors.joining(", "));
    }

    private static String requireInsert(String insertSql) {
        String sql = insertSql.strip();
        if (!sql.regionMatches(true, 0, "INSERT INTO ", 0, "INSERT INTO ".length())) {
            throw new IllegalArgumentException("Expected an INSERT INTO statement: " + insertSql);
        }
        return "INSERT" + sql.substring("INSERT".length());
    }

    // Bulk loading -----------------------------------------------------------------------------

    /** Work done on a connection whose foreign keys are not checked row by row. */
    @FunctionalInterface
    public interface ConnectionWork<T> {
        T run(Connection connection) throws Exception;
    }

    /**
     * Runs {@code work} so rows can be inserted in any order regardless of foreign keys,
     * as the seed loader does. MySQL turns {@code FOREIGN_KEY_CHECKS} off for the session
     * and back on afterwards (a pooled connection must not keep it off). PostgreSQL runs the
     * work in one transaction with {@code SET CONSTRAINTS ALL DEFERRED}: the baseline
     * declares its foreign keys DEFERRABLE, so they are checked once, at commit. SQLite turns
     * {@code foreign_keys} off for the connection and back to what it was.
     */
    public <T> T withForeignKeysRelaxed(Connection c, ConnectionWork<T> work) throws Exception {
        if (isSqlite()) {
            boolean wasOn;
            try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery("PRAGMA foreign_keys")) {
                wasOn = rs.next() && rs.getInt(1) == 1;
            }
            if (wasOn) {
                try (Statement st = c.createStatement()) {
                    st.execute("PRAGMA foreign_keys = OFF");
                }
            }
            try {
                return work.run(c);
            } finally {
                if (wasOn) {
                    try (Statement st = c.createStatement()) {
                        st.execute("PRAGMA foreign_keys = ON");
                    }
                }
            }
        }
        if (isPostgres()) {
            boolean autoCommit = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                try (Statement st = c.createStatement()) {
                    st.execute("SET CONSTRAINTS ALL DEFERRED");
                }
                T result = work.run(c);
                c.commit();
                return result;
            } catch (Exception e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(autoCommit);
            }
        }
        try (Statement st = c.createStatement()) {
            st.execute("SET FOREIGN_KEY_CHECKS=0");
        }
        try {
            return work.run(c);
        } finally {
            try (Statement st = c.createStatement()) {
                st.execute("SET FOREIGN_KEY_CHECKS=1");
            }
        }
    }

    /**
     * After rows were inserted with explicit ids, moves the table's id sequence past the
     * highest id so the next generated id does not collide. MySQL's AUTO_INCREMENT and SQLite's
     * rowid do this by themselves; on PostgreSQL the identity sequence must be advanced. A table without a
     * generated {@code id} column is left alone.
     */
    public void syncIdSequence(Connection c, String table) throws SQLException {
        if (!isPostgres()) {
            return;
        }
        // Look the column up first: pg_get_serial_sequence fails on a table without an id
        // column, and inside a transaction that failure would abort everything after it.
        String sequence;
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT pg_get_serial_sequence(quote_ident(table_name), 'id') FROM information_schema.columns "
                        + "WHERE table_schema = current_schema() AND table_name = ? AND column_name = 'id'")) {
            ps.setString(1, table);
            try (ResultSet rs = ps.executeQuery()) {
                sequence = rs.next() ? rs.getString(1) : null;
            }
        }
        if (sequence == null) {
            return;
        }
        long maxId;
        try (Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT COALESCE(MAX(id), 0) FROM " + quote(table))) {
            maxId = rs.next() ? rs.getLong(1) : 0L;
        }
        long next;
        try (Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT last_value, is_called FROM " + sequence)) {
            if (!rs.next()) {
                return;
            }
            next = rs.getBoolean(2) ? rs.getLong(1) + 1 : rs.getLong(1);
        }
        if (maxId >= next) {
            try (PreparedStatement ps = c.prepareStatement("SELECT setval(?, ?, true)")) {
                ps.setString(1, sequence);
                ps.setLong(2, maxId);
                ps.executeQuery().close();
            }
        }
    }

    // Migrations -------------------------------------------------------------------------------

    /** Flyway location holding this vendor's migrations. */
    public String migrationLocation() {
        return "classpath:db/hashtagcms/" + vendor.migrationFolder();
    }

    @Override
    public String toString() {
        return "SqlDialect[" + vendor + "]";
    }
}
