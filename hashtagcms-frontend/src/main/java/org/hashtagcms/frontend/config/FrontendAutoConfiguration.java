package org.hashtagcms.frontend.config;

import tools.jackson.databind.ObjectMapper;
import org.hashtagcms.api.spi.FrontendDataMode;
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
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingClass;
import org.springframework.boot.diagnostics.FailureAnalyzedException;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.FilterType;
import org.springframework.core.Ordered;

/**
 * Auto-configuration for the HashtagCMS Frontend (view-rendering) module.
 *
 * <p>The frontend resolves page data through a pluggable {@link LoadDataProvider}, chosen by
 * {@code htcms.frontend.data.mode} (see {@link FrontendDataMode}):
 *
 * <ul>
 *   <li><b>database</b> (default), or <b>local</b>: the in-process {@code LocalLoadDataProvider} registered by
 *       {@code hashtagcms-api}'s {@code ApiAutoConfiguration}.</li>
 *   <li><b>api</b>, or <b>remote</b>: {@link RemoteLoadDataProvider}, which calls the API over HTTP (see
 *       {@link FrontendDataProperties}).</li>
 * </ul>
 *
 * <p>Each provider is guarded by its mode, so exactly one is registered whatever order the auto-configurations
 * run in. A consumer can still replace the provider by declaring their own {@link LoadDataProvider} bean.</p>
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
     * The HTTP provider, registered when {@code htcms.frontend.data.mode} is {@code api} (or {@code remote}) and no
     * consumer bean replaces it. This lets the frontend run without {@code hashtagcms-api} and without a database.
     */
    @Bean
    @Conditional(FrontendDataMode.Api.class)
    @ConditionalOnMissingBean(LoadDataProvider.class)
    public LoadDataProvider remoteLoadDataProvider(
            HttpClientRequestExecutor httpExecutor,
            @Qualifier(Constants.HTTP_CLIENT_BEAN) CloseableHttpClient httpClient,
            FrontendDataProperties props,
            ObjectMapper objectMapper,
            @org.springframework.beans.factory.annotation.Value("${htcms.api.internal-key:${HTCMS_API_INTERNAL_KEY:}}") String internalKey) {
        return new RemoteLoadDataProvider(httpExecutor, httpClient, props, objectMapper, internalKey);
    }

    /**
     * A frontend-only jar (no {@code hashtagcms-api}) left in {@code database} mode has no provider to use. Fail at
     * startup with the fix, instead of with Spring's "no qualifying bean" message.
     */
    @Bean
    @Conditional(FrontendDataMode.Database.class)
    @ConditionalOnMissingClass("org.hashtagcms.api.spi.LocalLoadDataProvider")
    @ConditionalOnMissingBean(LoadDataProvider.class)
    public LoadDataProvider databaseModeWithoutApiModule() {
        throw new FailureAnalyzedException(
                FrontendDataMode.PROPERTY + " is database, but the hashtagcms-api module is not on the classpath, "
                        + "so the frontend has no database to read.",
                "For a frontend-only deployment, set " + FrontendDataMode.PROPERTY + "=api and "
                        + "htcms.frontend.data.api-base-url to the API's base URL. To read the database in-process, "
                        + "add the hashtagcms-api dependency.");
    }
}
