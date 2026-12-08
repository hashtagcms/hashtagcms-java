package org.hashtagcms.app.cli;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads a table's columns from the live database for the code generators (PHP: {@code Common::getTableColumns}).
 * Uses JDBC metadata, so it works the same on MySQL, MariaDB, PostgreSQL, SQLite and H2; on MySQL and MariaDB
 * it also reads the values of {@code enum(...)} columns.
 */
final class TableSchema {

    private static final Pattern SAFE = Pattern.compile("[A-Za-z_][A-Za-z0-9_]{0,63}");
    private static final Pattern ENUM = Pattern.compile("^enum\\((.*)\\)$", Pattern.CASE_INSENSITIVE);

    private TableSchema() {
    }

    /** One column. {@code base} is the type as PHP's {@code portableColumnType} names it, e.g. {@code varchar}. */
    record Column(String name, String typeName, int jdbcType, int size, boolean nullable, String defaultValue,
                  boolean autoIncrement, boolean primaryKey, List<String> enumValues) {

        boolean isForeignKey() {
            return name.endsWith("_id");
        }

        /**
         * The column's type as PHP's {@code portableColumnType} writes it, so the rules match PHP's:
         * varchar, text, boolean, tinyint, int, bigint, decimal, float, double, timestamp, date, time, enum or the raw name.
         */
        String base() {
            String t = typeName == null ? "" : typeName.toLowerCase(Locale.ROOT);
            if (!enumValues.isEmpty() || t.startsWith("enum")) return "enum";
            if (t.contains("text") || t.contains("clob") || jdbcType == Types.LONGVARCHAR
                    || jdbcType == Types.LONGNVARCHAR || jdbcType == Types.CLOB || jdbcType == Types.NCLOB) return "text";
            if (jdbcType == Types.BIT || jdbcType == Types.BOOLEAN || t.equals("bool") || t.equals("boolean")) return "boolean";
            if (jdbcType == Types.TINYINT && size == 1) return "boolean"; // MySQL tinyint(1)
            if (t.contains("timestamp") || t.contains("datetime") || jdbcType == Types.TIMESTAMP
                    || jdbcType == Types.TIMESTAMP_WITH_TIMEZONE) return "timestamp";
            if (jdbcType == Types.DATE || t.equals("date")) return "date";
            if (jdbcType == Types.TIME || t.equals("time")) return "time";
            if (jdbcType == Types.TINYINT || jdbcType == Types.SMALLINT || t.startsWith("smallint") || t.startsWith("tinyint")
                    || t.equals("int2")) return "tinyint";
            if (jdbcType == Types.BIGINT || t.startsWith("bigint") || t.equals("int8")) return "bigint";
            if (jdbcType == Types.INTEGER || t.startsWith("int") || t.startsWith("mediumint")) return "int";
            if (jdbcType == Types.DECIMAL || jdbcType == Types.NUMERIC || t.startsWith("decimal") || t.startsWith("numeric")) {
                return "decimal";
            }
            if (jdbcType == Types.FLOAT || jdbcType == Types.REAL || t.startsWith("float") || t.equals("real")) return "float";
            if (jdbcType == Types.DOUBLE || t.startsWith("double")) return "double";
            if (jdbcType == Types.CHAR || jdbcType == Types.VARCHAR || jdbcType == Types.NCHAR || jdbcType == Types.NVARCHAR
                    || t.contains("char")) return "varchar";
            return t;
        }

        /**
         * The form field for the column (PHP: {@code classifyColumn}): select, color, checkbox, textarea, date,
         * datetime, decimal, number, enum or text. A small-integer column defaulting to 0 or 1 is a checkbox too:
         * PostgreSQL and SQLite store CMS flags as smallint where MySQL uses tinyint(1).
         */
        String kind() {
            if (isForeignKey()) return "select";
            if (name.contains("color")) return "color";
            String base = base();
            if ("boolean".equals(base)) return "checkbox";
            if ("tinyint".equals(base) && defaultValue != null && defaultValue.matches("'?[01]'?")) return "checkbox";
            return switch (base) {
                case "text" -> "textarea";
                case "date" -> "date";
                case "timestamp" -> "datetime";
                case "decimal", "float", "double" -> "decimal";
                case "int", "bigint", "tinyint" -> "number";
                case "enum" -> "enum";
                default -> "text";
            };
        }
    }

    /** True when the name is a plain identifier (letters, digits, underscore). */
    static boolean isSafe(String table) {
        return table != null && SAFE.matcher(table).matches();
    }

