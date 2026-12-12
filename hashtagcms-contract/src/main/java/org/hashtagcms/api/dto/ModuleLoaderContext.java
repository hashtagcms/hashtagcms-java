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
     * The page's context values (PHP {@code InfoLoader} context vars): site_id, lang_id, platform_id,
     * category_id, store_id, iso_code, platform_name and the category's URL pattern values (link_rewrite,
     * year, ...). Query modules bind their {@code :name} placeholders from these. Never the visitor's input.
     */
    private Map<String, Object> queryParameters;

    /**
     * The visitor's own request parameters (query string or form body; PHP {@code request()->input()}).
     * Only a UrlService module reads them, for the keys in its data_key_map.
     */
    private Map<String, Object> requestParameters;

    /**
     * List of HTTP headers from the current request.
     */
    private List<Header> headerList;
}
