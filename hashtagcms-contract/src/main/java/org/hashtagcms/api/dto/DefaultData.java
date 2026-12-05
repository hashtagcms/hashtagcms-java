package org.hashtagcms.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * Contains default configuration values for a site.
 * This DTO is used to store and transfer default settings that are used
 * when specific values are not provided or need to be overridden.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
@com.fasterxml.jackson.annotation.JsonPropertyOrder({"categoryId", "themeId", "platformId", "langId", "countryId", "currencyId", "category"})
public class DefaultData implements Serializable {
    /** 
     * The default category ID for the site.
     */
    private long categoryId;

    /** 
     * The default language ID for the site.
     */
    private long langId;

    /** 
     * The default platform ID for the site.
     */
    private long platformId;

    /** 
     * The default currency ID for the site.
     */
    private long currencyId;

    /** 
     * The default country ID for the site.
     */
    private long countryId;

    /** The site's default theme, as the PHP API sends it. */
    private long themeId;

    /** The site's default category, as the PHP API sends it. */
    private CategoryAllData category;
}
