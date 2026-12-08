package org.hashtagcms.admin.util.validation.rules;

import org.hashtagcms.admin.util.validation.FieldLabel;

import org.hashtagcms.admin.util.validation.ValidationRule;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class UniqueRule implements ValidationRule {
    private final JdbcTemplate jdbcTemplate;

    public UniqueRule(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public String getName() {
        return "unique";
    }

    private static final java.util.regex.Pattern IDENTIFIER = java.util.regex.Pattern.compile("[A-Za-z_][A-Za-z0-9_.]*");

    /**
     * Laravel's {@code unique:table,column,except,idColumn,whereColumn,whereValue,...}. {@code except} may be
     * {@code NULL}; each extra pair adds {@code AND whereColumn = whereValue}, or {@code IS NULL} / {@code IS NOT NULL}
     * for the values {@code NULL} / {@code NOT_NULL} (so {@code unique:users,email,NULL,id,deleted_at,NULL} skips
     * soft-deleted rows). A numeric except id or where value is bound as a number, which PostgreSQL needs for bigint
     * columns; the checked value itself is bound as given.
     */
    @Override
    public String validate(String field, Object value, String[] params, Map<String, Object> allData) {
        if (value == null || value.toString().isEmpty()) return null;

        if (params.length < 2) return null;

        String table = params[0].trim();
        String column = params[1].trim();
        String ignoreId = params.length > 2 ? params[2].trim() : null;
        String idColumn = params.length > 3 && !params[3].isBlank() ? params[3].trim() : "id";
        if (!IDENTIFIER.matcher(table).matches() || !IDENTIFIER.matcher(column).matches()
                || !IDENTIFIER.matcher(idColumn).matches()) {
            throw new IllegalArgumentException("unique: invalid table or column name");
        }

        StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM " + table + " WHERE " + column + " = ?");
        java.util.List<Object> queryParams = new java.util.ArrayList<>();
        queryParams.add(value);

        if (ignoreId != null && !ignoreId.isEmpty() && !"NULL".equalsIgnoreCase(ignoreId)) {
            sql.append(" AND ").append(idColumn).append(" <> ?");
            queryParams.add(typed(ignoreId));
        }
        for (int i = 4; i + 1 < params.length; i += 2) {
            String whereColumn = params[i].trim();
            String whereValue = params[i + 1].trim();
            if (!IDENTIFIER.matcher(whereColumn).matches()) {
                throw new IllegalArgumentException("unique: invalid column name " + whereColumn);
            }
            if ("NULL".equalsIgnoreCase(whereValue)) {
                sql.append(" AND ").append(whereColumn).append(" IS NULL");
            } else if ("NOT_NULL".equalsIgnoreCase(whereValue)) {
                sql.append(" AND ").append(whereColumn).append(" IS NOT NULL");
            } else {
                sql.append(" AND ").append(whereColumn).append(" = ?");
                queryParams.add(typed(whereValue));
            }
        }

        Integer count = jdbcTemplate.queryForObject(sql.toString(), Integer.class, queryParams.toArray());
        if (count != null && count > 0) {
            return "The " + FieldLabel.of(field) + " has already been taken.";
        }

        return null;
    }

    /** A whole number as a Long (PostgreSQL will not compare bigint with varchar), anything else as it is. */
    static Object typed(Object v) {
        if (v instanceof Number) return v;
        String s = v.toString().trim();
        if (s.matches("-?[1-9][0-9]{0,17}|0")) {
            return Long.valueOf(s);
        }
        return v;
    }
}
