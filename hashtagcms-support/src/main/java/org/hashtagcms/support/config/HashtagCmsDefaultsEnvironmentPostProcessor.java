package org.hashtagcms.support.config;

import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Adds low-precedence defaults that HashtagCMS relies on. Every value here can be overridden
 * by the host application's own configuration.
 * <ul>
 *   <li>{@code spring.jackson.use-jackson2-defaults=true}: Spring Boot 4 uses Jackson 3, whose
 *       defaults differ from Jackson 2 (for example, a {@code null} for a primitive field now
 *       fails, and properties are sorted). HashtagCMS JSON (API responses and native-query row
 *       mapping) is built for the Jackson 2 behaviour, as in the PHP edition.</li>
 *   <li>On PostgreSQL, {@code stringtype=unspecified} is added to the JDBC URL unless the URL
 *       sets {@code stringtype} itself. HashtagCMS binds some values (dates, numbers from
 *       forms) as strings, which MySQL converts on its own; with this setting PostgreSQL
 *       does the same instead of rejecting a varchar for a timestamp or bigint column.
 *       Turn it off with {@code htcms.db.postgres-untyped-strings=false}.</li>
 *   <li>Redis is optional and off by default. Unless {@code htcms.redis.enabled=true} (or the
 *       {@code REDIS_ENABLED=true} environment variable), the cache is the in-memory
 *       {@code simple} cache and Spring Boot's Redis auto-configuration is excluded, so the
 *       app starts and caches without a Redis server ({@code caffeine} when Caffeine is on the
 *       classpath, as it is with hashtagcms-core: a size limit and TTLs per cache). An explicit {@code spring.cache.type}
 *       still wins. With Redis on, connecting and each command time out after 2 seconds
 *       ({@code spring.data.redis.connect-timeout} / {@code spring.data.redis.timeout}), so a
 *       Redis outage cannot hold requests.</li>
 * </ul>
 */
public class HashtagCmsDefaultsEnvironmentPostProcessor implements EnvironmentPostProcessor {

    static final String SOURCE_NAME = "hashtagcmsDefaults";
    static final String REDIS_SOURCE_NAME = SOURCE_NAME + "NoRedis";

    /** Spring Boot's Redis auto-configurations, excluded while Redis is off. */
    static final List<String> REDIS_AUTO_CONFIGURATIONS = List.of(
            "org.springframework.boot.data.redis.autoconfigure.DataRedisAutoConfiguration",
            "org.springframework.boot.data.redis.autoconfigure.DataRedisReactiveAutoConfiguration",
            "org.springframework.boot.data.redis.autoconfigure.DataRedisRepositoriesAutoConfiguration",
            "org.springframework.boot.data.redis.autoconfigure.health.DataRedisHealthContributorAutoConfiguration",
            "org.springframework.boot.data.redis.autoconfigure.health.DataRedisReactiveHealthContributorAutoConfiguration",
            "org.springframework.boot.data.redis.autoconfigure.observation.LettuceObservationAutoConfiguration");

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        if (environment.getPropertySources().contains(SOURCE_NAME)) {
            return;
        }
        environment.getPropertySources().addLast(new MapPropertySource(SOURCE_NAME,
                Map.of("spring.jackson.use-jackson2-defaults", "true",
                        // Virtual threads for requests, @Async and the module executor (Java 21).
                        // Turn off with SPRING_THREADS_VIRTUAL_ENABLED=false.
                        "spring.threads.virtual.enabled", "true",
                        // A Redis that is down or unreachable must not hold a request for long
                        // (Lettuce waits 10 s to connect and 60 s per command by default).
                        "spring.data.redis.connect-timeout", "2s",
                        "spring.data.redis.timeout", "2s",
                        // HashtagCMS keeps no Spring Data repositories in Redis: skip the scan
                        // that logs one line per JPA repository.
                        "spring.data.redis.repositories.enabled", "false",
                        // Health checks: /actuator/health/liveness (the app is running) and
                        // /actuator/health/readiness (it can serve: started and, where there is one,
                        // the database answers). Only health is exposed, without details.
                        "management.endpoint.health.probes.enabled", "true",
                        "management.endpoint.health.group.readiness.include", "readinessState,db",
                        // A website in api mode has no database: no "db" to check there.
                        "management.endpoint.health.validate-group-membership", "false",
                        // Mail falls back to sendmail, so an SMTP server that is down is not "unhealthy".
                        "management.health.mail.enabled", "false")));

        if (!redisEnabled(environment)) {
            Map<String, Object> noRedis = new LinkedHashMap<>();
            if (environment.getProperty("spring.cache.type") == null) {
                // Caffeine (size limit + TTLs, see core CacheLimitsConfig) when it is on the classpath.
                noRedis.put("spring.cache.type", org.springframework.util.ClassUtils.isPresent(
                        "com.github.benmanes.caffeine.cache.Caffeine", HashtagCmsDefaultsEnvironmentPostProcessor.class.getClassLoader())
                        ? "caffeine" : "simple");
            }
            String exclude = environment.getProperty("spring.autoconfigure.exclude", "");
            noRedis.put("spring.autoconfigure.exclude", (exclude.isBlank() ? "" : exclude + ",")
                    + String.join(",", REDIS_AUTO_CONFIGURATIONS));
            environment.getPropertySources().addFirst(new MapPropertySource(REDIS_SOURCE_NAME, noRedis));
        }

        String url = environment.getProperty("spring.datasource.url");
        String tuned = withUntypedStrings(url);
        if (!tuned.equals(url == null ? "" : url)
                && environment.getProperty("htcms.db.postgres-untyped-strings", Boolean.class, true)) {
            environment.getPropertySources().addFirst(new MapPropertySource(SOURCE_NAME + "Datasource",
                    Map.of("spring.datasource.url", tuned)));
        }
    }

    /** True when Redis is switched on: {@code htcms.redis.enabled}, else {@code REDIS_ENABLED}. */
    static boolean redisEnabled(ConfigurableEnvironment environment) {
        String v = environment.getProperty("htcms.redis.enabled");
        if (v == null || v.isBlank()) {
            v = environment.getProperty("REDIS_ENABLED", "false");
        }
        return Boolean.parseBoolean(v.trim());
    }

    /** Adds {@code stringtype=unspecified} to a PostgreSQL JDBC URL that does not set it. */
    static String withUntypedStrings(String url) {
        if (url == null) {
            return "";
        }
        if (!url.startsWith("jdbc:postgresql:") || url.contains("stringtype=")) {
            return url;
        }
        return url + (url.contains("?") ? "&" : "?") + "stringtype=unspecified";
    }
}
