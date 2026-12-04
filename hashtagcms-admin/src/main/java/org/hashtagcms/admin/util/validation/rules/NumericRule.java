package org.hashtagcms.admin.util.validation.rules;

import org.hashtagcms.admin.util.validation.ValidationRule;
import java.util.Map;

@org.springframework.stereotype.Component
public class NumericRule implements ValidationRule {
    @Override
    public String getName() {
        return "numeric";
    }

    @Override
    public String validate(String field, Object value, String[] params, Map<String, Object> allData) {
        if (value != null && !value.toString().trim().isEmpty() && !value.toString().matches("-?\\d+(\\.\\d+)?")) {
            return field + " must be a number.";
        }
        return null;
    }
}
