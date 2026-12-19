package org.hashtagcms.support.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Fixed-window rate limiter for the endpoints most worth protecting from brute-force/
 * abuse (nothing else here gates repeated attempts): credential guessing on
 * {@code /login}, mass account creation on {@code /register}, password-reset email
 * flooding, contact/newsletter-form spam, KPI/analytics ingestion flooding, and
 * repeated cache-management reads on {@code /cache/**}.
 *
 * <p>Only the library's own routes are limited, matched <b>exactly</b>: the frontend's fixed routes
 * ({@code POST /login}, {@code /register}, {@code /password/email}, ...), the admin panel's sign-in and password
 * routes under {@code htcms.admin.prefix}, and the API's under {@code htcms.api.route-prefix} (e.g.
 * {@code /api/hashtagcms/public/user/v1/login}). An application's own paths that merely end the same way, such as
 * {@code /my/login} or {@code /account/contact}, are never counted (before 1.0.1 a suffix match caught them). A
 * route group that is switched off ({@code htcms.api.routes.enabled=false},
 * {@code htcms.frontend.public-routes.enabled=false}) is not limited either: it does not answer.</p>
 *
 * <p>Runs via a plain {@link jakarta.servlet.Filter} (not a {@code @PostMapping}
 * interceptor) ordered <i>before</i> Spring Security's filter chain
 * ({@code SecurityProperties.DEFAULT_FILTER_ORDER} is {@code -100}), so a throttled
 * {@code /login} attempt never reaches the authentication manager at all.</p>
 *
 * <p>Limits are keyed by client IP (from {@code HttpServletRequest#getRemoteAddr()} —
 * behind a reverse proxy that strips/sets {@code X-Forwarded-For}, configure Spring's
 * {@code ForwardedHeaderFilter} ahead of this one so {@code getRemoteAddr()} reflects
 * the real client) + route, held in memory. A frontend in {@code api} mode that sends the
 * internal key ({@code htcms.api.internal-key}) passes the visitor's IP in
 * {@code X-Forwarded-For}, and that IP is used instead (see {@link InternalKey#clientIp}). That's sufficient for a single-instance
 * deployment; a multi-instance deployment sharing one rate-limit budget would need a
 * shared store (e.g. Redis) instead — out of scope here.</p>
 */
@Slf4j
@Component
@Order(-200)
public class RateLimitFilter extends OncePerRequestFilter {

    /** The limit a matched route counts against. */
    private record Rule(String limitKey) {
    }

    /** Cache-management actions: limited on GET and POST, at {@code <api>/private/cache/<action>}, with or without {@code /v1}. */
    private static final java.util.Set<String> CACHE_ACTIONS = java.util.Set.of(
            "keys", "clear-all", "clear-key", "clear-site-config", "clear-load-data");
    private static final Rule CACHE_RULE = new Rule("cache");

    /** The frontend's own form routes (POST), at the root. */
    private static final java.util.Map<String, String> FRONTEND_POSTS = java.util.Map.ofEntries(
            java.util.Map.entry("/login", "login"),
            java.util.Map.entry("/register", "register"),
            java.util.Map.entry("/password/email", "passwordReset"),
            java.util.Map.entry("/password/reset", "passwordReset"),
            java.util.Map.entry("/password/forgot", "passwordReset"),
            java.util.Map.entry("/profile", "profile"),
            java.util.Map.entry("/profile/store", "profile"),
            java.util.Map.entry("/update-profile", "profile"),
            java.util.Map.entry("/common/contact", "contact"),
            java.util.Map.entry("/common/newsletter", "newsletter"),
            java.util.Map.entry("/common/subscribe", "newsletter"),
            java.util.Map.entry("/common/configure", "newsletter"),
            java.util.Map.entry("/comment/saveComment", "comment"),
            java.util.Map.entry("/analytics/publish", "kpi"),
            java.util.Map.entry("/kpi/publish", "kpi"));

    /** The admin panel's sign-in and password routes (POST), under {@code htcms.admin.prefix}. */
    private static final java.util.Map<String, String> ADMIN_POSTS = java.util.Map.of(
            "/login", "login",
            "/password/email", "passwordReset",
            "/password/reset", "passwordReset");

    /** The API's routes (POST), under {@code htcms.api.route-prefix}. */
    private static final java.util.Map<String, String> API_POSTS = java.util.Map.ofEntries(
            java.util.Map.entry("/public/user/v1/login", "login"),
            java.util.Map.entry("/public/user/v1/register", "register"),
            java.util.Map.entry("/public/user/v1/password/forgot", "passwordReset"),
            java.util.Map.entry("/public/user/v1/password/reset", "passwordReset"),
            java.util.Map.entry("/user/v1/profile", "profile"),
            java.util.Map.entry("/public/common/v1/contact", "contact"),
            java.util.Map.entry("/public/common/v1/newsletter", "newsletter"),
            java.util.Map.entry("/public/common/v1/subscribe", "newsletter"),
            java.util.Map.entry("/public/common/v1/configure", "newsletter"),
            java.util.Map.entry("/public/common/v1/comment", "comment"),
            java.util.Map.entry("/public/kpi/v1/publish", "kpi"));

    private final java.util.Map<String, Rule> posts = new java.util.HashMap<>();
    /** {@code <api>/private/cache}, or null when the API's routes are off. */
    private final String cacheBase;

    private final RateLimitProperties properties;
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    /** The API's internal key; a request that sends it may name the visitor's IP in {@code X-Forwarded-For}. */
    @org.springframework.beans.factory.annotation.Value("${htcms.api.internal-key:${HTCMS_API_INTERNAL_KEY:}}")
    private String internalKey = "";

    void setInternalKey(String internalKey) {
        this.internalKey = internalKey;
    }

    /** With the default prefixes ({@code /api/hashtagcms}, {@code /admin}) and every route group on. */
    public RateLimitFilter(RateLimitProperties properties) {
        this(properties, null);
    }

    /** Reads {@code htcms.api.route-prefix}, {@code htcms.admin.prefix} and the two route switches. */
    @org.springframework.beans.factory.annotation.Autowired
    public RateLimitFilter(RateLimitProperties properties, org.springframework.core.env.Environment env) {
        this.properties = properties;
        String api = prefix(env, "htcms.api.route-prefix", "api/hashtagcms");
        String admin = prefix(env, "htcms.admin.prefix", "/admin");
        if (on(env, "htcms.frontend.public-routes.enabled")) {
            FRONTEND_POSTS.forEach((path, key) -> posts.put(path, new Rule(key)));
        } else {
            posts.put("/login", new Rule("login"));          // the form login stays, whatever the switch
        }
        ADMIN_POSTS.forEach((path, key) -> posts.put(admin + path, new Rule(key)));
        boolean apiOn = on(env, "htcms.api.routes.enabled");
        if (apiOn) {
            API_POSTS.forEach((path, key) -> posts.put(api + path, new Rule(key)));
        }
        this.cacheBase = apiOn ? api + "/private/cache" : null;
    }

    private static boolean on(org.springframework.core.env.Environment env, String property) {
        return env == null || !"false".equalsIgnoreCase(env.getProperty(property, "true").trim());
    }

    /** As the API and admin modules read their prefixes: a leading slash, no trailing one, blank is the root. */
    static String prefix(org.springframework.core.env.Environment env, String property, String fallback) {
        String value = env == null ? null : env.getProperty(property);
        String p = (value == null ? fallback : value).trim();
        if (p.isEmpty() || "/".equals(p)) {
            return "";
        }
        if (!p.startsWith("/")) {
            p = "/" + p;
        }
        while (p.length() > 1 && p.endsWith("/")) {
            p = p.substring(0, p.length() - 1);
        }
        return p;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!properties.isEnabled()) {
            chain.doFilter(request, response);
            return;
        }

        Rule rule = matchRule(request);
        if (rule == null) {
            chain.doFilter(request, response);
            return;
        }

        RateLimitProperties.Limit limit = properties.limitFor(rule.limitKey());
        String clientIp = InternalKey.clientIp(request, internalKey);
        String key = rule.limitKey() + ':' + clientIp;

        if (!tryConsume(key, limit)) {
            log.warn("[rate-limit] {} {} blocked for {} ({} req/{}s exceeded)",
                    request.getMethod(), request.getServletPath(), clientIp, limit.maxRequests(), limit.windowSeconds());
            response.setStatus(429);
            response.setHeader("Retry-After", String.valueOf(limit.windowSeconds()));
            response.setContentType("application/json");
            response.getWriter().write(
                    "{\"success\":false,\"message\":\"Too many requests. Please try again later.\"}");
            return;
        }

        chain.doFilter(request, response);
    }

    private Rule matchRule(HttpServletRequest request) {
        String path = request.getServletPath();
        String method = request.getMethod();
        if (path == null) {
            return null;
        }
        if (("GET".equalsIgnoreCase(method) || "POST".equalsIgnoreCase(method)) && isCacheAction(path)) {
            return CACHE_RULE;
        }
        return "POST".equalsIgnoreCase(method) ? posts.get(path) : null;
    }

    /** {@code <api>/private/cache/<action>} or {@code <api>/private/cache/v1/<action>}. */
    boolean isCacheAction(String path) {
        if (cacheBase == null || !path.startsWith(cacheBase + "/")) {
            return false;
        }
        String rest = path.substring(cacheBase.length() + 1);
        if (rest.startsWith("v1/")) {
            rest = rest.substring(3);
        }
        return CACHE_ACTIONS.contains(rest);
    }

    /** Above this many tracked clients, finished windows are dropped so the map cannot grow without bound. */
    static final int PURGE_ABOVE = 10_000;
    /** A window older than this is finished for every limit (no limit uses a longer window). */
    private static final long MAX_WINDOW_MILLIS = 24L * 60 * 60 * 1000;

    private boolean tryConsume(String key, RateLimitProperties.Limit limit) {
        long now = System.currentTimeMillis();
        if (windows.size() > PURGE_ABOVE) {
            purge(now, Math.max(limit.windowSeconds() * 1000L, 60_000L));
        }
        Window window = windows.computeIfAbsent(key, k -> new Window(now));
        synchronized (window) {
            if (now - window.startMillis >= limit.windowSeconds() * 1000L) {
                window.startMillis = now;
                window.count = 0;
            }
            window.count++;
            return window.count <= limit.maxRequests();
        }
    }

    /**
     * Drops windows that started more than {@code olderThanMillis} ago (they would be reset on next use anyway). If
     * that frees too little, also drops windows older than a minute; anything older than a day always goes.
     */
    void purge(long now, long olderThanMillis) {
        windows.entrySet().removeIf(e -> now - e.getValue().startMillis >= Math.min(olderThanMillis, MAX_WINDOW_MILLIS));
        if (windows.size() > PURGE_ABOVE) {
            windows.entrySet().removeIf(e -> now - e.getValue().startMillis >= 60_000L);
        }
    }

    int trackedClients() {
        return windows.size();
    }

    private static final class Window {
        long startMillis;
        int count;

        Window(long startMillis) {
            this.startMillis = startMillis;
        }
    }
}
