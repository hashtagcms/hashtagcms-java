package org.hashtagcms.api.controller;

import org.hashtagcms.api.dto.ConfigData;
import org.hashtagcms.api.dto.LoadDataRequest;
import org.hashtagcms.api.service.SiteConfigService;
import io.lettuce.core.RedisException;
import org.hibernate.QueryTimeoutException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.RedisSystemException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@org.hashtagcms.api.config.ConditionalOnApiRoutes
@RequestMapping("/public/configs/v1")
public class ConfigController {

    /**
     * Service for retrieving site configuration data.
     */
    @Autowired
    private SiteConfigService siteConfigService;


    @Value("${htcms.cache.enabled:true}")
    private boolean cacheEnabled;

    /**
     * Retrieves the configuration for a specific site containing
     * languages, platforms, categories, countries, zones, currencies,
     * default data (fallback) and site properties.
     *
     * @param request The load data request containing site identification
     * @param clientType Optional client type header for client-specific configurations
     * @return ResponseEntity containing the site configuration data
     * @throws RuntimeException if there's an error retrieving the configuration
     * 
     * @apiNote The endpoint is idempotent and safe for frequent polling.
     *          It includes built-in caching and fallback mechanisms.
     */
    @GetMapping("/site-configs")
    public ResponseEntity<?> getSiteConfig(
            final LoadDataRequest request,
            @RequestHeader(value = "client_type", required = false) final String clientType,
            @RequestHeader(value = "x-site", required = false) final String siteHeader
    ) {
        if ((request.getSite() == null || request.getSite().isBlank()) && siteHeader != null && !siteHeader.isBlank()) {
            request.setSite(siteHeader.trim());
        }
        if (request.getSite() == null || request.getSite().isBlank()) {
            // PHP ServiceController::siteConfigs: no site context is a 400, an unknown one a 404.
            return ResponseEntity.badRequest().body(java.util.Map.of("message", "Site context is missing.", "status", 400));
        }
        ConfigData data;
        try {
            data = cacheEnabled
                    ? siteConfigService.getSiteConfigCached(request, false)
                    : siteConfigService.getSiteConfig(request, true);
        } catch (RedisSystemException | RedisException | QueryTimeoutException | RedisConnectionFailureException ex) {
            data = siteConfigService.getSiteConfig(request, true);
        }
        return ResponseEntity.ok(data);
    }

}
