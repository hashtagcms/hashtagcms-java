package org.hashtagcms.api.config;

import org.hashtagcms.common.web.HashtagApiController;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.env.Environment;
import org.springframework.web.servlet.config.annotation.PathMatchConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Applies the API URL prefix ({@code cms.api.prefix} or {@code cms.api.route-prefix},
 * default {@code /api}) to API controllers. A controller qualifies if it lives in the shipped
 * {@code org.hashtagcms.api.controller} package <em>or</em> is annotated with
 * {@link HashtagApiController} — so a consumer's override controller in their own
 * package still maps under the configured API prefix.
 */
@Slf4j
@Configuration
public class ApiWebConfig implements WebMvcConfigurer {

    private final String apiPrefix;

    public ApiWebConfig() {
        this("/api");
    }

    public ApiWebConfig(String apiPrefix) {
        this.apiPrefix = normalize(apiPrefix);
    }

    @Autowired
    public ApiWebConfig(Environment env, @Autowired(required = false) ApiProperties properties) {
        this.apiPrefix = resolvePrefix(env, properties);
    }

    /**
     * Resolves the effective API prefix across supported configuration properties:
     * <ol>
     *   <li>{@code cms.api.prefix} (Spring MVC path prefix for API controllers)</li>
     *   <li>{@code cms.api.route-prefix} / {@code cms.api.routePrefix} (from {@code hashtagcmsapi.properties})</li>
     *   <li>{@code hashtagcmsapi.route_prefix} / {@code hashtagcmsapi.route-prefix} (PHP parity configuration)</li>
     *   <li>{@code HASHTAGCMS_API_PREFIX} (PHP parity environment variable)</li>
     *   <li>{@link ApiProperties} bean values if present</li>
     *   <li>Default: {@code /api}</li>
     * </ol>
     */
    public static String resolvePrefix(Environment env, ApiProperties properties) {
        String p = env != null ? env.getProperty("cms.api.prefix") : null;
        String rp = env != null ? env.getProperty("cms.api.route-prefix") : null;
        if (rp == null && env != null) rp = env.getProperty("cms.api.routePrefix");

        String php = env != null ? env.getProperty("hashtagcmsapi.route_prefix") : null;
        if (php == null && env != null) php = env.getProperty("hashtagcmsapi.route-prefix");
        if (php == null && env != null) php = env.getProperty("HASHTAGCMS_API_PREFIX");

        // 1. If cms.api.prefix is explicitly set and NOT the default "/api", prefer it
        if (p != null && !p.isBlank() && !"/api".equals(p.trim())) {
            return normalize(p);
        }

        // 2. If route-prefix or PHP route_prefix is provided and not default
        if (rp != null && !rp.isBlank() && !"api/hashtagcms".equals(rp.trim())) {
            return normalize(rp);
        }
        if (php != null && !php.isBlank() && !"api/hashtagcms".equals(php.trim())) {
            return normalize(php);
        }

        // 3. If cms.api.prefix was explicitly set (e.g. "/api"), use it
        if (p != null && !p.isBlank()) {
            return normalize(p);
        }

        // 4. Any specified route-prefix (even if "api/hashtagcms")
        if (rp != null && !rp.isBlank()) {
            return normalize(rp);
        }
        if (php != null && !php.isBlank()) {
            return normalize(php);
        }

        // 5. ApiProperties bean
        if (properties != null) {
            if (properties.getPrefix() != null && !properties.getPrefix().isBlank() && !"/api".equals(properties.getPrefix().trim())) {
                return normalize(properties.getPrefix());
            }
            if (properties.getRoutePrefix() != null && !properties.getRoutePrefix().isBlank() && !"api/hashtagcms".equals(properties.getRoutePrefix().trim())) {
                return normalize(properties.getRoutePrefix());
            }
            if (properties.getPrefix() != null && !properties.getPrefix().isBlank()) {
                return normalize(properties.getPrefix());
            }
        }
        return "/api";
    }

    /**
     * Normalizes a path prefix:
     * - Trims whitespace
     * - Prepends leading slash if missing (e.g. {@code "api/hashtagcms"} -> {@code "/api/hashtagcms"})
     * - Removes trailing slashes (e.g. {@code "/api/"} -> {@code "/api"})
     * - Blank or {@code "/"} returns {@code ""}
     */
    public static String normalize(String prefix) {
        if (prefix == null) return "/api";
        String trimmed = prefix.trim();
        if (trimmed.isEmpty() || "/".equals(trimmed)) {
            return "";
        }
        if (!trimmed.startsWith("/")) {
            trimmed = "/" + trimmed;
        }
        while (trimmed.endsWith("/") && trimmed.length() > 1) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }

    public String getApiPrefix() {
        return apiPrefix;
    }

    @Override
    public void configurePathMatch(PathMatchConfigurer configurer) {
        if (apiPrefix != null && !apiPrefix.isBlank()) {
            log.info("[api] applying URL prefix '{}'", apiPrefix);
            configurer.addPathPrefix(apiPrefix, c ->
                    c.getPackageName().startsWith("org.hashtagcms.api.controller")
                            || AnnotatedElementUtils.hasAnnotation(c, HashtagApiController.class));
        } else {
            log.info("[api] no URL prefix configured (mounted at root)");
        }
    }
}
