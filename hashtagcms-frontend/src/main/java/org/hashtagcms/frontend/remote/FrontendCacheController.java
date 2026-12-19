package org.hashtagcms.frontend.remote;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseBody;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;

/**
 * {@code POST /cms/cache/clear}: forgets the frontend's copies of the site configs and page data, so the next visit
 * fetches fresh data from the API. Meant for the admin or a deploy script after an edit, since a frontend in
 * {@code api} mode otherwise only sees an edit when its copy expires.
 *
 * <p>The caller must send the internal key ({@code htcms.api.internal-key}) as {@value ApiClient#INTERNAL_KEY_HEADER};
 * without a configured key the endpoint answers 404, so it is never open. Registered in {@code api} mode only.</p>
 */
@Slf4j
@org.springframework.stereotype.Controller
@org.hashtagcms.frontend.config.ConditionalOnFrontendPublicRoutes
@org.springframework.context.annotation.Conditional(org.hashtagcms.api.spi.FrontendDataMode.Api.class)
@ResponseBody
@RequestMapping("/cms/cache")
public class FrontendCacheController {

    private final FrontendCache cache;
    private final String internalKey;

    public FrontendCacheController(FrontendCache cache,
                                   @org.springframework.beans.factory.annotation.Value("${htcms.api.internal-key:${HTCMS_API_INTERNAL_KEY:}}") String internalKey) {
        this.cache = cache;
        this.internalKey = internalKey == null ? "" : internalKey.trim();
    }

    @PostMapping("/clear")
    public ResponseEntity<?> clear(HttpServletRequest request) {
        if (internalKey.isEmpty()) {
            return ResponseEntity.status(404).body(Map.of("success", false, "message", "Not found"));
        }
        String sent = request.getHeader(ApiClient.INTERNAL_KEY_HEADER);
        if (sent == null || !MessageDigest.isEqual(sent.getBytes(StandardCharsets.UTF_8),
                internalKey.getBytes(StandardCharsets.UTF_8))) {
            return ResponseEntity.status(403).body(Map.of("success", false, "message", "Forbidden"));
        }
        cache.clear();
        log.info("[frontend] cache cleared by {}", request.getRemoteAddr());
        return ResponseEntity.ok(Map.of("success", true, "message", "Frontend cache cleared."));
    }
}
