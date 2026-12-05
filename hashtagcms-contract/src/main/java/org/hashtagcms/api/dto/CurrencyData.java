package org.hashtagcms.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/** A currency in the site config, with the site's own rate and markup. Fields of PHP's {@code CurrencyResource}. */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class CurrencyData implements Serializable {
    private Long id;
    private String name;
    private String isoCode;
    private String isoCodeNum;
    private String sign;
    private Byte blank;
    private Byte format;
    private Byte decimals;
    /** The currency's own conversion rate. */
    private Double conversionRate;
    /** The rate set for this site ({@code currency_site.conversion_rate}). */
    private Double conversionRateForSite;
    /** The site's markup ({@code currency_site.markup}). */
    private Integer markup;
    /** How the markup applies ({@code currency_site.markup_type}). */
    private String markupType;
}
