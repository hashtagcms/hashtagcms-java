package org.hashtagcms.api.spi;

import org.springframework.boot.diagnostics.FailureAnalyzedException;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

import java.util.Locale;

/**
 * Where the frontend gets its data, set with {@code htcms.frontend.data.mode}.
 *
 * <ul>
 *   <li>{@code database} (default), or {@code local}: in-process, from the API module's services. For the bundle.</li>
 *   <li>{@code api}, or {@code remote}: over HTTP from a HashtagCMS API. No database connection.</li>
 * </ul>
 *
 * <p>The two names for each mode are equal and none of them logs a warning. The {@link Database} and {@link Api}
 * conditions guard the beans of each mode, so the result never depends on the order the auto-configurations
 * run in.</p>
 */
public enum FrontendDataMode {
    DATABASE,
    API;

    public static final String PROPERTY = "htcms.frontend.data.mode";

    /** The accepted values, for error messages. */
    public static final String ACCEPTED = "database, local, api, remote";

    /**
     * Reads a property value. Blank means the default, {@link #DATABASE}.
     *
     * @throws IllegalArgumentException for any other value
     */
    public static FrontendDataMode of(String value) {
        if (value == null || value.isBlank()) return DATABASE;
        return switch (value.trim().toLowerCase(Locale.ROOT)) {
            case "database", "local" -> DATABASE;
            case "api", "remote" -> API;
            default -> throw new IllegalArgumentException(
                    PROPERTY + "=" + value.trim() + " is not a valid value. Use one of: " + ACCEPTED + ".");
        };
    }

    /** The mode for a condition. A value that is not valid stops startup here, with the fix. */
    static FrontendDataMode forCondition(String value) {
        try {
            return of(value);
        } catch (IllegalArgumentException e) {
            throw new FailureAnalyzedException(e.getMessage(),
                    "Set " + PROPERTY + " to database (the default, for the bundle) or api "
                            + "(the frontend calls an API over HTTP).");
        }
    }

    /** Matches when the mode is {@code database} or {@code local}, or not set. */
    public static class Database implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            return forCondition(context.getEnvironment().getProperty(PROPERTY)) == DATABASE;
        }
    }

    /** Matches when the mode is {@code api} or {@code remote}. */
    public static class Api implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            return forCondition(context.getEnvironment().getProperty(PROPERTY)) == API;
        }
    }
}
