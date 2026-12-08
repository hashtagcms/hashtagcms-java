package org.hashtagcms.admin.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.hashtagcms.core.cache.SiteConfigCacheEvictor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Set;

/**
 * After every successful admin change (POST, PUT, PATCH or DELETE that answered below 400) the frontend caches of
 * the admin's current site are cleared: its site config, and the shared repository, load-data and module caches.
 * Without it a page, module, static module, property or language edit stayed invisible on the site until the
 * cache entries expired, since only a few admin actions cleared the site config cache themselves.
 * Signing in and out changes no content and is skipped.
 */
public class AdminCacheEvictionInterceptor implements HandlerInterceptor {

    private static final Set<String> WRITES = Set.of("POST", "PUT", "PATCH", "DELETE");

    private final ObjectProvider<SiteConfigCacheEvictor> evictor;

    public AdminCacheEvictionInterceptor(ObjectProvider<SiteConfigCacheEvictor> evictor) {
        this.evictor = evictor;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        if (ex != null || !(handler instanceof HandlerMethod) || !WRITES.contains(request.getMethod())
                || response.getStatus() >= 400 || isSignInOrOut(request.getRequestURI())) {
            return;
        }
        SiteConfigCacheEvictor e = evictor.getIfAvailable();
        if (e != null) {
            e.clearSiteCaches(org.hashtagcms.core.eloquent.scope.SiteScope.currentSiteId());
        }
    }

    static boolean isSignInOrOut(String uri) {
        return uri != null && (uri.endsWith("/login") || uri.endsWith("/logout"));
    }
}
