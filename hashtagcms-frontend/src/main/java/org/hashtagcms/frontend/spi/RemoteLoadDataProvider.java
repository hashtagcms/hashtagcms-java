package org.hashtagcms.frontend.spi;

import tools.jackson.databind.ObjectMapper;
import org.hashtagcms.api.dto.ConfigData;
import org.hashtagcms.api.dto.ContentResponse;
import org.hashtagcms.api.dto.LoadDataRequest;
import org.hashtagcms.api.spi.LoadDataProvider;
import org.hashtagcms.core.config.Constants;
import org.hashtagcms.core.httpclient.HttpClientRequestExecutor;
import org.hashtagcms.frontend.config.FrontendDataProperties;
import lombok.extern.slf4j.Slf4j;
import org.apache.http.Header;
import org.apache.http.impl.client.CloseableHttpClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpMethod;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A {@link LoadDataProvider} that calls the remote HashtagCMS API over HTTP.
 * This allows the Frontend JAR to run without {@code hashtagcms-api} on the
 * classpath.
 *
 * <p>Activate by setting:
 * <pre>
 * htcms.frontend.data.mode=remote
 * htcms.frontend.data.api-base-url=http://api-host:8080/api
 * </pre>
 */
@Slf4j
public class RemoteLoadDataProvider implements LoadDataProvider {

    private static final String CB_NAME = "remoteLoadDataProvider";

    private final HttpClientRequestExecutor httpExecutor;
    private final CloseableHttpClient httpClient;
    private final FrontendDataProperties props;
    private final ObjectMapper objectMapper;
    /**
     * Shared secret sent to the API as {@code X-Htcms-Internal-Key} so it returns login-required content (this
     * frontend enforces login itself). It is {@code htcms.api.internal-key}, the same key the API checks. Without it
     * the API strips module data from login-required pages.
     */
    private final String internalKey;

    public RemoteLoadDataProvider(HttpClientRequestExecutor httpExecutor,
                                  @Qualifier(Constants.HTTP_CLIENT_BEAN) CloseableHttpClient httpClient,
                                  FrontendDataProperties props,
                                  ObjectMapper objectMapper,
                                  String internalKey) {
        this.httpExecutor = httpExecutor;
        this.httpClient = httpClient;
        this.props = props;
        this.objectMapper = objectMapper;
        this.internalKey = internalKey;
    }

    @Override
    public ContentResponse loadData(LoadDataRequest request,
                                    List<Header> headerList,
                                    Map<String, Object> queryParameters,
                                    boolean isCacheDown) throws Exception {
        String url = props.getApiBaseUrl() + "/sites/load-data";
        Map<String, String> params = buildParams(request);
        if (isCacheDown) {
            params.put("cacheDown", "true");
        }
        // Pass along any extra query params from the original request
        if (queryParameters != null) {
            queryParameters.forEach((k, v) -> params.putIfAbsent(k, v != null ? v.toString() : null));
        }

        List<Header> headers = headerList;
        if (internalKey != null && !internalKey.isBlank()) {
            headers = new java.util.ArrayList<>(headerList != null ? headerList : List.of());
            headers.add(new org.apache.http.message.BasicHeader("X-Htcms-Internal-Key", internalKey));
        }
        log.debug("RemoteLoadDataProvider → GET {}", url);
        String json = httpExecutor.execute(CB_NAME, HttpMethod.GET, url, headers, params, null, httpClient);
        return objectMapper.readValue(json, ContentResponse.class);
    }

    @Override
    public ConfigData getSiteConfig(LoadDataRequest request, boolean isCacheDown) {
        String url = props.getApiBaseUrl() + "/sites/site-configs";
        Map<String, String> params = buildParams(request);
        if (isCacheDown) {
            params.put("cacheDown", "true");
        }
        try {
            log.debug("RemoteLoadDataProvider → GET {}", url);
            String json = httpExecutor.execute(CB_NAME, HttpMethod.GET, url, null, params, null, httpClient);
            return objectMapper.readValue(json, ConfigData.class);
        } catch (Exception ex) {
            log.error("RemoteLoadDataProvider: failed to fetch site-config from {}: {}", url, ex.getMessage(), ex);
            throw new RuntimeException("Failed to fetch remote site config", ex);
        }
    }

    // ────────────────────────────────────────────────────────────────────────
    private Map<String, String> buildParams(LoadDataRequest req) {
        Map<String, String> params = new HashMap<>();
        if (req.getSite() != null)      params.put("site",      req.getSite());
        if (req.getPlatform() != null)  params.put("platform",  req.getPlatform());
        if (req.getLang() != null)      params.put("lang",       req.getLang());
        if (req.getCategory() != null)  params.put("category",  req.getCategory());
        if (req.getStoreId() != null)   params.put("storeId",   req.getStoreId());
        return params;
    }
}
