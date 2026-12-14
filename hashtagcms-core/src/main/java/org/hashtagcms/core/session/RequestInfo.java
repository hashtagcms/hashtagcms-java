package org.hashtagcms.core.session;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * The visitor's address and browser for the {@code sessions} row ({@code ip_address}, {@code user_agent}), as PHP
 * fills them. The session is saved after the rest of the request has finished, when Spring's request holder is
 * already cleared, so {@link Filter} keeps them for the length of the request.
 */
record RequestInfo(String ipAddress, String userAgent) {

    private static final RequestInfo NONE = new RequestInfo(null, null);
    private static final ThreadLocal<RequestInfo> CURRENT = new ThreadLocal<>();

    /** {@code ip_address} is varchar(45) in the table. */
    private static final int MAX_IP = 45;
    /** {@code user_agent} is text; a very long header is cut, as nothing reads past this. */
    private static final int MAX_USER_AGENT = 1000;

    static RequestInfo current() {
        RequestInfo info = CURRENT.get();
        return info != null ? info : NONE;
    }

    static RequestInfo of(HttpServletRequest request) {
        return new RequestInfo(cut(request.getRemoteAddr(), MAX_IP), cut(request.getHeader("User-Agent"), MAX_USER_AGENT));
    }

    private static String cut(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }

    /** Runs just outside the session filter, so the info is there when the session is saved. */
    static final class Filter extends OncePerRequestFilter {
        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            RequestInfo previous = CURRENT.get();
            CURRENT.set(of(request));
            try {
                chain.doFilter(request, response);
            } finally {
                if (previous == null) {
                    CURRENT.remove();
                } else {
                    CURRENT.set(previous);
                }
            }
        }

        @Override
        protected boolean shouldNotFilterAsyncDispatch() {
            return false;
        }

        @Override
        protected boolean shouldNotFilterErrorDispatch() {
            return false;
        }
    }
}
