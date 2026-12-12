package org.hashtagcms.core.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.cache.autoconfigure.CacheManagerCustomizer;
import org.springframework.boot.cache.autoconfigure.RedisCacheManagerBuilderCustomizer;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.boot.convert.DurationStyle;

import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * How long each HashtagCMS cache keeps an entry, and (in memory) how many entries it may hold. PHP's caches expire
 * (cache_load_data_ttl, cache_load_config_ttl, ...); these are the same settings, applied to the in-memory Caffeine
 * cache (the default without Redis) and to Redis.
 *
 * <ul>
 *   <li>{@code LOAD_DATA}, {@code LOAD_DATA_MODULE_CACHE}: {@code htcms.api.cache.load-data-ttl} (seconds, 14400)</li>
 *   <li>{@code SITE_CONFIG_CACHE}: {@code htcms.api.cache.load-config-ttl} (seconds, 14400)</li>
 *   <li>{@code HTCMS_FRONTEND_CONFIG} / {@code HTCMS_FRONTEND_DATA} (api mode): {@code htcms.frontend.data.config-cache-ttl}
 *       (60m) / {@code data-cache-ttl} (30m)</li>
 *   <li>every other cache ({@code JPA_REPOSITORY}, an app's own): {@code htcms.cache.ttl} (4h)</li>
 * </ul>
 * A TTL of 0 keeps entries until an admin change or a cache clear removes them. In memory, each cache holds at most
 * {@code htcms.cache.max-entries} (10000) entries; the least used go first.
 */
@Configuration(proxyBeanMethods = false)
public class CacheLimitsConfig {

    static final String LOAD_DATA = "LOAD_DATA";
    static final String LOAD_DATA_MODULE = "LOAD_DATA_MODULE_CACHE";
    static final String SITE_CONFIG = "SITE_CONFIG_CACHE";
    static final String FRONTEND_CONFIG = "HTCMS_FRONTEND_CONFIG";
    static final String FRONTEND_DATA = "HTCMS_FRONTEND_DATA";
    static final List<String> NAMED = List.of(LOAD_DATA, LOAD_DATA_MODULE, SITE_CONFIG, FRONTEND_CONFIG, FRONTEND_DATA);

    /** The time-to-live for a cache; {@link Duration#ZERO} means no expiry. */
    public static Duration ttl(Environment env, String cacheName) {
        return switch (cacheName == null ? "" : cacheName) {
            case LOAD_DATA, LOAD_DATA_MODULE -> seconds(env, "htcms.api.cache.load-data-ttl", 14400);
            case SITE_CONFIG -> seconds(env, "htcms.api.cache.load-config-ttl", 14400);
            case FRONTEND_CONFIG -> duration(env, "htcms.frontend.data.config-cache-ttl", "60m");
            case FRONTEND_DATA -> duration(env, "htcms.frontend.data.data-cache-ttl", "30m");
            default -> duration(env, "htcms.cache.ttl", "4h");
        };
    }

    public static long maxEntries(Environment env) {
        return Math.max(1, env.getProperty("htcms.cache.max-entries", Long.class, 10000L));
    }

    private static Duration seconds(Environment env, String key, long fallback) {
        long value = env.getProperty(key, Long.class, fallback);
        return value <= 0 ? Duration.ZERO : Duration.ofSeconds(value);
    }

    private static Duration duration(Environment env, String key, String fallback) {
        String raw = env.getProperty(key, fallback).trim();
        Duration d = raw.isEmpty() ? Duration.ZERO : DurationStyle.detectAndParse(raw, ChronoUnit.SECONDS);
        return d.isNegative() ? Duration.ZERO : d;
    }

    static Caffeine<Object, Object> caffeine(Environment env, String cacheName) {
        Caffeine<Object, Object> builder = Caffeine.newBuilder().maximumSize(maxEntries(env));
        Duration ttl = ttl(env, cacheName);
        return ttl.isZero() ? builder : builder.expireAfterWrite(ttl);
    }

    /** In memory (spring.cache.type=caffeine, the default without Redis): a size limit and a TTL per cache. */
    @Bean
    @ConditionalOnClass(name = "com.github.benmanes.caffeine.cache.Caffeine")
    CacheManagerCustomizer<CaffeineCacheManager> hashtagCmsCaffeineLimits(Environment env) {
        return manager -> {
            manager.setCaffeine(caffeine(env, null));
            for (String name : NAMED) {
                manager.registerCustomCache(name, caffeine(env, name).build());
            }
        };
    }

    /** Redis: the same TTL per cache, on top of HashtagCMS's Redis cache configuration. */
    @Bean
    @ConditionalOnClass(name = "org.springframework.data.redis.cache.RedisCacheConfiguration")
    RedisCacheManagerBuilderCustomizer hashtagCmsRedisTtls(Environment env,
            org.springframework.beans.factory.ObjectProvider<RedisCacheConfiguration> base) {
        return builder -> {
            RedisCacheConfiguration config = base.getIfAvailable(RedisCacheConfiguration::defaultCacheConfig);
            builder.cacheDefaults(withTtl(config, ttl(env, null)));
            for (String name : NAMED) {
                builder.withCacheConfiguration(name, withTtl(config, ttl(env, name)));
            }
        };
    }

    private static RedisCacheConfiguration withTtl(RedisCacheConfiguration config, Duration ttl) {
        return ttl.isZero() ? config : config.entryTtl(ttl);
    }
}
