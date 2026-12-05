package org.hashtagcms.support.web;

import jakarta.servlet.http.HttpServletRequest;

/** Laravel's request checks, for answering JSON callers with JSON and browsers with redirects. */
public final class RequestKinds {

    private RequestKinds() {
    }

    /** Laravel {@code ajax()}: sent with {@code X-Requested-With: XMLHttpRequest}. */
    public static boolean ajax(HttpServletRequest request) {
        return "XMLHttpRequest".equalsIgnoreCase(request.getHeader("X-Requested-With"));
    }

    /** Laravel {@code wantsJson()}: JSON is the first type in {@code Accept}. */
    public static boolean wantsJson(HttpServletRequest request) {
        String accept = request.getHeader("Accept");
        if (accept == null || accept.isBlank()) return false;
        String first = accept.split(",")[0].trim().toLowerCase();
        return first.contains("/json") || first.contains("+json");
    }

    /** {@code ajax() || wantsJson()}. */
    public static boolean ajaxOrJson(HttpServletRequest request) {
        return ajax(request) || wantsJson(request);
    }

    /** A JSON string literal for {@code value} (quotes, backslashes and control characters escaped). */
    public static String jsonString(String value) {
        if (value == null) return "null";
        StringBuilder sb = new StringBuilder("\"");
        for (char c : value.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20 || c == '<' || c == '>' || c == '&') sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
                }
            }
        }
        return sb.append('"').toString();
    }
}
