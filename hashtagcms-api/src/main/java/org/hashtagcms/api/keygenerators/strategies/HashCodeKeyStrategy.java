package org.hashtagcms.api.keygenerators.strategies;

import java.lang.reflect.Method;

/**
 *
 * Strategy interface for generating hashed key constructed using request params.
 *
 */
public interface HashCodeKeyStrategy {
    /**
     * Generates a hashed cache key based on the provided parameters.
     *
     * @param env The current environment (e.g., "dev", "prod")
     * @param target The target object that the method was invoked on
     * @param method The method that was invoked
     * @param params The parameters passed to the method
     * @return A string representing the generated cache key
     */
    String generateKey(String env, Object target, Method method, Object... params);
}
