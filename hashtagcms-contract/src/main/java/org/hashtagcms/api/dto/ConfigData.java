package org.hashtagcms.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

/**
 * Response structure of site-config API. Holds plain DTOs only (no JPA entities), so a frontend in {@code api} mode
 * reads it without the core module.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Builder
public class ConfigData implements Serializable {

    /**
     * The site's title and basic information.
     * Contains essential metadata about the site including its name, description,
     * and other identifying information.
     */
    private SiteTitleData site;

    /**
     * Default configuration values that apply for the given site.
     * These values are used as fallbacks when more specific settings are not present.
     */
    private DefaultData defaultData;

    /**
     * The list of platforms supported by the site.
     * Each platform represents a different device type (e.g., web, ios, android).
     */
    private List<PlatformData> platformData;

    /**
     * The list of languages available for the site's content.
     * This enables multi-language support and internationalization.
     */
    private List<LangData> lang;

    /**
     * The complete list of categories supported by this site.
     */
    private List<CategoryAllData> categories;

    /**
     * The default currency used for the site.
     */
    private CurrencyData currency;

    /**
     * The list of geographical zones/regions configured for the site.
     */
    private List<ZoneData> zone;

    /**
     * The list of countries supported by the site.
     */
    private List<CountryData> countries;

    /**
     * List of additional site properties
     */
    private List<PropData> props;

    /**
     * The festivals showing today (PHP {@code FestivalResource}: id, name, image, bodyCss, lottie, lottieAttributes,
     * lottieStyles, lottieHideOnComplete, startDate, endDate, position, extra). Left out when there are none.
     */
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    private List<java.util.Map<String, Object>> festivals;

}
