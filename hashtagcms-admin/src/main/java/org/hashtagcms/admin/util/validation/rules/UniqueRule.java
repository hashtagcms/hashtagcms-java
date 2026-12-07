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

    @Override
    public String validate(String field, Object value, String[] params, Map<String, Object> allData) {
        if (value == null || value.toString().isEmpty()) return null;

        if (params.length < 2) return null;

        String table = params[0];
        String column = params[1];
        String ignoreId = params.length > 2 ? params[2] : null;
        String idColumn = params.length > 3 ? params[3] : "id";

        String sql = "SELECT COUNT(*) FROM " + table + " WHERE " + column + " = ?";
        Object[] queryParams;

        if (ignoreId != null && !ignoreId.isEmpty()) {
            sql += " AND " + idColumn + " != ?";
            queryParams = new Object[]{value, ignoreId};
        } else {
            queryParams = new Object[]{value};
        }

        Integer count = jdbcTemplate.queryForObject(sql, Integer.class, queryParams);
        if (count != null && count > 0) {
            return "The " + FieldLabel.of(field) + " has already been taken.";
        }

        return null;
    }
}
