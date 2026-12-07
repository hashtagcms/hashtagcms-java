package org.hashtagcms.admin.util.validation.rules;

import org.hashtagcms.admin.util.validation.FieldLabel;

import org.hashtagcms.admin.util.validation.ValidationRule;

import java.util.Map;

/** Laravel {@code integer}: a whole number; empty values pass (use {@code required} for those). */
@org.springframework.stereotype.Component
public class IntegerRule implements ValidationRule {
    @Override
    public String getName() {
        return "integer";
    }

    @Override
    public String validate(String field, Object value, String[] params, Map<String, Object> allData) {
        if (value != null && !value.toString().trim().isEmpty() && !value.toString().trim().matches("-?\\d+")) {
            return "The " + FieldLabel.of(field) + " field must be an integer.";
        }
        return null;
    }
}
