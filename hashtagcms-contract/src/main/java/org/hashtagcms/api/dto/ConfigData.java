package org.hashtagcms.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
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
@JsonPropertyOrder({"site", "defaultData", "platforms", "langs", "currencies", "zones", "countries", "categories", "props", "festivals"})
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
    @JsonProperty("platforms") // the PHP API's name; the Java API's name before 1.0 is still read
    @JsonAlias("platformData")
    private List<PlatformData> platformData;

    /**
     * The list of languages available for the site's content.
     * This enables multi-language support and internationalization.
     */
    @JsonProperty("langs") // the PHP API's name; the Java API's name before 1.0 is still read
    @JsonAlias("lang")
    private List<LangData> lang;

    /**
     * The complete list of categories supported by this site.
     */
    private List<CategoryAllData> categories;

    /** The site's currencies, as the PHP API sends them. */
    private List<CurrencyData> currencies;

    /**
     * The site's own currency ({@link #getCurrency()}). Not sent; read from the Java API's answers before 1.0, which
     * sent this one currency.
     */
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private CurrencyData currency;

    /**
     * The list of geographical zones/regions configured for the site.
     */
    @JsonProperty("zones") // the PHP API's name; the Java API's name before 1.0 is still read
    @JsonAlias("zone")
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


    /** The site's own currency: the one in {@link #currencies} whose id is {@code defaultData.currencyId}, else the first. */
    public CurrencyData getCurrency() {
        if (currency != null || currencies == null || currencies.isEmpty()) return currency;
        long wanted = defaultData != null ? defaultData.getCurrencyId() : 0;
        return currencies.stream()
                .filter(c -> c != null && c.getId() != null && c.getId() == wanted)
                .findFirst().orElse(currencies.get(0));
    }
}
