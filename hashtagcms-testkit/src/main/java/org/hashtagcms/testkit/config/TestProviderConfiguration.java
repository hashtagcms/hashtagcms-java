package org.hashtagcms.testkit.config;

import org.hashtagcms.api.spi.LoadDataProvider;
import org.hashtagcms.testkit.provider.FakeLoadDataProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Test configuration supplying an in-memory {@link FakeLoadDataProvider}
 * bean when imported or enabled in test slices.
 */
@Configuration
public class TestProviderConfiguration {

    @Bean
    @ConditionalOnMissingBean(LoadDataProvider.class)
    public FakeLoadDataProvider fakeLoadDataProvider() {
        return new FakeLoadDataProvider();
    }
}
