package org.hashtagcms.frontend.config;

import tools.jackson.databind.ObjectMapper;
import org.hashtagcms.api.spi.FrontendDataMode;
import org.hashtagcms.api.spi.LoadDataProvider;
import org.hashtagcms.support.config.Constants;
import org.hashtagcms.support.config.SupportAutoConfiguration;
import org.hashtagcms.api.gateway.ContentGateway;
import org.hashtagcms.frontend.spi.RemoteLoadDataProvider;
import org.hashtagcms.api.gateway.InteractionGateway;
import org.hashtagcms.api.gateway.UserGateway;
import org.hashtagcms.frontend.remote.ApiClient;
import org.hashtagcms.frontend.remote.FrontendCache;
import org.hashtagcms.frontend.remote.HttpContentGateway;
import org.hashtagcms.frontend.remote.HttpInteractionGateway;
import org.hashtagcms.frontend.remote.HttpUserGateway;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.CacheManager;
import org.hashtagcms.frontend.web.LangPlatformResolveFilter;
import org.hashtagcms.frontend.web.SiteResolver;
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
@lombok.extern.slf4j.Slf4j
// After core too, when it is present (a bundle), without depending on it.
@AutoConfiguration(after = SupportAutoConfiguration.class,
        afterName = "org.hashtagcms.core.config.CoreAutoConfiguration")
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
            ContentGateway contentGateway, SiteResolver siteResolver) {
        FilterRegistrationBean<LangPlatformResolveFilter> reg = new FilterRegistrationBean<>(
                new LangPlatformResolveFilter(contentGateway, siteResolver));
        reg.addUrlPatterns("/*");
        reg.setName("langPlatformResolveFilter");
        // Before Spring Security (SecurityProperties.DEFAULT_FILTER_ORDER = -100).
        reg.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return reg;
    }

    // ── api mode: everything over HTTP. Each bean is guarded by the mode, and a consumer can replace any of them. ──

    /**
     * The HTTP client for the API. Also where {@code api} mode is checked at startup: a site must be named, and a
     * plain {@code http://} URL or a missing internal key is reported.
     */
    @Bean
    @Conditional(FrontendDataMode.Api.class)
    @ConditionalOnMissingBean(ApiClient.class)
    public ApiClient htcmsApiClient(@Qualifier(Constants.HTTP_CLIENT_BEAN) CloseableHttpClient httpClient,
                                    ObjectMapper objectMapper,
                                    FrontendDataProperties props,
                                    HashtagCmsProperties frontend,
                                    @Value("${htcms.frontend.domains:}") String domains,
                                    @Value("${htcms.api.internal-key:${HTCMS_API_INTERNAL_KEY:}}") String internalKey) {
        checkApiMode(props.getApiBaseUrl(), frontend.getSite(), domains, internalKey);
        return new ApiClient(httpClient, objectMapper, props.getApiBaseUrl(), internalKey);
    }

    /**
     * Startup checks for {@code api} mode. A frontend with no site to serve fails; a plain {@code http://} API on
     * another host, or no internal key, only logs a warning, since both work but have a cost.
     */
    static void checkApiMode(String apiBaseUrl, String site, String domains, String internalKey) {
        if ((site == null || site.isBlank()) && (domains == null || domains.isBlank())) {
            throw new FailureAnalyzedException(
                    FrontendDataMode.PROPERTY + " is api, but no site is set, so the frontend can't tell the API which "
                            + "site to load.",
                    "Set htcms.frontend.domains to host=site-context pairs (for example www.example.com=htcms), "
                            + "or htcms.frontend.site to the site context, or both.");
        }
        boolean hasKey = internalKey != null && !internalKey.isBlank();
        if (hasKey && isPlainHttpToAnotherHost(apiBaseUrl)) {
            log.warn("[frontend] htcms.frontend.data.api-base-url is plain http:// ({}), so the internal key and "
                    + "visitors' passwords travel unencrypted. Use https:// unless the API is on a private network.",
                    apiBaseUrl);
        }
        if (!hasKey) {
            log.warn("[frontend] api mode without htcms.api.internal-key: the API hides login-required content from "
                    + "this frontend, rate-limits all visitors as one, and won't hand out password-reset tokens. Set "
                    + "the same key on the API and here.");
        }
    }

    /** True for {@code http://} to anything but localhost. */
    static boolean isPlainHttpToAnotherHost(String url) {
        if (url == null || !url.regionMatches(true, 0, "http://", 0, 7)) return false;
        try {
            String host = java.net.URI.create(url).getHost();
            return host == null || !(host.equalsIgnoreCase("localhost") || host.equals("127.0.0.1")
                    || host.equals("::1") || host.equals("[::1]"));
        } catch (IllegalArgumentException e) {
            return true;
        }
    }

    /** The frontend's copy of the API's answers ({@code htcms.cache.enabled=false} turns it off). */
    @Bean
    @Conditional(FrontendDataMode.Api.class)
    @ConditionalOnMissingBean(FrontendCache.class)
    public FrontendCache htcmsFrontendCache(ObjectProvider<CacheManager> cacheManager,
                                            @Value("${htcms.cache.enabled:true}") boolean cacheEnabled) {
        return new FrontendCache(cacheManager, cacheEnabled);
    }

    /**
     * The HTTP provider, registered when {@code htcms.frontend.data.mode} is {@code api} (or {@code remote}) and no
     * consumer bean replaces it. This lets the frontend run without {@code hashtagcms-api} and without a database.
     */
    @Bean
    @Conditional(FrontendDataMode.Api.class)
    @ConditionalOnMissingBean(LoadDataProvider.class)
    public LoadDataProvider remoteLoadDataProvider(ApiClient api, FrontendCache cache, FrontendDataProperties props) {
        return new RemoteLoadDataProvider(api, cache, props);
    }

    @Bean
    @Conditional(FrontendDataMode.Api.class)
    @ConditionalOnMissingBean(ContentGateway.class)
    public ContentGateway httpContentGateway(ApiClient api, LoadDataProvider loadDataProvider, HashtagCmsProperties frontend) {
        return new HttpContentGateway(api, loadDataProvider, frontend.getSite(), frontend.getLang(),
                frontend.getPlatform(), frontend.getStoreId());
    }

    @Bean
    @Conditional(FrontendDataMode.Api.class)
    @ConditionalOnMissingBean(InteractionGateway.class)
    public InteractionGateway httpInteractionGateway(ApiClient api) {
        return new HttpInteractionGateway(api, backgroundSender());
    }

    @Bean
    @Conditional(FrontendDataMode.Api.class)
    @ConditionalOnMissingBean(UserGateway.class)
    public UserGateway httpUserGateway(ApiClient api) {
        return new HttpUserGateway(api);
    }

    /**
     * Signs visitors in through the API, in place of the database form login (core registers that one in
     * {@code database} mode only). In a bundle the principal is still the local user, so the admin works.
     */
    @Bean
    @Conditional(FrontendDataMode.Api.class)
    @ConditionalOnMissingBean(org.springframework.security.authentication.AuthenticationProvider.class)
    public org.springframework.security.authentication.AuthenticationProvider apiAuthenticationProvider(
            UserGateway userGateway,
            org.springframework.beans.factory.ObjectProvider<org.springframework.security.core.userdetails.UserDetailsService> localUsers) {
        return new org.hashtagcms.frontend.security.ApiAuthenticationProvider(userGateway, localUsers);
    }

    /** Ends the visitor's API token on logout. */
    @Bean
    @Conditional(FrontendDataMode.Api.class)
    public org.hashtagcms.frontend.security.ApiLogoutHandler apiLogoutHandler(UserGateway userGateway) {
        return new org.hashtagcms.frontend.security.ApiLogoutHandler(userGateway);
    }

    /**
     * Two daemon threads that send page views to the API. When the API is slow and 1,000 views are waiting, new ones
     * are dropped rather than held in memory.
     */
    private static java.util.concurrent.Executor backgroundSender() {
        java.util.concurrent.atomic.AtomicInteger n = new java.util.concurrent.atomic.AtomicInteger();
        return new java.util.concurrent.ThreadPoolExecutor(2, 2, 0L, java.util.concurrent.TimeUnit.MILLISECONDS,
                new java.util.concurrent.ArrayBlockingQueue<>(1000), r -> {
                    Thread t = new Thread(r, "htcms-api-views-" + n.incrementAndGet());
                    t.setDaemon(true);
                    return t;
                }, new java.util.concurrent.ThreadPoolExecutor.AbortPolicy());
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
