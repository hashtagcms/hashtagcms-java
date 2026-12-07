package org.hashtagcms.admin.util.validation.rules;

import org.hashtagcms.admin.util.validation.FieldLabel;

import org.hashtagcms.admin.util.validation.ValidationRule;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class ExistsRule implements ValidationRule {
    private final JdbcTemplate jdbcTemplate;

    public ExistsRule(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public String getName() {
        return "exists";
    }

    @Override
    public String validate(String field, Object value, String[] params, Map<String, Object> allData) {
        if (value == null || value.toString().isEmpty()) return null;

        if (params.length < 2) return null;

        String table = params[0];
        String column = params[1];

        String sql = "SELECT COUNT(*) FROM " + table + " WHERE " + column + " = ?";
        Integer count = jdbcTemplate.queryForObject(sql, Integer.class, value);
        
        if (count == null || count == 0) {
            return "The selected " + FieldLabel.of(field) + " is invalid.";
        }

        return null;
    }
}
