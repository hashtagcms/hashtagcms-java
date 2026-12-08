package org.hashtagcms.core.install;

import org.hashtagcms.core.db.SqlDialect;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import tools.jackson.databind.ObjectMapper;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.Savepoint;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Loads the bundled seed snapshots ({@code classpath:db/seed/<table>.json}) into the
 * database, on MySQL, MariaDB, PostgreSQL or SQLite. Shared by {@code cms:install} and the web
 * installer.
 *
 * <p>All tables are loaded on one connection with foreign keys relaxed (see
 * {@link SqlDialect#withForeignKeysRelaxed}), so the order of the files does not matter.
 * Values are converted to each column's SQL type first: the JSON carries timestamps as
 * text and flags as numbers or booleans, which MySQL accepts as they are but PostgreSQL
 * does not. A table that fails is reported and skipped; the others still load.</p>
 */
public class SeedLoader {

    private static final DateTimeFormatter SQL_DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** What happened to one seed file. {@code error} is set when the table was not loaded. */
    public record TableResult(String table, int rows, boolean skipped, String error) {
    }

    private final DataSource dataSource;
    private final ObjectMapper objectMapper;

    public SeedLoader(DataSource dataSource, ObjectMapper objectMapper) {
        this.dataSource = dataSource;
        this.objectMapper = objectMapper;
    }

    /** Seed resources bundled on the classpath. */
    public static Resource[] bundledSeeds() throws java.io.IOException {
        return new PathMatchingResourcePatternResolver().getResources("classpath*:db/seed/*.json");
    }

    /**
     * Loads every seed file. A table that already has rows is skipped unless {@code force}.
     */
    public List<TableResult> load(Resource[] seeds, boolean force) throws Exception {
        try (Connection c = dataSource.getConnection()) {
            SqlDialect dialect = SqlDialect.of(c);
            return dialect.withForeignKeysRelaxed(c, conn -> {
                List<TableResult> results = new ArrayList<>();
                for (Resource res : seeds) {
                    String file = res.getFilename();
                    if (file == null) {
                        continue;
                    }
                    String table = file.replaceFirst("\\.json$", "");
                    if (!table.matches("[A-Za-z0-9_]+")) {
                        continue;
                    }
                    results.add(loadTable(conn, dialect, table, res, force));
                }
                return results;
            });
        }
    }

    /**
     * Inserts {@code rows} into one table (used by {@code cms:importdata}), converting values
     * to the column types and advancing the id sequence afterwards. Foreign keys stay checked.
     */
    public int importRows(String table, List<Map<String, Object>> rows) throws Exception {
        if (rows.isEmpty()) {
            return 0;
        }
        try (Connection c = dataSource.getConnection()) {
            SqlDialect dialect = SqlDialect.of(c);
            int n = insertRows(c, dialect, table, rows);
            dialect.syncIdSequence(c, table);
            return n;
        }
    }

    /**
     * {@code cms:importdata} for one file or a whole export folder: inserts each table's rows in one go. With
     * {@code checkBy} (table to columns) a row whose values in those columns are already in the table is skipped,
     * PHP's {@code --check-existing}. A folder is loaded with foreign keys relaxed, as the seed is, so file order
     * doesn't matter; a single file keeps them checked. Returns rows inserted per table.
     */
    public Map<String, Integer> importTables(Map<String, List<Map<String, Object>>> tables,
                                             Map<String, List<String>> checkBy,
                                             boolean relaxForeignKeys) throws Exception {
        try (Connection c = dataSource.getConnection()) {
            SqlDialect dialect = SqlDialect.of(c);
            SqlDialect.ConnectionWork<Map<String, Integer>> work = conn -> {
                Map<String, Integer> inserted = new LinkedHashMap<>();
                for (var entry : tables.entrySet()) {
                    String table = entry.getKey();
                    List<String> by = checkBy == null ? null : checkBy.get(table);
                    List<Map<String, Object>> rows = by == null || by.isEmpty()
                            ? entry.getValue() : newRows(conn, dialect, table, entry.getValue(), by);
                    int n = rows.isEmpty() ? 0 : insertRows(conn, dialect, table, rows);
                    if (n > 0) {
                        dialect.syncIdSequence(conn, table);
                    }
                    inserted.put(table, n);
                }
                return inserted;
            };
            return relaxForeignKeys ? dialect.withForeignKeysRelaxed(c, work) : work.run(c);
        }
    }

    /** The rows whose values in {@code by} are not in the table yet (a row lacking one of those columns is kept). */
    private static List<Map<String, Object>> newRows(Connection c, SqlDialect dialect, String table,
                                                     List<Map<String, Object>> rows, List<String> by) throws Exception {
        Map<String, Integer> types = columnTypes(c, dialect, table);
        List<String> cols = by.stream().filter(col -> col.matches("[A-Za-z0-9_]+")
                && types.containsKey(col.toLowerCase(Locale.ROOT))).toList();
        if (cols.isEmpty()) {
            return rows;
        }
        String sql = "SELECT 1 FROM " + dialect.quote(table) + " WHERE "
                + String.join(" AND ", cols.stream().map(col -> dialect.quote(col) + " = ?").toList());
        List<Map<String, Object>> fresh = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setMaxRows(1);
            for (Map<String, Object> row : rows) {
                if (!cols.stream().allMatch(row::containsKey) || cols.stream().anyMatch(col -> row.get(col) == null)) {
                    fresh.add(row);
                    continue;
                }
                for (int i = 0; i < cols.size(); i++) {
                    ps.setObject(i + 1, coerce(row.get(cols.get(i)), types.get(cols.get(i).toLowerCase(Locale.ROOT))));
                }
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        fresh.add(row);
                    }
                }
            }
        }
        return fresh;
    }

    private TableResult loadTable(Connection c, SqlDialect dialect, String table, Resource res, boolean force) {
        // On PostgreSQL a failed statement poisons the whole transaction; a savepoint per
        // table lets the remaining tables load (and keeps MySQL's per-table behaviour).
        Savepoint savepoint = null;
        try {
            if (dialect.isPostgres()) {
                savepoint = c.setSavepoint();
            }
            if (!force && rowCount(c, dialect, table) > 0) {
                release(c, savepoint);
                return new TableResult(table, 0, true, null);
            }
            List<Map<String, Object>> rows;
            try (var in = res.getInputStream()) {
                rows = objectMapper.readValue(in,
                        objectMapper.getTypeFactory().constructCollectionType(List.class, Map.class));
            }
            int n = rows.isEmpty() ? 0 : insertRows(c, dialect, table, rows);
            if (n > 0) {
                dialect.syncIdSequence(c, table);
            }
            release(c, savepoint);
            return new TableResult(table, n, false, null);
        } catch (Exception e) {
            if (savepoint != null) {
                try {
                    c.rollback(savepoint);
                } catch (Exception ignored) {
                    // the outer transaction reports the failure
                }
            }
            return new TableResult(table, 0, false, e.getMessage());
        }
    }

    private static void release(Connection c, Savepoint savepoint) throws Exception {
        if (savepoint != null) {
            c.releaseSavepoint(savepoint);
        }
    }

    private static long rowCount(Connection c, SqlDialect dialect, String table) throws Exception {
        try (Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM " + dialect.quote(table))) {
            return rs.next() ? rs.getLong(1) : 0L;
        }
    }

    /** SQL type of each column, keyed by lower-case column name. */
    private static Map<String, Integer> columnTypes(Connection c, SqlDialect dialect, String table) throws Exception {
        Map<String, Integer> types = new HashMap<>();
        try (Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM " + dialect.quote(table) + " WHERE 1 = 0")) {
            ResultSetMetaData md = rs.getMetaData();
            for (int i = 1; i <= md.getColumnCount(); i++) {
                types.put(md.getColumnName(i).toLowerCase(Locale.ROOT), md.getColumnType(i));
            }
        }
        return types;
    }

    private static int insertRows(Connection c, SqlDialect dialect, String table,
                                  List<Map<String, Object>> rows) throws Exception {
        Map<String, Integer> types = columnTypes(c, dialect, table);
        // Only columns the table has: a seed written by a newer or older build may carry extras.
        List<String> cols = new ArrayList<>();
        for (String col : rows.get(0).keySet()) {
            if (types.containsKey(col.toLowerCase(Locale.ROOT))) {
                cols.add(col);
            }
        }
        if (cols.isEmpty()) {
            return 0;
        }
        List<String> quoted = cols.stream().map(dialect::quote).toList();
        String sql = "INSERT INTO " + dialect.quote(table) + " (" + String.join(", ", quoted) + ") VALUES ("
                + String.join(", ", cols.stream().map(x -> "?").toList()) + ")";
        int inserted = 0;
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            for (Map<String, Object> row : rows) {
                for (int i = 0; i < cols.size(); i++) {
                    int type = types.get(cols.get(i).toLowerCase(Locale.ROOT));
                    Object value = coerce(row.get(cols.get(i)), type);
                    if (value == null) {
                        ps.setNull(i + 1, type);
                    } else {
                        ps.setObject(i + 1, value);
                    }
                }
                ps.addBatch();
            }
            for (int r : ps.executeBatch()) {
                if (r >= 0 || r == Statement.SUCCESS_NO_INFO) {
                    inserted++;
                }
            }
        }
        return inserted;
    }

    /** Converts a JSON value to the Java type the JDBC driver expects for {@code sqlType}. */
    static Object coerce(Object value, int sqlType) {
        if (value == null) {
            return null;
        }
        switch (sqlType) {
            case Types.TINYINT, Types.SMALLINT, Types.INTEGER -> {
                return value instanceof Boolean b ? (b ? 1 : 0) : toNumber(value).intValue();
            }
            case Types.BIGINT -> {
                return value instanceof Boolean b ? (b ? 1L : 0L) : toNumber(value).longValue();
            }
            case Types.BIT, Types.BOOLEAN -> {
                if (value instanceof Boolean) {
                    return value;
                }
                return toNumber(value).intValue() != 0;
            }
            case Types.DECIMAL, Types.NUMERIC, Types.DOUBLE, Types.FLOAT, Types.REAL -> {
                return value instanceof BigDecimal ? value : new BigDecimal(value.toString());
            }
            case Types.TIMESTAMP, Types.TIMESTAMP_WITH_TIMEZONE -> {
                return value instanceof String s ? toTimestamp(s) : value;
            }
            case Types.DATE -> {
                return value instanceof String s && !s.isBlank()
                        ? java.sql.Date.valueOf(LocalDate.parse(s.length() > 10 ? s.substring(0, 10) : s))
                        : value;
            }
            case Types.CHAR, Types.VARCHAR, Types.LONGVARCHAR, Types.NCHAR, Types.NVARCHAR,
                 Types.LONGNVARCHAR, Types.CLOB -> {
                return value instanceof String ? value : stringify(value);
            }
            default -> {
                return value;
            }
        }
    }

    private static Number toNumber(Object value) {
        if (value instanceof Number n) {
            return n;
        }
        String s = value.toString().trim();
        return s.isEmpty() ? 0 : new BigDecimal(s);
    }

    private static Object toTimestamp(String s) {
        String v = s.trim();
        if (v.isEmpty() || v.startsWith("0000-00-00")) {
            return null;
        }
        try {
            return Timestamp.valueOf(LocalDateTime.parse(v.length() > 19 ? v.substring(0, 19) : v, SQL_DATE_TIME));
        } catch (DateTimeParseException notSqlFormat) {
            try {
                return Timestamp.from(OffsetDateTime.parse(v).toInstant());
            } catch (DateTimeParseException notIso) {
                return Timestamp.valueOf(LocalDateTime.parse(v));
            }
        }
    }

    private static String stringify(Object value) {
        if (value instanceof Map<?, ?> || value instanceof List<?>) {
            return new ObjectMapper().writeValueAsString(value);
        }
        return value.toString();
    }

    /** Totals for a summary line. */
    public static Map<String, Integer> totals(List<TableResult> results) {
        int seeded = 0, skipped = 0, rows = 0, failed = 0;
        for (TableResult r : results) {
            if (r.error() != null) {
                failed++;
            } else if (r.skipped()) {
                skipped++;
            } else if (r.rows() > 0) {
                seeded++;
                rows += r.rows();
            }
        }
        Map<String, Integer> t = new LinkedHashMap<>();
        t.put("seededTables", seeded);
        t.put("skippedTables", skipped);
        t.put("failedTables", failed);
        t.put("totalRows", rows);
        return t;
    }
}
