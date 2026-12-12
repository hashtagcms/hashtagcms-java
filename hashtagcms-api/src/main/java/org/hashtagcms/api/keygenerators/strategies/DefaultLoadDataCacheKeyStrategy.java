package org.hashtagcms.api.keygenerators.strategies;

import org.hashtagcms.api.dto.LoadDataRequest;
import org.hashtagcms.support.CacheConstant;
import org.apache.http.Header;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Default implementation of the LoadDataCacheKeyStrategy interface.
 */
public class DefaultLoadDataCacheKeyStrategy implements LoadDataCacheKeyStrategy {

    /** The request parameters that can change a page (UrlService data_key_map keys); null = all of them. */
    private final java.util.function.Supplier<Set<String>> pageParams;

    /** Every request parameter is part of the key. */
    public DefaultLoadDataCacheKeyStrategy() {
        this(() -> null);
    }

    /** Only the parameters {@code pageParams} names are part of the key (all of them when it gives null). */
    public DefaultLoadDataCacheKeyStrategy(java.util.function.Supplier<Set<String>> pageParams) {
        this.pageParams = pageParams == null ? () -> null : pageParams;
    }

    /**
     * Generates a cache key for load data response.
     * The key format is: "site=[site]|[env]_[category]_[platform]_[lang]_[header1]_[header2]_..."
     * The leading {@code site=<site>|} prefix lets the cache API evict one site's
     * load-data entries precisely (see {@link CacheConstant#sitePrefix}).
     *
     * @param env The current environment (e.g., "dev", "prod")
     * @param target The target object (not used in this implementation)
     * @param method The method being invoked (not used in this implementation)
     * @param params Expected parameters in order:
     *               - params[0]: LoadDataRequest containing request details
     *               - params[1]: List<Header> containing request headers
     * @return A string representing the cache key
     * @throws ClassCastException if the parameters are not of the expected types
     * @throws ArrayIndexOutOfBoundsException if required parameters are missing
     */
    @Override
    public String generateKey(String env, Object target, Method method, Object... params) {
        List<Header> headerList = (List<Header>) params[1];
        LoadDataRequest request = (LoadDataRequest) params[0];

        StringBuilder cacheKey = new StringBuilder();

        // Site is the key prefix (not just an inner segment) so it is unambiguously
        // matchable for per-site eviction.
        cacheKey.append(CacheConstant.sitePrefix(request.getSite()))
                .append(env).append("_")
                .append(request.getCategory()).append("_")
                .append(request.getPlatform()).append("_")
                .append(request.getLang()).append("_");

        headerList.forEach(header -> cacheKey.append(header.getValue()).append("_"));

        // The visitor's parameters a UrlService module reads (?limit=10) change the page, so they are part of the
        // key, as in PHP's load-data cache (md5 of the sorted query). Others (?utm=..., junk) are left out, so they
        // share the page's entry. No such parameters: key unchanged.
        if (params.length > 2 && params[2] instanceof Map<?, ?> query && !query.isEmpty()) {
            String hash = queryHash(query, pageParams.get());
            if (!hash.isEmpty()) {
                cacheKey.append("q").append(hash).append("_");
            }
        }

        return cacheKey.toString();
    }

    /** Parameters already in the key, or that only steer caching. */
    private static final Set<String> NOT_IN_HASH = Set.of("site", "lang", "platform", "category",
            "cacheDown", "clear_cache", "clearCache", "api_key");

    static String queryHash(Map<?, ?> query, Set<String> only) {
        TreeMap<String, String> sorted = new TreeMap<>();
        query.forEach((k, v) -> {
            String key = String.valueOf(k);
            if (!NOT_IN_HASH.contains(key) && v != null && (only == null || only.contains(key))) {
                sorted.put(key, String.valueOf(v));
            }
        });
        return sorted.isEmpty() ? ""
                : UUID.nameUUIDFromBytes(sorted.toString().getBytes(StandardCharsets.UTF_8)).toString().replace("-", "");
    }
}
