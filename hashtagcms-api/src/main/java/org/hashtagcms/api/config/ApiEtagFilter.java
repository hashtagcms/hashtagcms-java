package org.hashtagcms.api.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.ShallowEtagHeaderFilter;

import java.io.InputStream;

/**
 * ETag for API responses, like PHP's {@code Etag} middleware: every successful {@code GET} or
 * {@code HEAD} answer under the API prefix gets an {@code ETag} made from its body, and a request
 * whose {@code If-None-Match} matches gets {@code 304 Not Modified} with no body. A client that
 * keeps the last answer (the frontend in api mode, a mobile app, a CDN) then downloads a
 * load-data result only when it changed.
 *
 * <p>Spring's {@link ShallowEtagHeaderFilter} skips any response with {@code Cache-Control: no-store}.
 * Spring Security puts that header on every response, so the stock filter would never tag an API
 * answer. This one tags every 2xx {@code GET}/{@code HEAD} answer, as PHP does. The 304 still
 * carries the CORS and security headers, so it also works across origins.</p>
 *
 * <p>Switch: {@code htcms.api.etag.enabled} (env {@code HTCMS_API_ETAG}, default {@code true}).</p>
 */
public class ApiEtagFilter extends ShallowEtagHeaderFilter {

    @Override
    protected boolean isEligibleForEtag(HttpServletRequest request, HttpServletResponse response,
                                        int responseStatusCode, InputStream inputStream) {
        String method = request.getMethod();
        return responseStatusCode >= 200 && responseStatusCode < 300
                && ("GET".equals(method) || "HEAD".equals(method))
                && response.getHeader("ETag") == null;
    }
}
