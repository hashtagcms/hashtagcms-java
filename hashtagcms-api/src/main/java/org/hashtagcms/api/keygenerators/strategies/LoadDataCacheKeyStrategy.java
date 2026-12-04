package org.hashtagcms.api.keygenerators.strategies;

import java.lang.reflect.Method;

/**
 * Strategy interface for generating cache keys for load data response.
 *
 * @see org.hashtagcms.api.keygenerators.LoadDataCacheKeyGenerator
 *
 */
public interface LoadDataCacheKeyStrategy {

    /**
     * Generates a cache key for load data response.
     *
     * @param env The current environment (e.g., "dev", "prod")
     * @param target The target object that the method was invoked on
     * @param method The method that was invoked
     * @param params The parameters passed to the method
     * @return A string representing the generated cache key
     */
    String generateKey(String env, Object target, Method method, Object... params);
}
