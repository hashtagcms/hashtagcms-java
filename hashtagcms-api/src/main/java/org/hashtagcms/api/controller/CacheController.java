package org.hashtagcms.api.controller;

import org.hashtagcms.support.CacheConstant;
import org.hashtagcms.core.config.UserType;
import org.hashtagcms.core.security.CustomUserDetails;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.hashtagcms.api.security.ApiBearerAuthentication;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Cache-management API — Java counterpart of the PHP {@code Api/CacheController}.
 * Exposes listing and clearing of the CMS cache. The Java cache abstraction is
 * backed by Redis (see {@code spring.data.redis.*}); listing and pattern-clearing use
 * the Redis keyspace when available, while clearing falls back to the portable Spring
 * {@link CacheManager} so it still works under any cache provider.
 *
 * <p>PHP guards these behind {@code auth:sanctum} and {@code EnsureAdminApiAccess} on the {@code /private}
 * group. The Java security chain only protects {@code /admin/**}, so these endpoints self-guard: an API bearer
 * token of an admin, or of a Staff user whose role has the {@code clear-cache} permission, is required
 * ({@code 401} without a token, a session cookie included; {@code 403} for anyone else). PHP:
 * {@code EnsureAdminApiAccess::class.':clear-cache'}.</p>
 *
 * <p>As in PHP, {@code keys} is GET and the clear actions are POST only.</p>
 *
 * <p>Mounted at {@code <route-prefix>/private/cache/v1} (default {@code /api/hashtagcms/private/cache/v1}).</p>
 */
@RestController
@org.hashtagcms.api.config.ConditionalOnApiRoutes
@RequestMapping("/private/cache/v1")
public class CacheController {

    private final CacheManager cacheManager;
    private final ObjectProvider<RedisConnectionFactory> redisConnectionFactory;

    public CacheController(CacheManager cacheManager,
                          ObjectProvider<RedisConnectionFactory> redisConnectionFactory) {
        this.cacheManager = cacheManager;
        this.redisConnectionFactory = redisConnectionFactory;
    }

    /** PHP: {@code CacheController::index} — list cache keys matching a glob pattern. */
    @GetMapping("/keys")
    public ResponseEntity<?> index(@RequestParam(value = "pattern", defaultValue = "*") String pattern) {
        ResponseEntity<?> denied = requireAuth();
        if (denied != null) return denied;

        List<String> keys = scanKeys(pattern);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", true);
        body.put("count", keys.size());
        body.put("data", keys);
        return ResponseEntity.ok(body);
    }

    /** PHP: {@code CacheController::clearAll} — flush every cache. */
    @PostMapping("/clear-all")
    public ResponseEntity<?> clearAll() {
        ResponseEntity<?> denied = requireAuth();
        if (denied != null) return denied;
        try {
            for (String name : cacheManager.getCacheNames()) {
                Cache cache = cacheManager.getCache(name);
                if (cache != null) cache.clear();
            }
            return ResponseEntity.ok(Map.of("message", "Cache cleared successfully", "status", 200));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("message", e.getMessage(), "status", 500));
        }
    }

    /**
     * PHP: {@code CacheController::clearKey} — evict a single entry. Pass {@code key},
     * and optionally {@code cache} (the cache name); without {@code cache} the raw Redis
     * key is deleted directly.
     */
    @PostMapping("/clear-key")
    public ResponseEntity<?> clearKey(@RequestParam(value = "key", required = false) String key,
                                      @RequestParam(value = "cache", required = false) String cacheName) {
        ResponseEntity<?> denied = requireAuth();
        if (denied != null) return denied;
        if (key == null || key.isBlank()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("message", "Key is required", "status", 400));
        }
        try {
            if (cacheName != null && !cacheName.isBlank()) {
                Cache cache = cacheManager.getCache(cacheName);
                if (cache != null) cache.evict(key);
            } else {
                deleteRedisKeys(List.of(key));
            }
            return ResponseEntity.ok(Map.of("message", "Cache key '" + key + "' cleared successfully", "status", 200));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("message", e.getMessage(), "status", 500));
        }
    }

    /** PHP: {@code CacheController::clearSiteConfig} — clear the site-config cache. */
    @PostMapping("/clear-site-config")
    public ResponseEntity<?> clearSiteConfig(@RequestParam(value = "site", required = false) String site,
                                             @RequestHeader(value = "x-site", required = false) String siteHeader) {
        ResponseEntity<?> denied = requireAuth();
        if (denied != null) return denied;
        String context = siteContext(site, siteHeader);
        if (context == null) return siteRequired();
        return clearNamedCaches("site config", context, CacheConstant.SITE_CONFIG_CACHE);
    }

    /** PHP: {@code CacheController::clearLoadData} — clear the load-data caches. */
    @PostMapping("/clear-load-data")
    public ResponseEntity<?> clearLoadData(@RequestParam(value = "site", required = false) String site,
                                           @RequestHeader(value = "x-site", required = false) String siteHeader) {
        ResponseEntity<?> denied = requireAuth();
        if (denied != null) return denied;
        String context = siteContext(site, siteHeader);
        if (context == null) return siteRequired();
        return clearNamedCaches("load data", context, CacheConstant.LOAD_DATA_CACHE, CacheConstant.LOAD_DATA_MODULE_CACHE);
    }

    // ── helpers ─────────────────────────────────────────────────────────────────

    /** A site context may only hold these characters, so it can never widen a Redis key pattern (PHP: same check). */
    static final java.util.regex.Pattern SITE_CONTEXT = java.util.regex.Pattern.compile("^[a-zA-Z0-9._-]+$");

    /**
     * The site to clear, from {@code ?site=} or the {@code x-site} header; null when neither is given or the value
     * holds anything but letters, digits, {@code .}, {@code _} and {@code -} (a {@code *} would match every site).
     */
    static String siteContext(String site, String siteHeader) {
        String value = null;
        if (site != null && !site.isBlank()) value = site.trim();
        else if (siteHeader != null && !siteHeader.isBlank()) value = siteHeader.trim();
        return value != null && SITE_CONTEXT.matcher(value).matches() ? value : null;
    }

    /** PHP: a site-scoped clear without a site is refused (400), never widened to every site. */
    private static ResponseEntity<?> siteRequired() {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(Map.of("message", "Valid site context is required", "status", 400));
    }

    /**
     * Clears the given named caches. When Redis is the backend and a {@code context} is
     * given, only that site's keys are removed by matching the exact site prefix
     * ({@code <cacheName>::site=<context>|*}); site-scoped keys carry this prefix via
     * {@link CacheConstant#sitePrefix}. Without a context (or Redis), the whole named
     * cache is cleared.
     *
     * <p>Note: {@code SITE_CONFIG} and {@code LOAD_DATA} are keyed by the site
     * <b>context</b> string, while {@code LOAD_DATA_MODULE_CACHE} is keyed by the numeric
     * site <b>id</b>. Pass the context to prune the former precisely; pass the numeric id
     * to also prune the module cache.</p>
     */
    private ResponseEntity<?> clearNamedCaches(String label, String context, String... cacheNames) {
        try {
            long cleared = 0;
            RedisConnectionFactory factory = redisConnectionFactory.getIfAvailable();
            if (factory != null && context != null && !context.isBlank()) {
                for (String name : cacheNames) {
                    // Leading '*' tolerates any configured global Redis key prefix.
                    cleared += clearRedisByPattern("*" + name + "::" + CacheConstant.sitePrefix(context) + "*");
                }
            } else {
                for (String name : cacheNames) {
                    Cache cache = cacheManager.getCache(name);
                    if (cache == null) continue;
                    if (context != null && !context.isBlank() && cache.getNativeCache() instanceof Map<?, ?> store) {
                        // In-memory: remove only this site's entries, keyed "site=<context>|…".
                        String prefix = CacheConstant.sitePrefix(context);
                        int before = store.size();
                        store.keySet().removeIf(k -> String.valueOf(k).contains(prefix));
                        cleared += before - store.size();
                    } else {
                        cache.clear();
                        cleared++;
                    }
                }
            }
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("success", true);
            body.put("message", "Cleared " + label + " cache" + (context != null ? " for site '" + context + "'" : ""));
            body.put("keys_cleared", cleared);
            return ResponseEntity.ok(body);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("message", e.getMessage(), "status", 500));
        }
    }

    private List<String> scanKeys(String pattern) {
        List<String> keys = new ArrayList<>();
        RedisConnectionFactory factory = redisConnectionFactory.getIfAvailable();
        if (factory == null) {
            // No Redis keyspace to scan — report the configured cache names instead.
            keys.addAll(cacheManager.getCacheNames());
            return keys;
        }
        try (RedisConnection conn = factory.getConnection();
             Cursor<byte[]> cursor = conn.keyCommands().scan(
                     ScanOptions.scanOptions().match(pattern == null || pattern.isBlank() ? "*" : pattern).count(1000).build())) {
            while (cursor.hasNext()) {
                keys.add(new String(cursor.next(), StandardCharsets.UTF_8));
            }
        }
        return keys;
    }

    private long clearRedisByPattern(String pattern) {
        RedisConnectionFactory factory = redisConnectionFactory.getIfAvailable();
        if (factory == null) return 0;
        List<byte[]> toDelete = new ArrayList<>();
        try (RedisConnection conn = factory.getConnection();
             Cursor<byte[]> cursor = conn.keyCommands().scan(
                     ScanOptions.scanOptions().match(pattern).count(1000).build())) {
            while (cursor.hasNext()) {
                toDelete.add(cursor.next());
            }
            if (!toDelete.isEmpty()) {
                Long n = conn.keyCommands().del(toDelete.toArray(new byte[0][]));
                return n != null ? n : 0;
            }
        }
        return 0;
    }

    private void deleteRedisKeys(List<String> keys) {
        RedisConnectionFactory factory = redisConnectionFactory.getIfAvailable();
        if (factory == null || keys.isEmpty()) return;
        try (RedisConnection conn = factory.getConnection()) {
            byte[][] raw = keys.stream().map(k -> k.getBytes(StandardCharsets.UTF_8)).toArray(byte[][]::new);
            conn.keyCommands().del(raw);
        }
    }

    /**
     * PHP: {@code auth:sanctum} in the stateless {@code api} group plus {@code EnsureAdminApiAccess}. The caller must
     * send an API bearer token ({@link ApiBearerAuthentication}): a session cookie is not enough, since API requests
     * carry no CSRF token and a cookie rides along on a forged cross-site request. The token's user must be Staff
     * with the admin, super-admin or super-duper-admin role. 401 without a token, 403 for anyone else.
     */
    private ResponseEntity<?> requireAuth() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (!(auth instanceof ApiBearerAuthentication) || !auth.isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("message", "Unauthenticated.", "status", 401));
        }
        if (!(auth.getPrincipal() instanceof CustomUserDetails cud) || !mayUseCacheApi(cud.getUser())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("message", "Forbidden. Admin access required.", "status", 403));
        }
        return null;
    }

    /** The permission that opens this API to Staff who are not admins. */
    static final String CLEAR_CACHE_PERMISSION = "clear-cache";

    /** An admin, or Staff with {@code clear-cache} on one of their roles. */
    static boolean mayUseCacheApi(org.hashtagcms.core.model.User user) {
        return isAdmin(user) || hasPermission(user, CLEAR_CACHE_PERMISSION);
    }

    /** True for Staff when one of their roles has {@code permission} (PHP {@code RoleManager::rights()}). */
    static boolean hasPermission(org.hashtagcms.core.model.User user, String permission) {
        if (user == null || user.getUserType() != UserType.Staff || user.getRoles() == null) {
            return false;
        }
        return user.getRoles().stream()
                .filter(r -> r != null && r.getPermissions() != null)
                .flatMap(r -> r.getPermissions().stream())
                .anyMatch(p -> p != null && permission.equals(p.getName()));
    }

    /** PHP {@code RoleManager::isAdmin()} for a non-Visitor: the admin, super-admin or super-duper-admin role. */
    static boolean isAdmin(org.hashtagcms.core.model.User user) {
        if (user == null || user.getUserType() != UserType.Staff || user.getRoles() == null) {
            return false;
        }
        return user.getRoles().stream().anyMatch(r -> r != null && r.getName() != null
                && java.util.Set.of("admin", "super-admin", "super-duper-admin").contains(r.getName().toLowerCase(java.util.Locale.ROOT)));
    }
}
