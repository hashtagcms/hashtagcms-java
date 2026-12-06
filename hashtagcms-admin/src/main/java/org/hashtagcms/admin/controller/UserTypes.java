package org.hashtagcms.admin.controller;

import org.hashtagcms.core.db.DatabaseVendor;
import org.hashtagcms.core.db.SqlDialect;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The author types the {@code users.user_type} column allows, read from the schema, as PHP's
 * {@code User::getUserTypes()} reads the MySQL enum. MySQL and MariaDB keep them in the enum, PostgreSQL and
 * SQLite in the column's CHECK constraint. When none can be read, {@link #DEFAULT}.
 */
final class UserTypes {

    static final List<String> DEFAULT = List.of("Visitor", "Staff");

    private static final Pattern QUOTED = Pattern.compile("'((?:[^']|'')*)'");
    private static final Pattern SQLITE_CHECK =
            Pattern.compile("CHECK\\s*\\(\\s*[\"`]?user_type[\"`]?\\s+IN\\s*\\(([^)]*)\\)", Pattern.CASE_INSENSITIVE);

    private UserTypes() {
    }

    static List<String> read(DataSource dataSource) {
        try {
            JdbcTemplate jdbc = new JdbcTemplate(dataSource);
            DatabaseVendor vendor = SqlDialect.of(dataSource).vendor();
            String definition = switch (vendor) {
                case MYSQL, MARIADB -> jdbc.queryForObject("SELECT COLUMN_TYPE FROM information_schema.COLUMNS "
                        + "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'users' AND COLUMN_NAME = 'user_type'", String.class);
                case POSTGRESQL -> jdbc.queryForList("SELECT pg_get_constraintdef(c.oid) FROM pg_constraint c "
                        + "JOIN pg_class t ON t.oid = c.conrelid WHERE t.relname = 'users' AND c.contype = 'c' "
                        + "AND pg_get_constraintdef(c.oid) LIKE '%user_type%'", String.class)
                        .stream().findFirst().orElse(null);
                case SQLITE -> sqliteCheck(jdbc.queryForObject(
                        "SELECT sql FROM sqlite_master WHERE type = 'table' AND name = 'users'", String.class));
                default -> null;
            };
            List<String> types = parse(definition);
            return types.isEmpty() ? DEFAULT : types;
        } catch (RuntimeException e) {
            return DEFAULT;
        }
    }

    /** The quoted values in {@code enum('Visitor','Staff')} or a CHECK definition, in order, without repeats. */
    static List<String> parse(String definition) {
        List<String> values = new ArrayList<>();
        if (definition == null) {
            return values;
        }
        Matcher m = QUOTED.matcher(definition);
        while (m.find()) {
            String v = m.group(1).replace("''", "'");
            if (!v.isEmpty() && !values.contains(v)) {
                values.add(v);
            }
        }
        return values;
    }

    /** The {@code IN (...)} list of the user_type CHECK in SQLite's CREATE TABLE text. */
    static String sqliteCheck(String createTable) {
        if (createTable == null) {
            return null;
        }
        Matcher m = SQLITE_CHECK.matcher(createTable);
        return m.find() ? m.group(1) : null;
    }
}
