package org.hashtagcms.api.keygenerators;

import org.hashtagcms.api.keygenerators.strategies.HashCodeKeyStrategy;
import org.hashtagcms.api.keygenerators.strategies.LoadDataCacheKeyStrategy;
import org.hashtagcms.support.CacheConstant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.interceptor.KeyGenerator;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;

/**
 *
 * Cache key generator to generate hashed key constructed using request params.
 *
 * As of now being used to cache response of database queries e.g.
 * @see org.hashtagcms.core.repo.jparepos.LangRepository
 *
 */
@Component(value = CacheConstant.HASH_CODE_KEY_GENERATOR)
public class HashCodeKeyGenerator implements KeyGenerator {


    private final HashCodeKeyStrategy strategy;

    /**
     * Env on which service is running - local, dev, prod etc.
     */
    @Value("${htcms.cache.key-env:dev}")
    private String env;

    /**
     * Constructor
     *
     * @param strategy The strategy to use for generating cache keys
     */
    public HashCodeKeyGenerator(HashCodeKeyStrategy strategy) {
        this.strategy = strategy;
    }

    /**
     * Generates hashed key constructed using request params.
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
