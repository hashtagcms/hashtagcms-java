package org.hashtagcms.admin.util.validation.rules;

import org.hashtagcms.admin.util.validation.FieldLabel;

import org.hashtagcms.admin.util.validation.ValidationRule;

import java.util.Map;

/**
 * Laravel {@code between:min,max} for numbers: the value must lie from {@code min} to {@code max}. Empty values and
 * text that is not a number pass (pair it with {@code numeric}).
 */
@org.springframework.stereotype.Component
public class BetweenRule implements ValidationRule {
    @Override
    public String getName() {
        return "between";
    }

    @Override
    public String validate(String field, Object value, String[] params, Map<String, Object> allData) {
        if (value == null || value.toString().trim().isEmpty() || params.length < 2) return null;
        try {
            double v = Double.parseDouble(value.toString().trim());
            double min = Double.parseDouble(params[0].trim());
            double max = Double.parseDouble(params[1].trim());
            if (v < min || v > max) {
                return "The " + FieldLabel.of(field) + " field must be between " + params[0].trim() + " and " + params[1].trim() + ".";
            }
        } catch (NumberFormatException e) {
            return null;
        }
        return null;
    }
}
