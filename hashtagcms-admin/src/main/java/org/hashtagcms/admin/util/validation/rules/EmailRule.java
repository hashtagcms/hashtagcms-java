package org.hashtagcms.admin.util.validation.rules;

import org.hashtagcms.admin.util.validation.FieldLabel;

import org.hashtagcms.admin.util.validation.ValidationRule;
import java.util.Map;
import java.util.regex.Pattern;

@org.springframework.stereotype.Component
public class EmailRule implements ValidationRule {
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[A-Za-z0-9+_.-]+@(.+)$");

    @Override
    public String getName() {
        return "email";
    }

    @Override
    public String validate(String field, Object value, String[] params, Map<String, Object> allData) {
        if (value == null || value.toString().isEmpty()) return null;

        if (!EMAIL_PATTERN.matcher(value.toString()).matches()) {
            return "The " + FieldLabel.of(field) + " field must be a valid email address.";
        }
        return null;
    }
}
