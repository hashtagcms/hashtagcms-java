package org.hashtagcms.api.spi;

import org.hashtagcms.api.dto.ConfigData;
import org.hashtagcms.api.dto.ContentResponse;
import org.hashtagcms.api.dto.LoadDataRequest;
import org.apache.http.Header;

import java.util.List;
import java.util.Map;

/**
 * Swappable source of page/module data for the CMS. The frontend (and any other
 * consumer) depends on this interface rather than a concrete service, so the data
 * can come from:
 * <ul>
 *   <li>the in-process {@code LocalLoadDataProvider} (direct DB access), or</li>
 *   <li>a remote {@code RemoteLoadDataProvider} that calls {@code /api/sites/load-data}
 *       over HTTP (decoupled deployment), or</li>
 *   <li>a consumer-supplied implementation.</li>
 * </ul>
 *
 * <p>Register your own {@code @Bean} implementing this interface to override the
 * default (see {@link org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean}).</p>
 */
public interface LoadDataProvider {

    /**
     * Load the full rendered content payload for a page request.
     *
     * @param request         the site/platform/lang/category/store selector
     * @param headerList      inbound HTTP headers (device, client hints, etc.)
     * @param queryParameters request query parameters
     * @param isCacheDown     true to bypass/rebuild caches
     * @return the content response (html + metadata)
     */
    ContentResponse loadData(LoadDataRequest request,
                             List<Header> headerList,
                             Map<String, Object> queryParameters,
                             boolean isCacheDown) throws Exception;

    /**
     * Load the site configuration for a request.
     *
     * @param request     the site/platform/lang selector
     * @param isCacheDown true to bypass/rebuild caches
     * @return the site configuration
     */
    ConfigData getSiteConfig(LoadDataRequest request, boolean isCacheDown);
}
