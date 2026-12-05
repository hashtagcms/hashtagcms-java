package org.hashtagcms.frontend.config;

import tools.jackson.databind.ObjectMapper;
import org.hashtagcms.api.spi.LoadDataProvider;
import org.hashtagcms.core.config.Constants;
import org.hashtagcms.core.config.CoreAutoConfiguration;
import org.hashtagcms.core.httpclient.HttpClientRequestExecutor;
import org.hashtagcms.core.repo.jparepos.LangRepository;
import org.hashtagcms.core.repo.jparepos.PlatformRepository;
import org.hashtagcms.frontend.spi.RemoteLoadDataProvider;
import org.hashtagcms.frontend.web.LangPlatformResolveFilter;
import org.apache.http.impl.client.CloseableHttpClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.core.Ordered;

/**
 * Auto-configuration for the HashtagCMS Frontend (view-rendering) module.
 *
 * <p>The frontend resolves page data through a pluggable {@link LoadDataProvider}.
 * Two modes are supported, controlled by {@code htcms.frontend.data.mode}:
 *
 * <ul>
 *   <li><b>local</b> (default) – delegates to the in-process {@code LocalLoadDataProvider}
 *       bean registered by {@code hashtagcms-api}'s {@code ApiAutoConfiguration}.</li>
 *   <li><b>remote</b> – uses {@link RemoteLoadDataProvider}, which calls the
 *       remote API over HTTP (see {@link FrontendDataProperties}).</li>
 * </ul>
 *
 * <p>In both cases a consumer can still override the provider entirely by declaring
 * their own {@link LoadDataProvider} bean — the {@code @ConditionalOnMissingBean}
 * guard on both registrations ensures no conflict.
 */
@AutoConfiguration(after = CoreAutoConfiguration.class)
@EnableConfigurationProperties({FrontendDataProperties.class, HashtagCmsProperties.class})
@ComponentScan(
        basePackages = "org.hashtagcms.frontend",
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE,
                classes = FrontendAutoConfiguration.class))
public class FrontendAutoConfiguration {

    /**
     * Registers the {@link LangPlatformResolveFilter} ahead of the Spring Security filter
     * chain (which registers at order {@code -100}) so the optional {@code /[lang]/[platform]}
     * URL prefix is resolved and stripped before both Security and MVC see the request. This
     * gives every frontend endpoint (login, register, newsletter, password reset, category
     * pages, …) language/platform parity, mirroring PHP's global resolver middleware, and
     * backs the {@code htcms_get_path} link helper.
     */
    @Bean
    public FilterRegistrationBean<LangPlatformResolveFilter> langPlatformResolveFilter(
            LangRepository langRepository, PlatformRepository platformRepository) {
        FilterRegistrationBean<LangPlatformResolveFilter> reg = new FilterRegistrationBean<>(
                new LangPlatformResolveFilter(langRepository, platformRepository));
        reg.addUrlPatterns("/*");
        reg.setName("langPlatformResolveFilter");
        // Before Spring Security (SecurityProperties.DEFAULT_FILTER_ORDER = -100).
        reg.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return reg;
    }

    /**
     * Register a {@link RemoteLoadDataProvider} when {@code htcms.frontend.data.mode=remote}
     * and no other {@code LoadDataProvider} bean is already present. This lets the
     * frontend JAR run standalone without {@code hashtagcms-api}.
     */
    @Bean
    @ConditionalOnMissingBean(LoadDataProvider.class)
    @ConditionalOnProperty(name = "htcms.frontend.data.mode", havingValue = "remote")
    public LoadDataProvider remoteLoadDataProvider(
            HttpClientRequestExecutor httpExecutor,
            @Qualifier(Constants.HTTP_CLIENT_BEAN) CloseableHttpClient httpClient,
            FrontendDataProperties props,
            ObjectMapper objectMapper,
            @org.springframework.beans.factory.annotation.Value("${htcms.api.internal-key:${HTCMS_API_INTERNAL_KEY:}}") String internalKey) {
        return new RemoteLoadDataProvider(httpExecutor, httpClient, props, objectMapper, internalKey);
    }
}
