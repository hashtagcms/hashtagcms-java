package org.hashtagcms.api.keygenerators.strategies;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configuration class that provides default implementations for various key generation strategies.
 * This class defines beans for cache key generation strategies that will be used
 * throughout the application when no custom implementation is provided.
 * 
 * <p>Each strategy bean is conditionally registered only if no other bean of the same type
 * is already present in the application context, allowing for easy customization by
 * providing alternative implementations.</p>
 */
@Configuration
public class KeyStrategyConfig {

    /**
     * Provides a default implementation of {@link HashCodeKeyStrategy}.
     * This bean is only registered if no other {@link HashCodeKeyStrategy} bean exists.
     *
     * To define your own strategy you can implement
     * @see org.hashtagcms.api.keygenerators.HashCodeKeyGenerator
     *
     * @return A new instance of {@link DefaultHashCodeKeyStrategy}
     */
    @Bean
    @ConditionalOnMissingBean(HashCodeKeyStrategy.class)
    public HashCodeKeyStrategy hashCodeKeyStrategy() {
        return new DefaultHashCodeKeyStrategy();
    }

    /**
     * Provides a default implementation of {@link ModuleCacheKeyStrategy}.
     * This bean is only registered if no other {@link ModuleCacheKeyStrategy} bean exists.
     *
     * To define your own strategy you can implement
     * @see ModuleCacheKeyStrategy
     *
     * @return A new instance of {@link DefaultModuleCacheKeyStrategy}
     */
    @Bean
    @ConditionalOnMissingBean(ModuleCacheKeyStrategy.class)
    public ModuleCacheKeyStrategy moduleCacheKeyStrategy() {
        return new DefaultModuleCacheKeyStrategy();
    }

    /**
     * Provides a default implementation of {@link LoadDataCacheKeyStrategy}.
     * This bean is only registered if no other {@link LoadDataCacheKeyStrategy} bean exists.
     *
     * To define your own strategy you can implement
     * @see org.hashtagcms.api.keygenerators.LoadDataCacheKeyGenerator
     *
     * @return A new instance of {@link DefaultLoadDataCacheKeyStrategy}
     */
    @Bean
    @ConditionalOnMissingBean(LoadDataCacheKeyStrategy.class)
    public LoadDataCacheKeyStrategy loadDataCacheKeyStrategy(UrlServiceParamKeys urlServiceParamKeys) {
        return new DefaultLoadDataCacheKeyStrategy(urlServiceParamKeys);
    }

    /** The visitor parameters a page can depend on (UrlService data_key_map keys), for the load-data cache key. */
    @Bean
    public UrlServiceParamKeys urlServiceParamKeys(
            org.springframework.beans.factory.ObjectProvider<org.springframework.jdbc.core.JdbcTemplate> jdbc) {
        return new UrlServiceParamKeys(jdbc);
    }

}
