package org.hashtagcms.api.keygenerators;

import org.hashtagcms.api.keygenerators.strategies.LoadDataCacheKeyStrategy;
import org.hashtagcms.support.CacheConstant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.interceptor.KeyGenerator;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;

/**
 * Cache key generator to generate cache key for load data response.
 * @see org.hashtagcms.api.service.LoadDataService
 */
@Component(value = CacheConstant.LOAD_DATA_CACHE_KEY_GENERATOR)
public class LoadDataCacheKeyGenerator implements KeyGenerator {

    private final LoadDataCacheKeyStrategy strategy;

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
    public LoadDataCacheKeyGenerator(LoadDataCacheKeyStrategy strategy) {
        this.strategy = strategy;
    }

    /**
     * Generates cache key for load data response.
     *
     * @param target The target instance that was invoked
     * @param method The method that was invoked on the target
     * @param params The parameters used to invoke the method
     * @return A cache key as an Object, typically a String
     */
    @Override
    public Object generate(Object target, Method method, Object... params) {
        return strategy.generateKey(env, target, method, params);
    }

}
