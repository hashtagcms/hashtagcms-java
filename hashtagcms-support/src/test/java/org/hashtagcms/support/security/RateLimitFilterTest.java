package org.hashtagcms.support.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;

import java.io.PrintWriter;
import java.io.StringWriter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/** RateLimitFilter: path-suffix matching (frontend + API aliases) and the fixed-window limit itself. */
class RateLimitFilterTest {

    private static HttpServletRequest request(String method, String servletPath, String remoteAddr) {
        HttpServletRequest req = mock(HttpServletRequest.class);
        when(req.getMethod()).thenReturn(method);
        when(req.getServletPath()).thenReturn(servletPath);
        when(req.getRemoteAddr()).thenReturn(remoteAddr);
        return req;
    }

    @Test
    void matchesApiAliasesByPathSuffixNotOnlyTheFrontendExactPath() throws Exception {
        RateLimitProperties props = new RateLimitProperties();
        props.setLogin("1,1");
        RateLimitFilter filter = new RateLimitFilter(props);
        FilterChain chain = mock(FilterChain.class);

        // First hit on the frontend's own /login consumes the one allowed request...
        HttpServletResponse res1 = responseWithWriter();
        filter.doFilterInternal(request("POST", "/login", "1.2.3.4"), res1, chain);
        verify(chain, times(1)).doFilter(any(), any());

        // ...so a DIFFERENT alias ending in the same suffix (API's /auth/login) from the
        // same IP is blocked too: suffix matching, not per-controller exact-path matching.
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
        assertThat(RateLimitFilter.isCacheAction("/admin/cache/settings")).isFalse();
        assertThat(RateLimitFilter.isCacheAction("/cache/v1/clear-load-data")).isTrue();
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
