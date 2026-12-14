package org.hashtagcms.admin.util;

import java.util.Locale;

import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.stereotype.Component;

/**
 * The admin's own form messages ("The alias "X" is already used by another hook.") by key, from
 * {@code validation.properties} like the rule messages, so they can be translated with a
 * {@code validation_<lang>.properties} file. The app's message source is asked first (so a host app
 * can override a key), then the admin's own {@code validation} bundle, so a message is found even when
 * the app does not set {@code spring.messages.basename}. Locale: the request's
 * ({@link LocaleContextHolder}), as for the rule messages.
 */
@Component
public class AdminMessages {

    private static final ResourceBundleMessageSource BUNDLE = new ResourceBundleMessageSource();
    static {
        BUNDLE.setBasename("validation");
        BUNDLE.setDefaultEncoding("UTF-8");
        BUNDLE.setFallbackToSystemLocale(false);
        BUNDLE.setUseCodeAsDefaultMessage(true);
    }

    private static volatile MessageSource appMessages;

    public AdminMessages(MessageSource messageSource) {
        appMessages = messageSource;
    }

    /** The message for {@code key} with {@code {0}}, {@code {1}}... filled from {@code args}. */
    public static String get(String key, Object... args) {
        Locale locale = LocaleContextHolder.getLocale();
        MessageSource app = appMessages;
        if (app != null) {
            String message = app.getMessage(key, args, null, locale);
            if (message != null) return message;
        }
        return BUNDLE.getMessage(key, args, locale);
    }
}
