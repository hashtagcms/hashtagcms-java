package org.hashtagcms.api.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.NestedConfigurationProperty;

/**
 * Typed API configuration — the Java counterpart of the PHP
 * {@code config/hashtagcmsapi.php}. Bound from {@code htcms.api.*} (see
 * {@code config/hashtagcmsapi.properties}).
 *
 * <p>{@code route-prefix} is the one setting for the API's base path, as in PHP: every
 * endpoint is served under it ({@code /api/hashtagcms/public/...}, {@code .../private/...},
 * {@code .../user/...}).
 */
@Data
@ConfigurationProperties(prefix = "htcms.api")
public class ApiProperties {

    /**
     * Base path of every HashtagCMS API route (PHP: {@code route_prefix}, env
     * {@code HTCMS_API_PREFIX}), e.g. {@code api/hashtagcms}. Blank mounts the API at the root.
     */
    private String routePrefix = ApiWebConfig.DEFAULT_PREFIX;

    /** Returns the effective normalized API prefix, e.g. {@code /api/hashtagcms}. */
    public String getEffectivePrefix() {
        return routePrefix == null ? ApiWebConfig.normalize(ApiWebConfig.DEFAULT_PREFIX) : ApiWebConfig.normalize(routePrefix);
    }

    /** Login session lifetime (PHP: login_session), e.g. {@code + 1 year}. */
    private String loginSession = "+ 1 year";

    /** Login session expiry timestamp format (PHP: login_session_expiry_format). */
    private String loginSessionExpiryFormat = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'";

    /** API response caching (PHP: api_cache_enabled + cache_*_ttl). */
    @NestedConfigurationProperty
    private Cache cache = new Cache();

    /** ETag on API answers (PHP: Etag middleware). See {@link ApiEtagFilter}. */
    @NestedConfigurationProperty
    private Etag etag = new Etag();

    @Data
    public static class Etag {
        /** GET/HEAD answers get an ETag and a matching If-None-Match gets 304 (env HTCMS_API_ETAG). */
        private boolean enabled = true;
    }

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

}
