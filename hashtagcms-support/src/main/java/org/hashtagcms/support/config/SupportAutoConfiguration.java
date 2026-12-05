package org.hashtagcms.support.config;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;

/**
 * Auto-configuration for {@code hashtagcms-support}: web security and rate limits, the HTTP client, resilience,
 * password-reset mail and the URL helpers. None of it needs a database, so a frontend in {@code api} mode runs on
 * this alone; {@code hashtagcms-core} adds the entities, repositories and the database login on top.
 */
@AutoConfiguration
@ComponentScan(
        basePackages = "org.hashtagcms.support",
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE,
                classes = SupportAutoConfiguration.class))
@EnableCaching
public class SupportAutoConfiguration {
}