    /** The table's columns in table order, or an empty list when it does not exist. */
    static List<Column> read(DataSource dataSource, String table) {
        if (!isSafe(table)) return List.of();
        try (Connection connection = dataSource.getConnection()) {
            DatabaseMetaData meta = connection.getMetaData();
            String catalog = connection.getCatalog();
            String schema = schemaOf(connection);
            Set<String> names = new LinkedHashSet<>(List.of(table, table.toLowerCase(Locale.ROOT), table.toUpperCase(Locale.ROOT)));
            for (String name : names) {
                for (String s : schema == null ? new String[]{null} : new String[]{schema, null}) {
                    List<Column> columns = columns(connection, meta, catalog, s, name);
                    if (!columns.isEmpty()) return columns;
                }
            }
            return List.of();
        } catch (SQLException e) {
            throw new IllegalStateException("Could not read the columns of " + table + ": " + e.getMessage(), e);
        }
    }

    private static String schemaOf(Connection connection) {
        try {
            String schema = connection.getSchema();
            return schema == null || schema.isBlank() ? null : schema;
        } catch (Throwable e) {
            return null;
        }
    }

    private static List<Column> columns(Connection connection, DatabaseMetaData meta, String catalog, String schema,
                                        String table) throws SQLException {
        Set<String> primaryKey = new LinkedHashSet<>();
        try (ResultSet rs = meta.getPrimaryKeys(catalog, schema, table)) {
            while (rs.next()) primaryKey.add(rs.getString("COLUMN_NAME"));
        } catch (SQLException ignored) {
            // some drivers can't; "id" is assumed below
        }
        record Raw(String name, String type, int jdbc, int size, boolean nullable, String def, boolean auto) {
        }
        List<Raw> raws = new ArrayList<>();
        try (ResultSet rs = meta.getColumns(catalog, schema, table, "%")) {
            while (rs.next()) {
                if (schema == null && catalog != null && rs.getString("TABLE_CAT") != null
                        && !catalog.equalsIgnoreCase(rs.getString("TABLE_CAT"))) {
                    continue; // same table name in another database
                }
                String auto = safeString(rs, "IS_AUTOINCREMENT");
                raws.add(new Raw(rs.getString("COLUMN_NAME"), rs.getString("TYPE_NAME"), rs.getInt("DATA_TYPE"),
                        rs.getInt("COLUMN_SIZE"), rs.getInt("NULLABLE") != DatabaseMetaData.columnNoNulls,
                        unquote(rs.getString("COLUMN_DEF")), "YES".equalsIgnoreCase(auto)));
            }
        }
        if (raws.isEmpty()) return List.of();
        Map<String, List<String>> enums = mysqlEnums(connection, meta, table);
        if (primaryKey.isEmpty() && raws.stream().anyMatch(r -> "id".equals(r.name()))) primaryKey.add("id");
        List<Column> columns = new ArrayList<>();
        for (Raw r : raws) {
            columns.add(new Column(r.name(), r.type(), r.jdbc(), r.size(), r.nullable(), r.def(), r.auto(),
                    primaryKey.contains(r.name()), enums.getOrDefault(r.name(), List.of())));
        }
        return columns;
    }

    private static String safeString(ResultSet rs, String column) {
        try {
            return rs.getString(column);
        } catch (SQLException e) {
            return null;
        }
    }

    private static String unquote(String value) {
        if (value == null) return null;
        String v = value.trim();
        // PostgreSQL writes defaults as '0'::smallint
        int cast = v.indexOf("::");
        if (cast > 0) v = v.substring(0, cast);
        if (v.length() >= 2 && v.startsWith("'") && v.endsWith("'")) v = v.substring(1, v.length() - 1);
        return v;
    }

    /** enum('a','b') values per column, read from information_schema on MySQL and MariaDB. */
    private static Map<String, List<String>> mysqlEnums(Connection connection, DatabaseMetaData meta, String table) {
        Map<String, List<String>> out = new HashMap<>();
        try {
            String product = meta.getDatabaseProductName().toLowerCase(Locale.ROOT);
            if (!product.contains("mysql") && !product.contains("mariadb")) return out;
            try (PreparedStatement ps = connection.prepareStatement("SELECT COLUMN_NAME, COLUMN_TYPE FROM information_schema.COLUMNS"
                    + " WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ?")) {
                ps.setString(1, table);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        List<String> values = enumValues(rs.getString(2));
                        if (!values.isEmpty()) out.put(rs.getString(1), values);
                    }
                }
            }
        } catch (SQLException ignored) {
            // no enum values: the column becomes a text field
        }
        return out;
    }

    /** {@code enum('draft','published')} gives [draft, published]. */
    static List<String> enumValues(String columnType) {
        if (columnType == null) return List.of();
        Matcher m = ENUM.matcher(columnType.trim());
        if (!m.matches()) return List.of();
        List<String> values = new ArrayList<>();
        Matcher item = Pattern.compile("'((?:[^']|'')*)'").matcher(m.group(1));
        while (item.find()) values.add(item.group(1).replace("''", "'"));
        return values;
    }
}
