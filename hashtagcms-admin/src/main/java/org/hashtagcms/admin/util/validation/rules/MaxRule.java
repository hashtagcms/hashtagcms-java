package org.hashtagcms.admin.util.validation.rules;

import org.hashtagcms.admin.util.validation.ValidationRule;
import java.util.Map;

@org.springframework.stereotype.Component
public class MaxRule implements ValidationRule {
    @Override
    public String getName() {
        return "max";
    }

    @Override
    public String validate(String field, Object value, String[] params, Map<String, Object> allData) {
        if (value == null || value.toString().isEmpty()) return null;
        
        try {
            int max = Integer.parseInt(params[0]);
            if (value.toString().length() > max) {
                return field + " must be at most " + max + " characters.";
            }
        } catch (Exception e) {
            // Log or ignore malformed rule
        }
        return null;
    }
}
