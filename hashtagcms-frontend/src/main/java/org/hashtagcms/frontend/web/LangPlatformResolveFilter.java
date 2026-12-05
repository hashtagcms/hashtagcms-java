package org.hashtagcms.frontend.web;

import org.hashtagcms.api.gateway.ContentGateway;
import org.hashtagcms.support.web.LangPlatformRedirects;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;

/**
 * Resolves and strips an optional leading {@code /[lang]/[platform]} prefix from the
 * request path, mirroring the PHP Laravel LanguageResolver/PlatformResolver middleware.
 *
 * <p>The frontend URL grammar is {@code /[lang]/[platform]/<category…>} where a leading
 * language (matched by ISO code) and platform (matched by link-rewrite) are optional.
 * Rather than teaching every endpoint (login, register, newsletter, password reset, …)
 * about that prefix, this filter runs <b>before</b> Spring Security and MVC and presents
 * the <i>stripped</i> path to them via a {@link HttpServletRequestWrapper}. So a POST to
 * {@code /en/web/login} is processed by Spring Security as {@code /login}, and a GET of
 * {@code /hi/web/example} is routed as {@code /example} — while the resolved language and
 * platform are stashed as request attributes for {@link org.hashtagcms.frontend.controller.HomeController}
 * and the {@code htcms_get_path} link helper.</p>
 *
 * <p>This is the single point that gives every frontend endpoint language/platform parity,
 * matching PHP where the prefix is resolved globally by middleware.</p>
 */
@Slf4j
public class LangPlatformResolveFilter extends OncePerRequestFilter {

    /** Request attribute: {@code true} when a language segment was present in the URL. */
    public static final String ATTR_FOUND_LANG = LangPlatformRedirects.ATTR_FOUND_LANG;
    /** Request attribute: {@code true} when a platform segment was present in the URL. */
    public static final String ATTR_FOUND_PLATFORM = LangPlatformRedirects.ATTR_FOUND_PLATFORM;
    /** Request attribute: resolved language ISO code from the URL. */
    public static final String ATTR_LANG = LangPlatformRedirects.ATTR_LANG;
    /** Request attribute: resolved platform link-rewrite from the URL. */
    public static final String ATTR_PLATFORM = LangPlatformRedirects.ATTR_PLATFORM;

    /**
     * First path segments that never carry the frontend lang/platform grammar — skipped
     * up front to avoid needless language/platform lookups (and any path rewriting) on
     * admin, API, static-resource and infrastructure requests.
     */
    private static final Set<String> SKIP_FIRST = Set.of(
            "admin", "api", "assets", "webjars", "storage", "uploads", "media", "actuator", "health",
            "install", "oauth", "favicon.ico", "robots.txt", "sitemap.xml");

    private final ContentGateway contentGateway;
    private final SiteResolver siteResolver;

    /** @param siteResolver the request's site, whose languages and platforms the URL segments are checked against */
    public LangPlatformResolveFilter(ContentGateway contentGateway, SiteResolver siteResolver) {
        this.contentGateway = contentGateway;
        this.siteResolver = siteResolver;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String servletPath = request.getServletPath();
        String stripped = resolveAndStrip(request, servletPath);
        if (stripped == null) {
            // No lang/platform prefix present (or a skipped root) — pass through unchanged.
            chain.doFilter(request, response);
            return;
        }
        chain.doFilter(new StrippedPathRequest(request, stripped), response);
    }

    /**
     * Peel an optional leading language (by ISO code) then platform (by link-rewrite) from
     * {@code servletPath}, recording what was found as request attributes. Returns the
     * remaining application path (always starting with {@code /}) when a prefix was stripped,
     * or {@code null} when nothing was consumed and the request should pass through untouched.
     */
    private String resolveAndStrip(HttpServletRequest request, String servletPath) {
        if (servletPath == null || servletPath.isEmpty() || "/".equals(servletPath)) {
            return null;
        }
        String path = servletPath.startsWith("/") ? servletPath.substring(1) : servletPath;
        int firstSlash = path.indexOf('/');
        String first = firstSlash >= 0 ? path.substring(0, firstSlash) : path;
        if (first.isEmpty() || SKIP_FIRST.contains(first)) {
            return null;
        }

        String[] segs = path.split("/");
        int idx = 0;
        String lang = null;
        String platform = null;
        if (idx < segs.length && isKnownLang(request, segs[idx])) {
            lang = segs[idx];
            idx++;
        }
        if (idx < segs.length && isKnownPlatform(request, segs[idx])) {
            platform = segs[idx];
            idx++;
        }
        if (lang == null && platform == null) {
            return null; // nothing to strip
        }

        // Keep the original (prefixed) path so downstream redirects (e.g. the required-login
        // bounce) can send the visitor back to the localized URL they asked for.
        request.setAttribute(LangPlatformRedirects.ATTR_ORIGINAL_SERVLET_PATH, servletPath);
        if (lang != null) {
            request.setAttribute(ATTR_FOUND_LANG, Boolean.TRUE);
            request.setAttribute(ATTR_LANG, lang);
        }
        if (platform != null) {
            request.setAttribute(ATTR_FOUND_PLATFORM, Boolean.TRUE);
            request.setAttribute(ATTR_PLATFORM, platform);
        }

        StringBuilder remainder = new StringBuilder();
        for (int i = idx; i < segs.length; i++) {
            if (!segs[i].isEmpty()) {
                remainder.append('/').append(segs[i]);
            }
        }
        String result = remainder.length() == 0 ? "/" : remainder.toString();
        if (log.isDebugEnabled()) {
            log.debug("[frontend] lang/platform prefix stripped: '{}' -> '{}' (lang={}, platform={})",
                    servletPath, result, lang, platform);
        }
        return result;
    }

    /** A URL segment is a language iff it matches an ISO code of the site. */
    private boolean isKnownLang(HttpServletRequest request, String seg) {
        try {
            return contentGateway.isLanguage(siteResolver.context(request), seg);
        } catch (Exception e) {
            return false;
        }
    }

    /** A URL segment is a platform iff it matches a platform link-rewrite of the site. */
    private boolean isKnownPlatform(HttpServletRequest request, String seg) {
        try {
            return contentGateway.isPlatform(siteResolver.context(request), seg);
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Wraps a request to present the lang/platform-stripped path to Spring Security and MVC.
     * Overrides {@code getServletPath} (used by Security's path matchers) and
     * {@code getRequestURI}/{@code getRequestURL} (used by MVC path-pattern resolution);
     * the context path is unchanged.
     */
    private static final class StrippedPathRequest extends HttpServletRequestWrapper {
        private final String servletPath;
        private final String contextPath;

        StrippedPathRequest(HttpServletRequest request, String servletPath) {
            super(request);
            this.servletPath = servletPath;
            this.contextPath = request.getContextPath() == null ? "" : request.getContextPath();
        }

        @Override
        public String getServletPath() {
            return servletPath;
        }

        @Override
        public String getPathInfo() {
            return null;
        }

        @Override
        public String getRequestURI() {
            return contextPath + servletPath;
        }

        @Override
        public StringBuffer getRequestURL() {
            String scheme = getScheme();
            int port = getServerPort();
            StringBuffer url = new StringBuffer();
            url.append(scheme).append("://").append(getServerName());
            boolean defaultPort = ("http".equals(scheme) && port == 80) || ("https".equals(scheme) && port == 443);
            if (!defaultPort && port > 0) {
                url.append(':').append(port);
            }
            url.append(getRequestURI());
            return url;
        }
    }
}
