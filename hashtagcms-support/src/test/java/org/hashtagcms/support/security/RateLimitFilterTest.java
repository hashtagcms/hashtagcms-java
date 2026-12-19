package org.hashtagcms.support.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.io.PrintWriter;
import java.io.StringWriter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/** RateLimitFilter: exact matching of the library's own routes (frontend, admin, API under its prefix) and the fixed-window limit itself. */
class RateLimitFilterTest {

    private static HttpServletRequest request(String method, String servletPath, String remoteAddr) {
        HttpServletRequest req = mock(HttpServletRequest.class);
        when(req.getMethod()).thenReturn(method);
        when(req.getServletPath()).thenReturn(servletPath);
        when(req.getRemoteAddr()).thenReturn(remoteAddr);
        return req;
    }

    @Test
    void theFrontendAndTheApiLoginShareOneBudget() throws Exception {
        RateLimitProperties props = new RateLimitProperties();
        props.setLogin("1,1");
        RateLimitFilter filter = new RateLimitFilter(props);
        FilterChain chain = mock(FilterChain.class);

        // First hit on the frontend's own /login consumes the one allowed request...
        HttpServletResponse res1 = responseWithWriter();
        filter.doFilterInternal(request("POST", "/login", "1.2.3.4"), res1, chain);
        verify(chain, times(1)).doFilter(any(), any());

        // ...so the API's own login route from the same IP is blocked too: both count against "login".
        HttpServletResponse res2 = responseWithWriter();
        filter.doFilterInternal(request("POST", "/api/hashtagcms/public/user/v1/login", "1.2.3.4"), res2, chain);
        verify(chain, times(1)).doFilter(any(), any()); // still 1 — not called again
        verify(res2).setStatus(429);
    }

    @Test
    void finishedWindowsAreDroppedSoTheMapStaysBounded() throws Exception {
        RateLimitProperties props = new RateLimitProperties();
        props.setLogin("5,1");
        RateLimitFilter filter = new RateLimitFilter(props);
        FilterChain chain = mock(FilterChain.class);
        for (int i = 0; i < 20; i++) {
            filter.doFilterInternal(request("POST", "/login", "10.0." + (i / 250) + "." + (i % 250)), responseWithWriter(), chain);
        }
        assertThat(filter.trackedClients()).isEqualTo(20);
        // A minute later every one-minute window is finished and can go.
        filter.purge(System.currentTimeMillis() + 61_000, 60_000);
        assertThat(filter.trackedClients()).isZero();
    }

    @Test
    void cacheActionsAreLimitedOnGetAndPostWithOrWithoutV1() throws Exception {
        RateLimitProperties props = new RateLimitProperties();
        props.setCache("2,1");
        RateLimitFilter filter = new RateLimitFilter(props);
        FilterChain chain = mock(FilterChain.class);

        filter.doFilterInternal(request("GET", "/api/hashtagcms/private/cache/v1/keys", "5.5.5.5"), responseWithWriter(), chain);
        filter.doFilterInternal(request("POST", "/api/hashtagcms/private/cache/v1/clear-all", "5.5.5.5"), responseWithWriter(), chain);
        HttpServletResponse third = responseWithWriter();
        filter.doFilterInternal(request("POST", "/api/hashtagcms/private/cache/v1/clear-key", "5.5.5.5"), third, chain);

        verify(chain, times(2)).doFilter(any(), any());
        verify(third).setStatus(429);
        assertThat(filter.isCacheAction("/admin/cache/settings")).isFalse();
        assertThat(filter.isCacheAction("/api/hashtagcms/private/cache/clear-load-data")).isTrue();
        assertThat(filter.isCacheAction("/cache/v1/clear-load-data")).as("only under the API prefix").isFalse();
    }

    @Test
    void profileAndSubscribeAliasesAreLimited() throws Exception {
        RateLimitProperties props = new RateLimitProperties();
        props.setProfile("1,1");
        props.setNewsletter("1,1");
        RateLimitFilter filter = new RateLimitFilter(props);
        FilterChain chain = mock(FilterChain.class);

        filter.doFilterInternal(request("POST", "/api/hashtagcms/user/v1/profile", "6.6.6.6"), responseWithWriter(), chain);
        HttpServletResponse profile2 = responseWithWriter();
        filter.doFilterInternal(request("POST", "/api/hashtagcms/user/v1/profile", "6.6.6.6"), profile2, chain);
        filter.doFilterInternal(request("POST", "/api/hashtagcms/public/common/v1/subscribe", "6.6.6.6"), responseWithWriter(), chain);
        HttpServletResponse configure = responseWithWriter();
        filter.doFilterInternal(request("POST", "/api/hashtagcms/public/common/v1/configure", "6.6.6.6"), configure, chain);

        verify(chain, times(2)).doFilter(any(), any());
        verify(profile2).setStatus(429);
        verify(configure).setStatus(429);
    }

