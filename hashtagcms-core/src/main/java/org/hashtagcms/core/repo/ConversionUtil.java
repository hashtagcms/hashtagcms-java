package org.hashtagcms.core.repo;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.convert.ApplicationConversionService;
import org.springframework.core.convert.ConversionService;
import org.springframework.stereotype.Component;

@Component
public class ConversionUtil {

    /** The web app's conversion service; a command run without the web server (cms:install) has none. */
    @Autowired(required = false)
    private ConversionService conversionService = ApplicationConversionService.getSharedInstance();

    public  <T> T convertValue(Class<T> targetType, Object value, String name) {
        if (value == null) return null;

        if (targetType.isInstance(value)) {
            return targetType.cast(value);
        }

        if (conversionService != null && conversionService.canConvert(value.getClass(), targetType)) {
            try {
                return conversionService.convert(value, targetType);
            } catch (Exception ignored) {
                // fall through to custom parsing
            }
        }

        // Custom fallback 1: java.util.Date parsing from String
        if (java.util.Date.class.isAssignableFrom(targetType) && value instanceof String s) {
            String str = s.trim();
            if (str.isEmpty()) return null;
            String[] patterns = {
                    "yyyy-MM-dd HH:mm:ss",
                    "yyyy-MM-dd'T'HH:mm:ss",
                    "yyyy-MM-dd'T'HH:mm",
                    "yyyy-MM-dd",
                    "yyyy/MM/dd HH:mm:ss",
                    "yyyy/MM/dd"
            };
            for (String p : patterns) {
                try {
                    java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat(p);
                    sdf.setLenient(false);
                    return targetType.cast(sdf.parse(str));
                } catch (Exception ignored) {}
            }
        }

        // Custom fallback 2: Enum parsing from String (case-insensitive)
        if (targetType.isEnum() && value instanceof String s) {
            String str = s.trim();
            for (T enumConstant : targetType.getEnumConstants()) {
                if (((Enum<?>) enumConstant).name().equalsIgnoreCase(str)) {
                    return enumConstant;
                }
            }
            // If "Admin" or "Staff" requested on UserType:
            if ("Admin".equalsIgnoreCase(str)) {
                for (T enumConstant : targetType.getEnumConstants()) {
                    if ("Staff".equalsIgnoreCase(((Enum<?>) enumConstant).name())) {
                        return enumConstant;
                    }
                }
            }
        }

        // Custom fallback 3: Numbers from String
        if (Number.class.isAssignableFrom(targetType) && value instanceof String s) {
            String str = s.trim();
            if (str.isEmpty()) return null;
            try {
                if (targetType == Long.class) return targetType.cast(Long.valueOf(str));
                if (targetType == Integer.class) return targetType.cast(Integer.valueOf(str));
                if (targetType == Double.class) return targetType.cast(Double.valueOf(str));
                if (targetType == Float.class) return targetType.cast(Float.valueOf(str));
                if (targetType == Byte.class) return targetType.cast(Byte.valueOf(str));
                if (targetType == java.math.BigDecimal.class) return targetType.cast(new java.math.BigDecimal(str));
            } catch (Exception ignored) {}
        }

        // Shown to the person who filled the form: say which field and what it needs, not the Java type.
        String field = name == null ? "value" : name.replace('_', ' ').trim();
        String kind = Number.class.isAssignableFrom(targetType) ? (targetType == Double.class || targetType == Float.class
                || targetType == java.math.BigDecimal.class ? "a number" : "a whole number")
                : java.util.Date.class.isAssignableFrom(targetType) || java.time.temporal.Temporal.class.isAssignableFrom(targetType) ? "a date"
                : targetType == Boolean.class ? "yes or no"
                : targetType.isEnum() ? "one of the listed values"
                : "a valid " + targetType.getSimpleName().toLowerCase();
        throw new RuntimeException(String.format("The %s field must be %s (you entered \"%s\").", field, kind, value));
    }
}
