package hashtag.cms.api.config;

import hashtag.cms.api.service.LoadDataService;
import hashtag.cms.api.service.SiteConfigService;
import hashtag.cms.api.spi.LoadDataProvider;
import hashtag.cms.api.spi.LocalLoadDataProvider;
import hashtag.cms.core.config.CoreAutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;

/**
 * Auto-configuration for the HashtagCMS API (headless load-data) module. Wires the
 * module's controllers and services.
 */
@AutoConfiguration(after = CoreAutoConfiguration.class)
@EnableConfigurationProperties(ApiProperties.class)
@ComponentScan(
        basePackages = "hashtag.cms.api",
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE,
                classes = ApiAutoConfiguration.class))
public class ApiAutoConfiguration {

    /**
     * Default in-process data provider. A consumer (or the frontend in remote mode)
     * can override the CMS data source simply by declaring their own
     * {@link LoadDataProvider} bean.
     */
    @Bean
    @ConditionalOnMissingBean(LoadDataProvider.class)
    public LoadDataProvider loadDataProvider(LoadDataService loadDataService,
                                             SiteConfigService siteConfigService) {
        return new LocalLoadDataProvider(loadDataService, siteConfigService);
    }
}
