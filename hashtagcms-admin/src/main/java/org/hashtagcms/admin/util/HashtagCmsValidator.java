package org.hashtagcms.admin.util;

import org.hashtagcms.admin.util.validation.ValidationRule;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Component
public class HashtagCmsValidator {

    private final Map<String, ValidationRule> rulesMap;
    private final org.springframework.context.MessageSource messageSource;

    @Autowired
    public HashtagCmsValidator(List<ValidationRule> validationRules, org.springframework.context.MessageSource messageSource) {
        this.rulesMap = validationRules.stream()
                .collect(Collectors.toMap(ValidationRule::getName, rule -> rule));
        this.messageSource = messageSource;
    }

    /**
     * Validate data against rules
     * @param data The data to validate
     * @param rules The rules to apply (e.g. {"field": "required|max:255"})
     * @return ValidationResult containing errors if any
     */
    public ValidationResult validate(Map<String, Object> data, Map<String, String> rules) {
        return validate(data, rules, new HashMap<>());
    }

    /**
     * Validate data against rules with custom messages
     * @param data The data to validate
     * @param rules The rules to apply
     * @param customMessages Custom error messages (e.g. {"field.required": "Please enter a name"})
     * @return ValidationResult
     */
    public ValidationResult validate(Map<String, Object> data, Map<String, String> rules, Map<String, String> customMessages) {
        Map<String, String> errors = new HashMap<>();

        for (Map.Entry<String, String> entry : rules.entrySet()) {
            String field = entry.getKey();
            String ruleString = entry.getValue();
            Object value = data.get(field);

            String[] ruleList = ruleString.split("\\|");

            for (String rulePart : ruleList) {
                String[] ruleAndParams = rulePart.split(":");
                String ruleName = ruleAndParams[0];
                String[] params = ruleAndParams.length > 1 ? ruleAndParams[1].split(",") : new String[0];

                ValidationRule rule = rulesMap.get(ruleName);
                if (rule != null) {
                    String error = rule.validate(field, value, params, data);
                    if (error != null) {
                        // Resolve message
                        String customKey = field + "." + ruleName;
                        String defaultKey = "validation." + ruleName;
                        
                        Object[] messageParams = new Object[params.length + 1];
                        // The field as a person reads it ("page content"), never the column name ("lang_page_content").
                        messageParams[0] = org.hashtagcms.admin.util.validation.FieldLabel.of(field);
                        System.arraycopy(params, 0, messageParams, 1, params.length);

                        java.util.Locale locale = org.springframework.context.i18n.LocaleContextHolder.getLocale();
                        
                        // Priority 1: customMessages map passed to method
                        String message = customMessages.get(customKey);
                        
                        // Priority 2: MessageSource with customKey (field.rule)
                        if (message == null) {
                            message = messageSource.getMessage(customKey, messageParams, null, locale);
                        }
                        
                        // Priority 3: MessageSource with defaultKey (validation.rule)
                        if (message == null) {
                            message = messageSource.getMessage(defaultKey, messageParams, null, locale);
                        }
                        
                        // Priority 4: Default error from rule class
                        if (message == null) {
                            message = error;
                        }
                        
                        errors.put(field, message);
                        break; // Stop at first error for this field
                    }
                }
            }
        }
        return new ValidationResult(errors);
    }

    public static class ValidationResult {
        private final Map<String, String> errors;

        public ValidationResult(Map<String, String> errors) {
            this.errors = errors;
        }

        public boolean fails() {
            return !errors.isEmpty();
        }

        public Map<String, String> getErrors() {
            return errors;
        }
    }
}
