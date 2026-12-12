package org.hashtagcms.frontend.spi;

import lombok.extern.slf4j.Slf4j;
import org.apache.http.Header;
import org.hashtagcms.api.dto.ConfigData;
import org.hashtagcms.api.dto.ContentResponse;
import org.hashtagcms.api.dto.LoadDataRequest;
import org.hashtagcms.api.spi.LoadDataProvider;
import org.hashtagcms.support.exceptions.ResourceNotFoundException;
import org.hashtagcms.frontend.config.FrontendDataProperties;
import org.hashtagcms.frontend.security.CurrentVisitor;
import org.hashtagcms.frontend.remote.ApiClient;
import org.hashtagcms.frontend.remote.FrontendCache;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * A {@link LoadDataProvider} that calls a HashtagCMS API over HTTP, so the frontend runs without
 * {@code hashtagcms-api} and without a database ({@code htcms.frontend.data.mode=api}).
 *
 * <ul>
 *   <li>The site config comes from {@code /public/configs/v1/site-configs} and the page data from
 *       {@code /public/sites/v1/load-data}, through the frontend's own copy ({@link FrontendCache}) with the
 *       lifetimes {@code htcms.frontend.data.config-cache-ttl} and {@code data-cache-ttl}.</li>
 *   <li>Only successful answers are kept. Signed-in visitors and form posts always get fresh page data, and
 *       {@code isCacheDown} ({@code ?cacheDown=true}) fetches fresh data and refreshes the copy.</li>
 *   <li>An API answer of 404 (unknown site or category) becomes a {@link ResourceNotFoundException}, so the frontend
 *       shows the theme's 404 page, as in {@code database} mode.</li>
 * </ul>
 */
@Slf4j
public class RemoteLoadDataProvider implements LoadDataProvider {

    private final ApiClient api;
    private final FrontendCache cache;
    private final FrontendDataProperties props;

    public RemoteLoadDataProvider(ApiClient api, FrontendCache cache, FrontendDataProperties props) {
        this.api = api;
        this.cache = cache;
        this.props = props;
    }

    @Override
    public ContentResponse loadData(LoadDataRequest request,
                                    List<Header> headerList,
                                    Map<String, Object> queryParameters,
                                    boolean isCacheDown) throws Exception {
        Map<String, Object> params = params(request);
        if (queryParameters != null) {
            queryParameters.forEach(params::putIfAbsent);
        }
        boolean cacheable = !signedIn() && !isFormPost();
        String key = cacheKey(params);
        if (cacheable && !isCacheDown) {
            String cached = cache.get(FrontendCache.DATA, key);
            if (cached != null) {
                return api.read(new ApiClient.Response(200, cached), ContentResponse.class);
            }
        }
        // A signed-in visitor's token, so the API knows the user (login-required pages, user-specific modules).
        ApiClient.Response response = api.get(ApiClient.LOAD_DATA, params, CurrentVisitor.apiToken());
        ContentResponse data = readOrThrow(response, ContentResponse.class, "page data for '" + request.getCategory() + "'");
        // A page whose mandatory module found nothing is a 404 page: not worth a copy, and keeping one for every
        // mistyped URL would let anyone fill the cache.
        if (cacheable && !Boolean.FALSE.equals(data.getIsContentFound())) {
            cache.put(FrontendCache.DATA, key, response.body(), props.getDataCacheTtl());
        }
        return data;
    }

    @Override
    public ConfigData getSiteConfig(LoadDataRequest request, boolean isCacheDown) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("site", request.getSite());
        params.put("lang", request.getLang());
        params.put("platform", request.getPlatform());
        String key = cacheKey(params);
        if (!isCacheDown) {
            String cached = cache.get(FrontendCache.CONFIG, key);
            if (cached != null) {
                return api.read(new ApiClient.Response(200, cached), ConfigData.class);
            }
        }
        ApiClient.Response response = api.get(ApiClient.SITE_CONFIGS, params, null);
        ConfigData config = readOrThrow(response, ConfigData.class, "the site config of '" + request.getSite() + "'");
        cache.put(FrontendCache.CONFIG, key, response.body(), props.getConfigCacheTtl());
        return config;
    }

    @Override
    public org.hashtagcms.api.dto.SitemapData sitemap(String site, boolean isCacheDown) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("site", site);
        String key = "sitemap|" + cacheKey(params);
        if (!isCacheDown) {
            String cached = cache.get(FrontendCache.CONFIG, key);
            if (cached != null) {
                return api.read(new ApiClient.Response(200, cached), org.hashtagcms.api.dto.SitemapData.class);
            }
        }
        ApiClient.Response response = api.get(ApiClient.SITEMAP, params, null);
        org.hashtagcms.api.dto.SitemapData data = readOrThrow(response, org.hashtagcms.api.dto.SitemapData.class,
                "the sitemap of '" + site + "'");
        cache.put(FrontendCache.CONFIG, key, response.body(), props.getConfigCacheTtl());
        return data;
    }

    private <T> T readOrThrow(ApiClient.Response response, Class<T> type, String what) {
        if (response.status() == 404) {
            throw new ResourceNotFoundException("The API has no " + what + ": " + response.body());
        }
        if (!response.ok()) {
            throw new IllegalStateException("The API answered " + response.status() + " for " + what + ": " + response.body());
        }
        return api.read(response, type);
    }

    private static Map<String, Object> params(LoadDataRequest req) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("site", req.getSite());
        params.put("platform", req.getPlatform());
        params.put("lang", req.getLang());
        params.put("category", req.getCategory());
        params.put("storeId", req.getStoreId());
        return params;
    }

    /** {@code site=<site>|k=v&k=v...}, with the parameters in name order. */
    static String cacheKey(Map<String, Object> params) {
        StringBuilder key = new StringBuilder("site=").append(params.get("site")).append('|');
        new TreeMap<>(params).forEach((k, v) -> {
            if (v != null && !"site".equals(k)) key.append(k).append('=').append(v).append('&');
        });
        return key.toString();
    }

    private static boolean signedIn() {
        return CurrentVisitor.isSignedIn();
    }

    private static boolean isFormPost() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            return !"GET".equalsIgnoreCase(attrs.getRequest().getMethod())
                    && !"HEAD".equalsIgnoreCase(attrs.getRequest().getMethod());
        }
        return false;
    }
}
