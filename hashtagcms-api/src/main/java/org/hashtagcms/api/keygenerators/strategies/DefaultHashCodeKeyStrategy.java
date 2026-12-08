package org.hashtagcms.api.keygenerators.strategies;

import java.lang.reflect.Method;
import java.util.Arrays;

/**
 * Default implementation of the HashCodeKeyStrategy interface.
 */
public class DefaultHashCodeKeyStrategy implements HashCodeKeyStrategy {

    /**
     * Generates a hashed cache key.
     *
     * <p>Key format: {@code <DeclaringClass>.<method>[_<len>:<param>|...]}. The declaring
     * class MUST be part of the key: many repositories share the same cached method name
     * and argument shape (e.g. {@code findAllBySiteIdCached(siteId)} on Zone, Platform,
     * Currency, Module, Hook, …). Keying on the method name alone made them collide in
     * the shared {@code JPA_REPOSITORY} cache, so one type's rows were served for another
     * (e.g. platforms returned where zones were expected). No-arg cached methods likewise
     * collided on the empty string; they are now disambiguated by class+method too.</p>
     *
     * @param env The current environment (not used in this implementation)
     * @param target The target object (not used in this implementation)
     * @param method The method being invoked
     * @param params The parameters passed to the method
     * @return A string representing the cache key
     */
    @Override
    public String generateKey(String env, Object target, Method method, Object... params) {
        String base = method.getDeclaringClass().getSimpleName() + "." + method.getName();
        if (params.length == 0) {
            return base;
        }
        // Each argument written out in full, length-prefixed so no two argument lists give the same key. A 32-bit
        // hash of the arguments could collide and serve one site's or one id's rows for another.
        StringBuilder key = new StringBuilder(base).append('_');
        for (Object param : params) {
            String text = param instanceof Object[] array ? Arrays.deepToString(array) : String.valueOf(param);
            key.append(text.length()).append(':').append(text).append('|');
        }
        return key.toString();
    }

}
