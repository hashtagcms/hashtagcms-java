package org.hashtagcms.api.keygenerators;

import org.hashtagcms.api.keygenerators.strategies.ModuleCacheKeyStrategy;
import org.hashtagcms.support.CacheConstant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.interceptor.KeyGenerator;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;

/**
 * Cache key generator to generate cache key for loaded module.
 * @see org.hashtagcms.api.moduleloaders.ModuleLoaderService
 */
@Component(value = CacheConstant.MODULE_CACHE_KEY_GENERATOR)
public class ModuleCacheKeyGenerator implements KeyGenerator {

    private final ModuleCacheKeyStrategy strategy;

    /**
     * Env on which service is running - local, dev, prod etc.
     */
    @Value("${htcms.cache.key-env:dev}")
    private String env;

    /**
     * Constructor
     *
     * @param strategy The strategy implementation to use for generating cache keys
     */
    public ModuleCacheKeyGenerator(ModuleCacheKeyStrategy strategy) {
        this.strategy = strategy;
    }

    /**
     * Generates cache key for loaded module.
     *
     * @param target The target instance that was invoked
     * @param method The method that was invoked on the target
     * @param params The parameters used to invoke the method
     * @return Cache Key
     */
    @Override
    public Object generate(Object target, Method method, Object... params) {
        return strategy.generateKey(env, target, method, params);
    }

}
