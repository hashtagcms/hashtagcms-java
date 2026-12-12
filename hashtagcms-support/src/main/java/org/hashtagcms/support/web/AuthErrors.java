package org.hashtagcms.support.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The message for a failed sign-in or sign-up, carried in the session to the next page (like PHP's flashed errors).
 * It used to travel in the URL ({@code ?error_message=...}), so anyone could send a link that put their own sentence
 * on the login page (QA 2026-12-07, J9). The URL now carries only {@code error_code=1}.
 */
public final class AuthErrors {

    static final String SESSION_KEY = "htcms.auth.error";
    static final String FIELD_KEY = "htcms.auth.error.field";
    static final String OLD_KEY = "htcms.auth.old";
    /** Request attribute set by {@link #take}: the field errors, {@code {field: [message]}} (PHP {@code $errors}). */
    public static final String ERRORS_ATTR = "htcms.form.errors";
    /** Request attribute set by {@link #take}: the submitted values to put back in the form (PHP {@code old()}). */
    public static final String OLD_ATTR = "htcms.form.old";

    private AuthErrors() {
    }

    public static void put(HttpServletRequest request, String message) {
        if (request == null || message == null || message.isBlank()) return;
        request.getSession(true).setAttribute(SESSION_KEY, message);
    }

    /**
     * The message plus the form field it belongs to (shown under that field, as PHP does) and the values that were
     * typed (put back in the form; never a password).
     */
    public static void put(HttpServletRequest request, String message, String field, Map<String, String> old) {
        if (request == null || message == null || message.isBlank()) return;
        put(request, message);
        HttpSession session = request.getSession(true);
        if (field != null && !field.isBlank()) {
            session.setAttribute(FIELD_KEY, field);
        }
        if (old != null && !old.isEmpty()) {
            Map<String, String> copy = new LinkedHashMap<>();
            old.forEach((k, v) -> {
                if (k != null && v != null && !k.toLowerCase().contains("password")) copy.put(k, v);
            });
            session.setAttribute(OLD_KEY, copy);
        }
    }

    /**
     * The waiting message, once: it is removed as it is read. Its field error and the typed values, if any, are
     * removed too and set on the request as {@link #ERRORS_ATTR} and {@link #OLD_ATTR}.
     */
    public static String take(HttpServletRequest request) {
        if (request == null) return null;
        HttpSession session = request.getSession(false);
        if (session == null) return null;
        Object value = session.getAttribute(SESSION_KEY);
        Object field = session.getAttribute(FIELD_KEY);
        Object old = session.getAttribute(OLD_KEY);
        session.removeAttribute(SESSION_KEY);
        session.removeAttribute(FIELD_KEY);
        session.removeAttribute(OLD_KEY);
        if (value != null && field != null) {
            Map<String, List<String>> errors = new LinkedHashMap<>();
            errors.put(field.toString(), List.of(value.toString()));
            request.setAttribute(ERRORS_ATTR, errors);
        }
        if (old instanceof Map<?, ?>) {
            request.setAttribute(OLD_ATTR, old);
        }
        return value == null ? null : value.toString();
    }
}
