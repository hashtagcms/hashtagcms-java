package org.hashtagcms.api.keygenerators.strategies;

import java.lang.reflect.Method;

/**
 * Strategy interface for generating cache keys for loaded module.
 *
 * @see org.hashtagcms.api.keygenerators.ModuleCacheKeyGenerator
 *
 */
public interface ModuleCacheKeyStrategy {
    /**
     * Generates cache key for loaded module.
     *
     * @param env The current environment (e.g., "dev", "prod")
     * @param target The target object that the method was invoked on
     * @param method The method that was invoked
     * @param params The parameters passed to the method
     * @return A string representing the generated cache key
     */
    String generateKey(String env, Object target, Method method, Object... params);
}
