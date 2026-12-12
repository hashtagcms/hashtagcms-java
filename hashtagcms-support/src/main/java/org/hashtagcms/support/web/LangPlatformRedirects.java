package org.hashtagcms.support.web;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Shared helpers for keeping the frontend {@code /[lang]/[platform]} URL prefix on
 * server-issued redirects (login/logout, register, password reset, required-login bounces).
 *
 * <p>The frontend {@code LangPlatformResolveFilter} resolves and strips the prefix from the
 * incoming request and records what it found as the request attributes defined here. This
 * class lives in {@code hashtagcms-core} so that both the Spring Security handlers (core)
 * and the frontend controllers can reconstruct the prefix without a module cycle — the
 * attribute <em>names</em> are the single source of truth, shared by the filter that sets
 * them and everything that reads them.</p>
 *
 * <p>This is the redirect-side counterpart of the {@code htcms_get_path} link helper: a link
 * rendered on {@code /hi/web/…} keeps the prefix, and so should the redirect that login,
 * logout or registration issues.</p>
 */
public final class LangPlatformRedirects {

    /** Request attribute: {@code Boolean.TRUE} when a language segment was present in the URL. */
    public static final String ATTR_FOUND_LANG = "htcms.foundLangInUrl";
    /** Request attribute: {@code Boolean.TRUE} when a platform segment was present in the URL. */
    public static final String ATTR_FOUND_PLATFORM = "htcms.foundPlatformInUrl";
    /** Request attribute: resolved language ISO code from the URL. */
    public static final String ATTR_LANG = "htcms.lang";
    /** Request attribute: resolved platform link-rewrite from the URL. */
    public static final String ATTR_PLATFORM = "htcms.platform";
    /** Request attribute: the original (pre-strip) servlet path, e.g. {@code /hi/web/profile}. */
    public static final String ATTR_ORIGINAL_SERVLET_PATH = "htcms.originalServletPath";

    private LangPlatformRedirects() {
    }

    /**
     * The {@code lang/platform} segment for the current request — {@code "hi/web"},
     * {@code "hi"}, {@code "web"}, or {@code ""} when the URL carried no prefix. Built only
     * from segments the URL actually contained (mirrors what {@code htcms_get_path} prepends).
     */
    public static String prefix(HttpServletRequest request) {
        if (request == null) {
            return "";
        }
        boolean foundLang = Boolean.TRUE.equals(request.getAttribute(ATTR_FOUND_LANG));
        boolean foundPlatform = Boolean.TRUE.equals(request.getAttribute(ATTR_FOUND_PLATFORM));
        String lang = asString(request.getAttribute(ATTR_LANG));
        String platform = asString(request.getAttribute(ATTR_PLATFORM));
        StringBuilder sb = new StringBuilder();
        if (foundLang && lang != null && !lang.isBlank()) {
            sb.append(lang);
        }
        if (foundPlatform && platform != null && !platform.isBlank()) {
            if (sb.length() > 0) {
                sb.append('/');
            }
            sb.append(platform);
        }
        return sb.toString();
    }

    /**
     * Prefix a context-relative path (e.g. {@code /login}, {@code /password/reset?x=1}) with the
     * request's {@code lang/platform} segment, preserving any query string. When the request has
     * no prefix the path is returned unchanged. The result stays context-relative (no context
     * path is added) so it composes with Spring's {@code redirect:} view / {@code RedirectStrategy}.
     */
    public static String apply(HttpServletRequest request, String path) {
        String prefix = prefix(request);
        if (prefix.isEmpty()) {
            return path;
        }
        if (path == null || path.isEmpty() || "/".equals(path)) {
            return "/" + prefix; // no trailing slash: it would be redirected to this
        }
        String p = path;
        String query = "";
        int q = p.indexOf('?');
        if (q >= 0) {
            query = p.substring(q);
            p = p.substring(0, q);
        }
        String u = p.startsWith("/") ? p.substring(1) : p;
        String full = u.isEmpty() ? "/" + prefix : "/" + prefix + "/" + u;
        full = full.replaceAll("/{2,}", "/");
        return full + query;
    }

    private static String asString(Object o) {
        return o instanceof String s ? s : null;
    }
}
