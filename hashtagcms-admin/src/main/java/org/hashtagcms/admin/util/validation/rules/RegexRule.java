package org.hashtagcms.admin.util.validation.rules;

import java.util.Map;
import java.util.regex.Pattern;

import org.hashtagcms.admin.util.validation.FieldLabel;
import org.hashtagcms.admin.util.validation.ValidationRule;
import org.springframework.stereotype.Component;

/** Laravel's {@code regex:/pattern/}: the value must match. Give it as its own list entry when the pattern holds "|". */
@Component
public class RegexRule implements ValidationRule {

    @Override
    public String getName() {
        return "regex";
    }

    @Override
    public String validate(String field, Object value, String[] params, Map<String, Object> allData) {
        if (value == null || value.toString().isEmpty() || params.length == 0) return null;
        if (!Pattern.compile(pattern(params[0])).matcher(value.toString()).find()) {
            return "The " + FieldLabel.of(field) + " field format is invalid.";
        }
        return null;
    }

    /** "/^\w+$/" -> "^\w+$" (PHP delimiters off); a pattern without delimiters is used as it is. */
    static String pattern(String param) {
        String p = param.trim();
        if (p.length() >= 2 && p.charAt(0) == '/' && p.lastIndexOf('/') > 0) {
            return p.substring(1, p.lastIndexOf('/'));
        }
        return p;
    }
}
