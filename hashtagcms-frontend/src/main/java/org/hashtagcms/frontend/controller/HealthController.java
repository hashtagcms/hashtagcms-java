package org.hashtagcms.frontend.controller;

import org.hashtagcms.frontend.config.ConditionalOnFrontendPublicRoutes;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** {@code GET /health}: a plain answer for an uptime check (PHP's {@code /health}). Off with {@code htcms.frontend.public-routes.enabled=false}. */
@RestController
@ConditionalOnFrontendPublicRoutes
public class HealthController {

    @GetMapping("/health")
    public String health() {
        return "Health check OK";
    }
}
