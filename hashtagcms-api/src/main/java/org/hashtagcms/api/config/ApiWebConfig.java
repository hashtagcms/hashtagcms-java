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
 * Applies the API URL prefix ({@code htcms.api.route-prefix}, PHP {@code route_prefix},
 * default {@code api/hashtagcms}) to API controllers. A controller qualifies if it lives in the shipped
 * {@code org.hashtagcms.api.controller} package <em>or</em> is annotated with
 * {@link HashtagApiController} — so a consumer's override controller in their own
 * package still maps under the configured API prefix.
 */
@Slf4j
@Configuration
public class ApiWebConfig implements WebMvcConfigurer {

    /** The property that sets the API's base path (PHP {@code hashtagcmsapi.route_prefix}). */
    public static final String PROPERTY = "htcms.api.route-prefix";

    /** PHP's default {@code route_prefix}. */
    public static final String DEFAULT_PREFIX = "api/hashtagcms";

    private final String apiPrefix;

    public ApiWebConfig() {
        this(DEFAULT_PREFIX);
    }

    public ApiWebConfig(String apiPrefix) {
        this.apiPrefix = normalize(apiPrefix);
    }

    @Autowired
    public ApiWebConfig(Environment env, @Autowired(required = false) ApiProperties properties) {
        this.apiPrefix = resolvePrefix(env, properties);
    }

    /**
     * Resolves the API prefix: {@code htcms.api.route-prefix} when set (blank means the root),
     * else the {@link ApiProperties} bean, else {@code /api/hashtagcms}.
     */
    public static String resolvePrefix(Environment env, ApiProperties properties) {
        String rp = env != null ? env.getProperty(PROPERTY) : null;
        if (rp != null) {
            return normalize(rp);
        }
        if (properties != null && properties.getRoutePrefix() != null) {
            return normalize(properties.getRoutePrefix());
        }
        return normalize(DEFAULT_PREFIX);
    }

    /**
     * Normalizes a path prefix:
     * - Trims whitespace
     * - Prepends leading slash if missing (e.g. {@code "api/hashtagcms"} -> {@code "/api/hashtagcms"})
     * - Removes trailing slashes (e.g. {@code "/api/"} -> {@code "/api"})
     * - Blank or {@code "/"} returns {@code ""}
     */
    public static String normalize(String prefix) {
        if (prefix == null) return normalize(DEFAULT_PREFIX);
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
