package org.hashtagcms.core.security;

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
        filter.doFilterInternal(request("POST", "/api/auth/login", "1.2.3.4"), res2, chain);
        verify(chain, times(1)).doFilter(any(), any()); // still 1 — not called again
        verify(res2).setStatus(429);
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
}
