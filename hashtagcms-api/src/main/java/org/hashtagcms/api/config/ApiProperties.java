package org.hashtagcms.api.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.NestedConfigurationProperty;

/**
 * Typed API configuration — the Java counterpart of the PHP
 * {@code config/hashtagcmsapi.php}. Bound from {@code cms.api.*} (see
 * {@code config/hashtagcmsapi.properties}).
 *
 * <p>The existing {@code @Value("${cms.api.prefix}")} lookups keep working; this
 * class gives the same key a typed home and surfaces the rest of the PHP API
 * config (route prefix, login-session lifetime, cache TTLs, throttles) as
 * editable properties.
 */
@Data
@ConfigurationProperties(prefix = "cms.api")
public class ApiProperties {

    /** Spring MVC path prefix applied to API controllers (Java-specific), e.g. {@code /api}. */
    private String prefix = "/api";

    /** Base prefix for all HashtagCms API routes (PHP: route_prefix), e.g. {@code api/hashtagcms}. */
    private String routePrefix = "api/hashtagcms";

    /** Returns the effective normalized API prefix. */
    public String getEffectivePrefix() {
        if (prefix != null && !prefix.isBlank() && !"/api".equals(prefix)) {
            return ApiWebConfig.normalize(prefix);
        }
        if (routePrefix != null && !routePrefix.isBlank() && !"api/hashtagcms".equals(routePrefix)) {
            return ApiWebConfig.normalize(routePrefix);
        }
        return prefix != null ? ApiWebConfig.normalize(prefix) : "/api";
    }

    /** Login session lifetime (PHP: login_session), e.g. {@code + 1 year}. */
    private String loginSession = "+ 1 year";

    /** Login session expiry timestamp format (PHP: login_session_expiry_format). */
    private String loginSessionExpiryFormat = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'";

    /** API response caching (PHP: api_cache_enabled + cache_*_ttl). */
    @NestedConfigurationProperty
    private Cache cache = new Cache();

    /** Per-endpoint rate limits (PHP: throttle_*), expressed as {@code requests,minutes}. */
    @NestedConfigurationProperty
    private Throttle throttle = new Throttle();

    @Data
    public static class Cache {
        /** Master switch (PHP: api_cache_enabled). */
        private boolean enabled = true;
        /** load-data cache TTL, seconds (PHP: cache_load_data_ttl). */
        private long loadDataTtl = 14400;
        /** load-data (mobile) cache TTL, seconds (PHP: cache_load_data_mobile_ttl). */
        private long loadDataMobileTtl = 14400;
        /** load-config cache TTL, seconds (PHP: cache_load_config_ttl). */
        private long loadConfigTtl = 14400;
    }

    @Data
    public static class Throttle {
        /** PHP: throttle_contact. */
        private String contact = "2,1";
        /** PHP: throttle_subscribe. */
        private String subscribe = "2,1";
        /** PHP: throttle_analytics. */
        private String analytics = "100,1";
        /** PHP: throttle_admin. */
        private String admin = "60,1";
        /** PHP: throttle_profile. */
        private String profile = "5,1";
    }
}
