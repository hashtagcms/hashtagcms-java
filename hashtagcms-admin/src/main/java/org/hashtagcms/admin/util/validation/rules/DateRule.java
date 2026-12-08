package org.hashtagcms.admin.util.validation.rules;

import org.hashtagcms.admin.util.validation.FieldLabel;
import org.hashtagcms.admin.util.validation.ValidationRule;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;

/**
 * Laravel {@code date}: a date ({@code 2026-12-08}), a date and time ({@code 2026-12-08 10:30[:00]},
 * the {@code datetime-local} form {@code 2026-12-08T10:30}) or an ISO date-time with an offset.
 * Empty values pass (use {@code required} for those). {@code cms:validator} writes it for
 * timestamp columns, as PHP does.
 */
@org.springframework.stereotype.Component
public class DateRule implements ValidationRule {

    private static final List<DateTimeFormatter> DATE_TIMES = List.of(
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"),
            DateTimeFormatter.ISO_LOCAL_DATE_TIME);

    @Override
    public String getName() {
        return "date";
    }

    @Override
    public String validate(String field, Object value, String[] params, Map<String, Object> allData) {
        if (value == null || value.toString().trim().isEmpty()) return null;
        return isDate(value.toString().trim()) ? null : "The " + FieldLabel.of(field) + " field must be a valid date.";
    }

    static boolean isDate(String text) {
        try {
            LocalDate.parse(text);
            return true;
        } catch (DateTimeParseException ignored) {
            // try the date-time forms
        }
        for (DateTimeFormatter format : DATE_TIMES) {
            try {
                LocalDateTime.parse(text, format);
                return true;
            } catch (DateTimeParseException ignored) {
                // next form
            }
        }
        try {
            OffsetDateTime.parse(text);
            return true;
        } catch (DateTimeParseException e) {
            return false;
        }
    }
}
