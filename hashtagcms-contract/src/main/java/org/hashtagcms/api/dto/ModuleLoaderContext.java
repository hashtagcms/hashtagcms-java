package org.hashtagcms.api.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.apache.http.Header;

import java.util.List;
import java.util.Map;
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ModuleLoaderContext {

    /**
     * Request store
     */
    private String storeId;

    /**
     * Request langId
     */
    private Long langId;

    /**
     * Request siteId
     */
    private Long siteId;

    /**
     * Request platformId
     */
    private Long platformId;

    /**
     * Request categoryId
     */
    private Long categoryId;

    /**
     * Request language iso code
     */
    private String lang;

    /**
     * Request platform name (e.g., "web", "mobile").
     */
    private String platform;

    /**
     * Request category link rewrite (e.g. menu, home)
     */
    private String category;

    /**
     * Map of query parameters from the current request.
     */
    private Map<String, Object> queryParameters;

    /**
     * List of HTTP headers from the current request.
     */
    private List<Header> headerList;
}
