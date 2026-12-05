package org.hashtagcms.api.config;

import org.hashtagcms.api.service.LoadDataService;
import org.hashtagcms.api.service.SiteConfigService;
import org.hashtagcms.api.spi.FrontendDataMode;
import org.hashtagcms.api.spi.LoadDataProvider;
import org.hashtagcms.api.spi.LocalLoadDataProvider;
import org.hashtagcms.core.config.CoreAutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.FilterType;

/**
 * Auto-configuration for the HashtagCMS API (headless load-data) module. Wires the
 * module's controllers and services.
 */
@AutoConfiguration(after = CoreAutoConfiguration.class)
@EnableConfigurationProperties(ApiProperties.class)
@ComponentScan(
        basePackages = "org.hashtagcms.api",
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE,
                classes = ApiAutoConfiguration.class))
public class ApiAutoConfiguration {

    /**
     * The in-process data provider for a bundled frontend, registered only when
     * {@code htcms.frontend.data.mode} is {@code database} (or {@code local}, or not set). In {@code api} mode the
     * frontend registers its HTTP provider instead; the mode condition, not the order of the auto-configurations,
     * decides which one exists. A consumer can still replace it by declaring their own {@link LoadDataProvider}
     * bean.
     */
    @Bean
    @Conditional(FrontendDataMode.Database.class)
    @ConditionalOnMissingBean(LoadDataProvider.class)
    public LoadDataProvider loadDataProvider(LoadDataService loadDataService,
                                             SiteConfigService siteConfigService) {
        return new LocalLoadDataProvider(loadDataService, siteConfigService);
    }
}
