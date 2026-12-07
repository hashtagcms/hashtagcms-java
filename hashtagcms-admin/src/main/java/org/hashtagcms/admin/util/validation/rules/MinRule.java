package org.hashtagcms.admin.util.validation.rules;

import org.hashtagcms.admin.util.validation.FieldLabel;

import org.hashtagcms.admin.util.validation.ValidationRule;
import java.util.Map;

@org.springframework.stereotype.Component
public class MinRule implements ValidationRule {
    @Override
    public String getName() {
        return "min";
    }

    @Override
    public String validate(String field, Object value, String[] params, Map<String, Object> allData) {
        if (value == null || value.toString().isEmpty()) return null;

        try {
            int min = Integer.parseInt(params[0]);
            if (value.toString().length() < min) {
                return "The " + FieldLabel.of(field) + " field must be at least " + min + " characters.";
            }
        } catch (Exception e) {
            // Log or ignore malformed rule
        }
        return null;
    }
}
