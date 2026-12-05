package org.hashtagcms.frontend.remote;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;

import java.time.Duration;
import java.util.function.LongSupplier;

/**
 * The frontend's own copy of the API's answers in {@code api} mode, so a page view does not cost two HTTP round
 * trips (PHP keeps the same copy, with {@code external_config_cache_ttl} and {@code external_data_cache_ttl}).
 *
 * <p>It uses the app's Spring cache, so Redis is used when Redis is configured and memory otherwise. Each entry is
 * the API's JSON with its expiry time in front, stored as one string: any cache backend can hold a string, and every
 * reader gets its own parsed copy. An expired entry counts as missing. Any cache failure counts as missing too, so a
 * Redis outage means fresh calls, not errors.</p>
 */
@Slf4j
public class FrontendCache {

    /** Site configs, by site, language and platform. */
    public static final String CONFIG = "HTCMS_FRONTEND_CONFIG";
    /** Page data, by site, language, platform, category and store. */
    public static final String DATA = "HTCMS_FRONTEND_DATA";

    private final ObjectProvider<CacheManager> cacheManager;
    private final boolean enabled;
    private final LongSupplier clock;

    public FrontendCache(ObjectProvider<CacheManager> cacheManager, boolean enabled) {
        this(cacheManager, enabled, System::currentTimeMillis);
    }

    FrontendCache(ObjectProvider<CacheManager> cacheManager, boolean enabled, LongSupplier clock) {
        this.cacheManager = cacheManager;
        this.enabled = enabled;
        this.clock = clock;
    }

    /** The cached JSON, or null when there is none, it has expired, or caching is off. */
    public String get(String cacheName, String key) {
        Cache cache = cache(cacheName);
        if (cache == null) return null;
        try {
            String stored = cache.get(key, String.class);
            if (stored == null) return null;
            int newline = stored.indexOf('\n');
            if (newline > 0 && Long.parseLong(stored.substring(0, newline)) > clock.getAsLong()) {
                return stored.substring(newline + 1);
            }
            cache.evict(key);
        } catch (RuntimeException e) {
            log.debug("[frontend] cache {} unavailable for read: {}", cacheName, e.getMessage());
        }
        return null;
    }

    /** Keeps {@code json} for {@code ttl}. A zero or negative lifetime keeps nothing. */
    public void put(String cacheName, String key, String json, Duration ttl) {
        Cache cache = cache(cacheName);
        if (cache == null || ttl == null || ttl.isZero() || ttl.isNegative() || json == null) return;
        try {
            cache.put(key, (clock.getAsLong() + ttl.toMillis()) + "\n" + json);
        } catch (RuntimeException e) {
            log.debug("[frontend] cache {} unavailable for write: {}", cacheName, e.getMessage());
        }
    }

    /** Forgets every copy of the config and of the page data. */
    public void clear() {
        for (String name : new String[]{CONFIG, DATA}) {
            Cache cache = cache(name);
            if (cache == null) continue;
            try {
                cache.clear();
            } catch (RuntimeException e) {
                log.warn("[frontend] cache {} could not be cleared: {}", name, e.getMessage());
            }
        }
    }

    public boolean isEnabled() {
        return enabled && cacheManager.getIfAvailable() != null;
    }

    private Cache cache(String name) {
        if (!enabled) return null;
        CacheManager manager = cacheManager.getIfAvailable();
        if (manager == null) return null;
        try {
            return manager.getCache(name);
        } catch (RuntimeException e) {
            log.debug("[frontend] cache {} unavailable: {}", name, e.getMessage());
            return null;
        }
    }
}
