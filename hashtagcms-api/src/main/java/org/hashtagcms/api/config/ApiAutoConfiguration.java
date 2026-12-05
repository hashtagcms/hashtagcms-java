package org.hashtagcms.api.config;

import org.hashtagcms.api.gateway.ContentGateway;
import org.hashtagcms.api.gateway.DatabaseContentGateway;
import org.hashtagcms.api.gateway.DatabaseInteractionGateway;
import org.hashtagcms.api.gateway.DatabaseUserGateway;
import org.hashtagcms.api.gateway.InteractionGateway;
import org.hashtagcms.api.gateway.UserGateway;
import org.hashtagcms.api.service.BlogLatestService;
import org.hashtagcms.api.service.LoadDataService;
import org.hashtagcms.api.service.SiteConfigService;
import org.hashtagcms.api.spi.FrontendDataMode;
import org.hashtagcms.api.spi.LoadDataProvider;
import org.hashtagcms.api.spi.LocalLoadDataProvider;
import org.hashtagcms.core.config.CoreAutoConfiguration;
import org.hashtagcms.core.repo.jparepos.CommentRepository;
import org.hashtagcms.core.repo.jparepos.ContactRepository;
import org.hashtagcms.core.repo.jparepos.LangRepository;
import org.hashtagcms.core.repo.jparepos.PlatformRepository;
import org.hashtagcms.core.repo.jparepos.SiteRepository;
import org.hashtagcms.core.repo.jparepos.SubscriberRepository;
import org.hashtagcms.core.repo.jparepos.ThemeRepository;
import org.hashtagcms.core.repo.jparepos.UserProfileRepository;
import org.hashtagcms.core.repo.jparepos.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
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

    // The database gateways for a bundled frontend, registered only in database mode, as the load-data provider
    // above is; in api mode the frontend registers its HTTP gateways instead. A consumer can replace each with its
    // own bean.

    @Bean
    @Conditional(FrontendDataMode.Database.class)
    @ConditionalOnMissingBean(ContentGateway.class)
    public ContentGateway databaseContentGateway(SiteRepository siteRepository, ThemeRepository themeRepository,
                                                 LangRepository langRepository, PlatformRepository platformRepository,
                                                 BlogLatestService blogLatestService) {
        return new DatabaseContentGateway(siteRepository, themeRepository, langRepository, platformRepository, blogLatestService);
    }

    @Bean
    @Conditional(FrontendDataMode.Database.class)
    @ConditionalOnMissingBean(InteractionGateway.class)
    public InteractionGateway databaseInteractionGateway(ContactRepository contactRepository,
                                                         SubscriberRepository subscriberRepository,
                                                         CommentRepository commentRepository,
                                                         SiteRepository siteRepository, JdbcTemplate jdbcTemplate,
                                                         ApplicationEventPublisher eventPublisher) {
        return new DatabaseInteractionGateway(contactRepository, subscriberRepository, commentRepository,
                siteRepository, jdbcTemplate, eventPublisher);
    }

    @Bean
    @Conditional(FrontendDataMode.Database.class)
    @ConditionalOnMissingBean(UserGateway.class)
    public UserGateway databaseUserGateway(UserRepository userRepository, UserProfileRepository userProfileRepository,
                                           JdbcTemplate jdbcTemplate, PasswordEncoder passwordEncoder,
                                           @Value("${htcms.security.password-reset.expire-minutes:60}") long expireMinutes) {
        return new DatabaseUserGateway(userRepository, userProfileRepository, jdbcTemplate, passwordEncoder, expireMinutes);
    }
}
