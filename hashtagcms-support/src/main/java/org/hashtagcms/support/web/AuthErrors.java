package org.hashtagcms.support.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

/**
 * The message for a failed sign-in or sign-up, carried in the session to the next page (like PHP's flashed errors).
 * It used to travel in the URL ({@code ?error_message=...}), so anyone could send a link that put their own sentence
 * on the login page (QA 2026-12-07, J9). The URL now carries only {@code error_code=1}.
 */
public final class AuthErrors {

    static final String SESSION_KEY = "htcms.auth.error";

    private AuthErrors() {
    }

    public static void put(HttpServletRequest request, String message) {
        if (request == null || message == null || message.isBlank()) return;
        request.getSession(true).setAttribute(SESSION_KEY, message);
    }

    /** The waiting message, once: it is removed as it is read. */
    public static String take(HttpServletRequest request) {
        if (request == null) return null;
        HttpSession session = request.getSession(false);
        if (session == null) return null;
        Object value = session.getAttribute(SESSION_KEY);
        session.removeAttribute(SESSION_KEY);
        return value == null ? null : value.toString();
    }
}
