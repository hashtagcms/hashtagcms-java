package org.hashtagcms.core.cache;

import lombok.extern.slf4j.Slf4j;
import org.hashtagcms.support.CacheConstant;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Java counterpart of PHP {@code Site::clearConfigCache($siteId)}: drops the cached site
 * config of one site after an admin change that alters it (sorting, settings, ...).
 *
 * <p>With Redis it deletes only that site's {@code SITE_CONFIG_CACHE::site=<context>|*}
 * keys. With any other cache provider (or when the site's context is unknown) it clears
 * the whole site-config cache. Failures are logged and swallowed: a cache that cannot be
 * cleared must never fail the admin write that triggered it.</p>
 */
@Slf4j
@Component
public class SiteConfigCacheEvictor {

    private final ObjectProvider<CacheManager> cacheManager;
    private final ObjectProvider<RedisConnectionFactory> redisConnectionFactory;
    private final ObjectProvider<JdbcTemplate> jdbcTemplate;

    public SiteConfigCacheEvictor(ObjectProvider<CacheManager> cacheManager,
                                  ObjectProvider<RedisConnectionFactory> redisConnectionFactory,
                                  ObjectProvider<JdbcTemplate> jdbcTemplate) {
        this.cacheManager = cacheManager;
        this.redisConnectionFactory = redisConnectionFactory;
        this.jdbcTemplate = jdbcTemplate;
    }

    /** Clears the site config cache of {@code siteId}; {@code null} clears every site's. */
    public void clearConfigCache(Long siteId) {
        try {
            String context = siteId != null ? contextOf(siteId) : null;
            RedisConnectionFactory factory = redisConnectionFactory.getIfAvailable();
            if (factory != null && context != null) {
                long n = deleteByPattern(factory, "*" + CacheConstant.SITE_CONFIG_CACHE + "::"
                        + CacheConstant.sitePrefix(context) + "*");
                log.info("Cleared site config cache for context: {} ({} keys)", context, n);
                return;
            }
            CacheManager cm = cacheManager.getIfAvailable();
            Cache cache = cm != null ? cm.getCache(CacheConstant.SITE_CONFIG_CACHE) : null;
            if (cache != null) cache.clear();
        } catch (Exception e) {
            log.warn("Could not clear site config cache for site {}: {}", siteId, e.getMessage());
        }
    }

    /**
     * After a site's own row changes (name, domain, maintenance flag, ...): clears its config
     * and also the cached site lookups and page data, so the frontend sees the change at once
     * (for example, maintenance mode switching on). Site saves are rare, so the shared lookup
     * and page caches are cleared whole.
     */
    public void clearSiteCaches(Long siteId) {
        clearConfigCache(siteId);
        CacheManager cm = cacheManager.getIfAvailable();
        if (cm == null) return;
        for (String name : new String[] {CacheConstant.JPA_REPOSITORY_CACHE, CacheConstant.LOAD_DATA_CACHE, CacheConstant.LOAD_DATA_MODULE_CACHE}) {
            try {
                Cache cache = cm.getCache(name);
                if (cache != null) cache.clear();
            } catch (Exception e) {
                log.warn("Could not clear cache {} after a site change: {}", name, e.getMessage());
            }
        }
    }

    private String contextOf(Long siteId) {
        JdbcTemplate jdbc = jdbcTemplate.getIfAvailable();
        if (jdbc == null) return null;
        List<String> rows = jdbc.queryForList("SELECT context FROM sites WHERE id = ? LIMIT 1", String.class, siteId);
        return rows.isEmpty() || rows.get(0) == null || rows.get(0).isBlank() ? null : rows.get(0);
    }

    private long deleteByPattern(RedisConnectionFactory factory, String pattern) {
        List<byte[]> keys = new ArrayList<>();
        try (RedisConnection conn = factory.getConnection();
             Cursor<byte[]> cursor = conn.keyCommands().scan(ScanOptions.scanOptions().match(pattern).count(1000).build())) {
            while (cursor.hasNext()) keys.add(cursor.next());
            if (keys.isEmpty()) return 0;
            Long n = conn.keyCommands().del(keys.toArray(new byte[0][]));
            return n != null ? n : 0;
        }
    }
}