    @Test
    void differentClientsHaveIndependentBudgets() throws Exception {
        RateLimitProperties props = new RateLimitProperties();
        props.setLogin("1,1");
        RateLimitFilter filter = new RateLimitFilter(props);
        FilterChain chain = mock(FilterChain.class);

        filter.doFilterInternal(request("POST", "/login", "1.1.1.1"), responseWithWriter(), chain);
        filter.doFilterInternal(request("POST", "/login", "2.2.2.2"), responseWithWriter(), chain);

        verify(chain, times(2)).doFilter(any(), any());
    }

    @Test
    void unrelatedRoutesAreNeverThrottled() throws Exception {
        RateLimitProperties props = new RateLimitProperties();
        props.setLogin("1,1");
        RateLimitFilter filter = new RateLimitFilter(props);
        FilterChain chain = mock(FilterChain.class);

        for (int i = 0; i < 5; i++) {
            filter.doFilterInternal(request("GET", "/some/other/page", "9.9.9.9"), responseWithWriter(), chain);
        }

        verify(chain, times(5)).doFilter(any(), any());
    }

    @Test
    void disabledSkipsEnforcementEntirely() throws Exception {
        RateLimitProperties props = new RateLimitProperties();
        props.setEnabled(false);
        props.setLogin("1,1");
        RateLimitFilter filter = new RateLimitFilter(props);
        FilterChain chain = mock(FilterChain.class);

        filter.doFilterInternal(request("POST", "/login", "3.3.3.3"), responseWithWriter(), chain);
        filter.doFilterInternal(request("POST", "/login", "3.3.3.3"), responseWithWriter(), chain);

        verify(chain, times(2)).doFilter(any(), any());
    }

    @Test
    void anAppsOwnPathsThatEndLikeALibraryRouteAreNotLimited() throws Exception {
        RateLimitProperties props = new RateLimitProperties();
        props.setLogin("1,1");
        props.setContact("1,1");
        props.setProfile("1,1");
        props.setKpi("1,1");
        RateLimitFilter filter = new RateLimitFilter(props);
        FilterChain chain = mock(FilterChain.class);

        String[] appPaths = {"/my/login", "/my/contact", "/account/profile", "/events/kpi/publish", "/host/register",
                "/support/password/reset", "/api/ve1/login"};
        for (String path : appPaths) {
            for (int i = 0; i < 3; i++) {
                HttpServletResponse res = responseWithWriter();
                filter.doFilterInternal(request("POST", path, "8.8.8.8"), res, chain);
                verify(res, never()).setStatus(429);
            }
        }
        verify(chain, times(appPaths.length * 3)).doFilter(any(), any());
    }

    @Test
    void theConfiguredApiAndAdminPrefixesAreTheOnesLimited() throws Exception {
        RateLimitProperties props = new RateLimitProperties();
        props.setLogin("1,1");
        MockEnvironment env = new MockEnvironment()
                .withProperty("htcms.api.route-prefix", "headless/")
                .withProperty("htcms.admin.prefix", "cms-admin");
        RateLimitFilter filter = new RateLimitFilter(props, env);
        FilterChain chain = mock(FilterChain.class);

        HttpServletResponse oldPrefix = responseWithWriter();
        filter.doFilterInternal(request("POST", "/api/hashtagcms/public/user/v1/login", "4.4.4.4"), oldPrefix, chain);
        filter.doFilterInternal(request("POST", "/api/hashtagcms/public/user/v1/login", "4.4.4.4"), oldPrefix, chain);
        verify(oldPrefix, never()).setStatus(429);

        filter.doFilterInternal(request("POST", "/headless/public/user/v1/login", "4.4.4.5"), responseWithWriter(), chain);
        HttpServletResponse api = responseWithWriter();
        filter.doFilterInternal(request("POST", "/headless/public/user/v1/login", "4.4.4.5"), api, chain);
        verify(api).setStatus(429);

        filter.doFilterInternal(request("POST", "/cms-admin/login", "4.4.4.6"), responseWithWriter(), chain);
        HttpServletResponse admin = responseWithWriter();
        filter.doFilterInternal(request("POST", "/cms-admin/login", "4.4.4.6"), admin, chain);
        verify(admin).setStatus(429);
    }

