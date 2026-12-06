package org.hashtagcms.api.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LoadedModule implements Serializable {

    /**
     * Unique identifier for the module instance.
     */
    private Long id;

    /**
     * The display name of the module.
     */
    private String name;

    /**
     * A unique string identifier for the module type.
     */
    private String alias;

    /**
     * The name of the view template to use when rendering this module.
     */
    private String viewName;

    /**
     * The type of module loader to use to load it's data.
     */
    private String dataType;

    /**
     * The API endpoint URL from which to fetch this module's data by client.
     * This is used in ServiceLater Module, because it's data is fetched on client side.
     */
    private String apiUrl;

    /**
     * The HTTP method to use when making API requests for this module.
     * Common values are "GET", "POST", "PUT", "DELETE", etc.
     */
    private String methodType;

    /**
     * The actual data to be displayed by this module.
     */
    private Object data;

    /**
     * Additional service-specific data for this module.
     * This is used in QueryService Module, where both query and service request are executed.
     */
    private Object serviceData;

    /**
     * Additional query data for this module.
     * This is used in QueryService Module, where both query and service request are executed.
     */
    private Object queryData;

    /**
     * A map of properties specific to this module.
     * This allows for flexible configuration of module behavior.
     */
    private Map<String, Object> moduleProps;

    /** Placeholder of the hook this module renders into, e.g. {@code %{cms.hook.MAIN}%}. */
    private String placeholder;

    /**
     * The display position of this module on the page, in comparison to other modules in the Hook.
     */
    private Integer position;

    /** Flag (0/1): cache this module separately for each user. */
    private byte individualCache;

    /**
     * Query params to be included in API requests made by this module.
     * It's a comma separated list of params.
     */
    private String serviceParams;

    /**
     * Contains any error message that occurred while loading or processing the module.
     * If this is not null, it indicates that the module failed to load properly.
     */
    private String error;

    /**
     * HTTP headers to be included in API requests made by this module.
     * This is typically a JSON string that gets parsed into headers.
     */
    private String headers;

    /** Flag (0/1): an empty result means the page's content was not found and the frontend answers 404. */
    private byte isMandatory;

    /**
     * Flag (0/1): this module's first row supplies the page's SEO values ({@code meta_title},
     * {@code meta_description}, {@code meta_keywords}, {@code meta_robots}, {@code meta_canonical},
     * {@code header_content}, {@code footer_content}); missing values fall back to the category's.
     */
    private byte isSeoModule;

    /** Flag (0/1): other modules on the page can read this module's data (PHP {@code htcms_get_shared_data}). */
    private byte shared;

    private Long siteId;

    private String description;

    private String linkedModule;

    private byte liveEdit;

    private String cacheGroup;

    private String dataKeyMap;

    private String queryStatement;

    private String queryAs;

    /**
     * Query or Service URL or filtration for this module.
     */
    private String dataHandler;

}
