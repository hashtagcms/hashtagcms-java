package org.hashtagcms.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.io.Serializable;
import java.util.Map;


@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ModuleData implements Serializable {

    /**
     * The display name of the module.
     */
    private String name;
    /**
     * A unique identifier for the module type.
     */
    private String alias;
    /**
     * The name of the view template to use for rendering this module.
     */
    private String viewName;

    /**
     * The type of module loader used to load it's data.
     */
    private String dataType;
    /**
     * The API endpoint URL from which to fetch this module's data by client.
     * This is used in ServiceLater Module, because it's data is fetched on client side.
     */
    private String apiUrl;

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

    /** Flag (0/1): cache this module separately for each user. */
    private byte individualCache;

    /**
     * The HTTP method type to use when fetching data from the API URL.
     * Common values are 'GET', 'POST', etc.
     */
    private String methodType;

    /** Comma-separated query params passed to the service URL of this module. */
    private String serviceParams;

    /**
     * The display position of this module on the page, in comparison to other modules in the Hook.
     */
    private int position;

    /**
     * Any error message associated with this module.
     * If not null, indicates that there was an error loading or processing the module.
     */
    private String error;

    /** Flag (0/1): an empty result means the page's content was not found (see {@code isContentFound}). */
    private byte isMandatory;

    /** False when this module is mandatory and returned no rows. */
    private Boolean isContentFound;

    /** Flag (0/1): this module's first row supplies the page's SEO meta and page info. */
    private byte isSeoModule;

    /** Flag (0/1): other modules on the page can read this module's data (PHP {@code htcms_get_shared_data}). */
    private byte shared;

    /** The module's id, as the PHP API sends it. */
    private Long id;

    /** The site the module belongs to. */
    private Long siteId;

    /** {@code %{cms.module.<alias>}%}, the placeholder for the module in a theme's skeleton. */
    private String placeholder;

    private String description;

    private String linkedModule;

    private byte liveEdit;

    private String cacheGroup;

    /**
     * The module's request headers (JSON), as the PHP API sends them.
     */
    private String headers;

    /**
     * The module's data source (a query or a URL) and its parameter names. Sent, as in PHP's
     * {@code ModuleResource}, for a {@code ServiceLater} module, which the client loads itself, and in a local or dev
     * environment; left out otherwise.
     */
    private String dataHandler;

    private String dataKeyMap;

    /** The module's extra query and its name. Sent only in a local or dev environment, as in PHP. */
    private String queryStatement;

    private String queryAs;

}
