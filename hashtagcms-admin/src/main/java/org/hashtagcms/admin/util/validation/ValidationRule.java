package org.hashtagcms.admin.util.validation;

import java.util.Map;

public interface ValidationRule {
    /**
     * Get the name of the rule (e.g. "required", "max")
     */
    String getName();

    /**
     * Validate the value
     * @param field The field name
     * @param value The value to validate
     * @param params Parameters for the rule (if any, e.g. ["255"] for max:255)
     * @param allData All data being validated
     * @return Error message if validation fails, null otherwise
     */
    String validate(String field, Object value, String[] params, Map<String, Object> allData);
}