    @Test
    void routeGroupsThatAreSwitchedOffAreNotLimitedButTheFormLoginStays() throws Exception {
        RateLimitProperties props = new RateLimitProperties();
        props.setLogin("1,1");
        props.setRegister("1,1");
        props.setCache("1,1");
        MockEnvironment env = new MockEnvironment()
                .withProperty("htcms.api.routes.enabled", "false")
                .withProperty("htcms.frontend.public-routes.enabled", "false");
        RateLimitFilter filter = new RateLimitFilter(props, env);
        FilterChain chain = mock(FilterChain.class);

        for (String path : new String[]{"/api/hashtagcms/public/user/v1/login", "/register", "/api/hashtagcms/private/cache/v1/keys"}) {
            HttpServletResponse second = responseWithWriter();
            filter.doFilterInternal(request("POST", path, "5.4.3.2"), responseWithWriter(), chain);
            filter.doFilterInternal(request("POST", path, "5.4.3.2"), second, chain);
            verify(second, never()).setStatus(429);
        }
        filter.doFilterInternal(request("POST", "/login", "5.4.3.3"), responseWithWriter(), chain);
        HttpServletResponse login = responseWithWriter();
        filter.doFilterInternal(request("POST", "/login", "5.4.3.3"), login, chain);
        verify(login).setStatus(429);
    }

    private static HttpServletResponse responseWithWriter() throws Exception {
        HttpServletResponse res = mock(HttpServletResponse.class);
        when(res.getWriter()).thenReturn(new PrintWriter(new StringWriter()));
        return res;
    }

    @Test
    void aFrontendWithTheInternalKeyIsCountedPerVisitor() throws Exception {
        RateLimitProperties props = new RateLimitProperties();
        props.setComment("1,1");
        RateLimitFilter filter = new RateLimitFilter(props);
        filter.setInternalKey("secret");
        FilterChain chain = mock(FilterChain.class);

        // Two visitors behind one frontend server: each has its own budget.
        filter.doFilterInternal(fromFrontend("/api/hashtagcms/public/common/v1/comment", "secret", "203.0.113.1"), responseWithWriter(), chain);
        filter.doFilterInternal(fromFrontend("/api/hashtagcms/public/common/v1/comment", "secret", "203.0.113.2"), responseWithWriter(), chain);
        verify(chain, times(2)).doFilter(any(), any());

        // Without the key, X-Forwarded-For is ignored and the server's address is counted.
        HttpServletResponse spoofed = responseWithWriter();
        filter.doFilterInternal(fromFrontend("/api/hashtagcms/public/common/v1/comment", "wrong", "203.0.113.3"), responseWithWriter(), chain);
        filter.doFilterInternal(fromFrontend("/api/hashtagcms/public/common/v1/comment", "wrong", "203.0.113.4"), spoofed, chain);
        verify(spoofed).setStatus(429);
    }

    @Test
    void passwordForgotIsLimitedAsPasswordReset() throws Exception {
        RateLimitProperties props = new RateLimitProperties();
        props.setPasswordReset("1,1");
        RateLimitFilter filter = new RateLimitFilter(props);
        FilterChain chain = mock(FilterChain.class);
        filter.doFilterInternal(request("POST", "/api/hashtagcms/public/user/v1/password/forgot", "7.7.7.7"), responseWithWriter(), chain);
        HttpServletResponse second = responseWithWriter();
        filter.doFilterInternal(request("POST", "/api/hashtagcms/public/user/v1/password/reset", "7.7.7.7"), second, chain);
        verify(second).setStatus(429);
    }

    private static HttpServletRequest fromFrontend(String path, String key, String visitorIp) {
        HttpServletRequest req = request("POST", path, "10.0.0.9");
        when(req.getHeader(InternalKey.HEADER)).thenReturn(key);
        when(req.getHeader(InternalKey.FORWARDED_FOR)).thenReturn(visitorIp);
        return req;
    }
}
