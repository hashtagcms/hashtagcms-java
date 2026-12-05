package org.hashtagcms.api.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * Response structure for load-data API.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
@com.fasterxml.jackson.annotation.JsonPropertyOrder({"isLoginRequired", "isContentFound", "totalModules", "html", "meta"})
public class ContentResponse implements Serializable {

    /**
     * Head and footer values for the page: title and SEO meta (from the module flagged
     * {@code is_seo_module}, else the category, else the site), plus that module's extra
     * head/footer HTML.
     */
    private Html html;

    /**
     * False when a module flagged {@code is_mandatory} returned no rows; the frontend then
     * answers 404 (PHP {@code isContentFound}). Null from older APIs means true.
     */
    private Boolean isContentFound;

    /**
     * True when the category requires login or a module's first row has
     * {@code required_login = 1} (PHP {@code isLoginRequired}). Null means false.
     */
    private Boolean isLoginRequired;

    /** Number of modules loaded for the page (PHP {@code totalModules}). */
    private Integer totalModules;

    /**
     * The metadata associated with the content.
     * This includes information about the site, category, language, platform and theme data.
     * This defines the structure and the data of the web/app page.
     */
    @com.fasterxml.jackson.annotation.JsonProperty("meta") // the PHP API's name
    @JsonAlias("metaData") // the Java API's name before 1.0
    private MetaData metaData;

}
