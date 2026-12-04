package com.example.consumer.config;

import com.example.consumer.provider.CustomLoadDataProvider;
import org.hashtagcms.api.spi.LoadDataProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configuration enabling {@link CustomLoadDataProvider} when the property
 * {@code cms.consumer.custom-provider.enabled=true} is configured.
 */
@Configuration
@ConditionalOnProperty(name = "cms.consumer.custom-provider.enabled", havingValue = "true")
public class CustomProviderConfig {

    @Bean
    public LoadDataProvider customLoadDataProvider() {
        return new CustomLoadDataProvider();
    }
}
