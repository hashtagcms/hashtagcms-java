package org.hashtagcms.support.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.web.util.matcher.RequestMatcher;

import java.util.Set;

/**
 * Decides which requests must carry a CSRF token.
 *
 * <ul>
 *   <li>Unsafe methods (POST, PUT, PATCH, DELETE) everywhere except the token-authenticated
 *       API ({@code <api prefix>/**}) and the pre-auth installer ({@code /install/**}).</li>
 *   <li>Also the few GET endpoints that change state: admin {@code destroy} and {@code publish},
 *       the admin site and language switch, and the API cache-clear endpoints. A browser fetches
 *       a GET for any {@code <img>} or link, so without this an image on any page an admin visits
 *       could delete content. The admin UI calls these with axios, which sends the token in the
 *       {@code X-CSRF-TOKEN} header from the page's {@code csrf-token} meta tag. API callers that
 *       send {@code Authorization: Bearer} are exempt, since a forged request can't carry it.</li>
 * </ul>
 */
public class CsrfProtectionMatcher implements RequestMatcher {

    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "TRACE", "OPTIONS");

    private final String adminPrefix;
    private final String apiPrefix;

    public CsrfProtectionMatcher(String adminPrefix, String apiPrefix) {
        this.adminPrefix = normalize(adminPrefix, "/admin");
        this.apiPrefix = normalize(apiPrefix, "/api/hashtagcms");
    }

    @Override
    public boolean matches(HttpServletRequest request) {
        String path = path(request);
        if (path.equals("/install") || path.startsWith("/install/")) {
            return false;
        }
        // The frontend's cache-clear endpoint is called by scripts with the internal key, not from a browser.
        if (path.equals("/cms/cache/clear")) {
            return false;
        }
        // Page-view counting (HashtagCms.Analytics, often sent with navigator.sendBeacon, which can't add a token):
        // it only bumps a read counter, like PHP's api kpi/v1/publish, which has no CSRF check either.
        if (path.equals("/analytics/publish") || path.equals("/kpi/publish")) {
            return false;
        }
        boolean api = path.equals(apiPrefix) || path.startsWith(apiPrefix + "/");
        String method = request.getMethod() == null ? "GET" : request.getMethod().toUpperCase();
        if (!SAFE_METHODS.contains(method)) {
            return !api;
        }
        return isStateChangingGet(path, api) && !hasBearerToken(request);
    }

    boolean isStateChangingGet(String path, boolean api) {
        if (api) {
            return path.contains("/cache/clear-") || path.contains("/cache/v1/clear-");
        }
        if (!path.startsWith(adminPrefix + "/")) {
            return false;
        }
        String rest = path.substring(adminPrefix.length());
        if (rest.startsWith("/ajax/setSiteId") || rest.startsWith("/ajax/setLanguage")) {
            return true;
        }
        for (String segment : rest.split("/")) {
            if (segment.equals("destroy") || segment.equals("publish")) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasBearerToken(HttpServletRequest request) {
        String auth = request.getHeader("Authorization");
        return auth != null && auth.regionMatches(true, 0, "Bearer ", 0, 7);
    }

    private static String path(HttpServletRequest request) {
        String uri = request.getRequestURI() == null ? "" : request.getRequestURI();
        String ctx = request.getContextPath();
        if (ctx != null && !ctx.isEmpty() && uri.startsWith(ctx)) {
            uri = uri.substring(ctx.length());
        }
        int semi = uri.indexOf(';');
        if (semi >= 0) {
            uri = uri.substring(0, semi);
        }
        return uri.isEmpty() ? "/" : uri;
    }

    private static String normalize(String prefix, String fallback) {
        if (prefix == null || prefix.isBlank()) {
            return fallback;
        }
        String s = prefix.trim();
        if (!s.startsWith("/")) {
            s = "/" + s;
        }
        while (s.length() > 1 && s.endsWith("/")) {
            s = s.substring(0, s.length() - 1);
        }
        return s;
    }
}
