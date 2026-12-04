package org.hashtagcms.core.db;

import org.springframework.jdbc.core.ArgumentPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;

import java.sql.PreparedStatement;

/**
 * Inserts a row and returns its generated {@code id} on every supported database.
 * {@code SELECT LAST_INSERT_ID()} is MySQL-only (and only right on the same connection);
 * a bare {@code RETURN_GENERATED_KEYS} makes PostgreSQL return every column. Asking the
 * driver for the {@code id} column by name works on both.
 */
public final class JdbcInserts {

    private JdbcInserts() {
    }

    /** Runs {@code insertSql} with {@code args} and returns the new row's id, or null. */
    public static Long insertReturningId(JdbcTemplate jdbc, String insertSql, Object... args) {
        KeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(insertSql, new String[]{"id"});
            new ArgumentPreparedStatementSetter(args).setValues(ps);
            return ps;
        }, keys);
        Number key = keys.getKeyList().isEmpty() ? null : firstNumber(keys);
        return key == null ? null : key.longValue();
    }

    private static Number firstNumber(KeyHolder keys) {
        for (Object v : keys.getKeyList().get(0).values()) {
            if (v instanceof Number n) {
                return n;
            }
        }
        return null;
    }
}
