package org.hashtagcms.api.keygenerators.strategies;

import org.hashtagcms.api.dto.LoadDataRequest;
import org.hashtagcms.support.CacheConstant;
import org.apache.http.Header;

import java.lang.reflect.Method;
import java.util.List;

/**
 * Default implementation of the LoadDataCacheKeyStrategy interface.
 */
public class DefaultLoadDataCacheKeyStrategy implements LoadDataCacheKeyStrategy {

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

        return cacheKey.toString();
    }
}
