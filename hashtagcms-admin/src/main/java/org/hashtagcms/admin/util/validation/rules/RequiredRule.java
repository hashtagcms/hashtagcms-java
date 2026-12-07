package org.hashtagcms.admin.util.validation.rules;

import org.hashtagcms.admin.util.validation.FieldLabel;

import org.hashtagcms.admin.util.validation.ValidationRule;
import java.util.Map;

@org.springframework.stereotype.Component
public class RequiredRule implements ValidationRule {
    @Override
    public String getName() {
        return "required";
    }

    @Override
    public String validate(String field, Object value, String[] params, Map<String, Object> allData) {
        if (value == null || value.toString().trim().isEmpty()) {
            return "The " + FieldLabel.of(field) + " field is required.";
        }
        return null;
    }
}
