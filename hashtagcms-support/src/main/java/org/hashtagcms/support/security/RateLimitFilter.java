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
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Fixed-window rate limiter for the endpoints most worth protecting from brute-force/
 * abuse (nothing else here gates repeated attempts): credential guessing on
 * {@code /login}, mass account creation on {@code /register}, password-reset email
 * flooding, contact/newsletter-form spam, KPI/analytics ingestion flooding, and
 * repeated cache-management reads on {@code /cache/**}.
 *
 * <p>Covers both the frontend module's fixed routes and the API module's equivalents
 * (e.g. {@code ApiCommonController}'s {@code /common/contact}, {@code /kpi/publish})
 * — matched by path <b>suffix</b> rather than exact equality, since the API module's
 * base path is configurable ({@code htcms.api.route-prefix}, e.g.
 * {@code /api/hashtagcms/public/user/v1/login} ends in {@code /login}).</p>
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

    private record Rule(String method, String pathSuffix, String limitKey) {
    }

    private static final List<Rule> RULES = List.of(
            new Rule("POST", "/login", "login"),
            new Rule("POST", "/register", "register"),
            new Rule("POST", "/password/email", "passwordReset"),
            new Rule("POST", "/password/reset", "passwordReset"),
            new Rule("POST", "/password/forgot", "passwordReset"),
            new Rule("POST", "/comment", "comment"),
            new Rule("POST", "/contact", "contact"),
            new Rule("POST", "/newsletter", "newsletter"),
            new Rule("POST", "/subscribe", "newsletter"),
            new Rule("POST", "/configure", "newsletter"),
            new Rule("POST", "/update-profile", "profile"),
            new Rule("POST", "/profile", "profile"),
            new Rule("POST", "/publish", "kpi")
    );

    /** Cache-management actions: limited on GET and POST, with or without a {@code /v1} segment. */
    private static final java.util.Set<String> CACHE_ACTIONS = java.util.Set.of(
            "keys", "clear-all", "clear-key", "clear-site-config", "clear-load-data");
    private static final Rule CACHE_RULE = new Rule("*", "/cache/*", "cache");

    private final RateLimitProperties properties;
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    /** The API's internal key; a request that sends it may name the visitor's IP in {@code X-Forwarded-For}. */
    @org.springframework.beans.factory.annotation.Value("${htcms.api.internal-key:${HTCMS_API_INTERNAL_KEY:}}")
    private String internalKey = "";

    void setInternalKey(String internalKey) {
        this.internalKey = internalKey;
    }

    public RateLimitFilter(RateLimitProperties properties) {
        this.properties = properties;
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
                    rule.method(), request.getServletPath(), clientIp, limit.maxRequests(), limit.windowSeconds());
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
        if (isCacheAction(path) && ("GET".equalsIgnoreCase(method) || "POST".equalsIgnoreCase(method))) {
            return CACHE_RULE;
        }
        for (Rule rule : RULES) {
            if (rule.method().equalsIgnoreCase(method) && path.endsWith(rule.pathSuffix())) {
                return rule;
            }
        }
        return null;
    }

    /** {@code .../cache/<action>} or {@code .../cache/v1/<action>}. */
    static boolean isCacheAction(String path) {
        if (path == null) {
            return false;
        }
        int slash = path.lastIndexOf('/');
        if (slash < 0 || !CACHE_ACTIONS.contains(path.substring(slash + 1))) {
            return false;
        }
        String parent = path.substring(0, slash);
        if (parent.endsWith("/v1")) {
            parent = parent.substring(0, parent.length() - 3);
        }
        return parent.endsWith("/cache");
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
