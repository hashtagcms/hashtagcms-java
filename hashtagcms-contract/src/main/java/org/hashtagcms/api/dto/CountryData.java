package org.hashtagcms.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/** A country of the site, named in the requested language. Fields of PHP's {@code CountryResource}. */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class CountryData implements Serializable {
    private Long id;
    /** The country's name in the requested language ({@code country_langs.name}). */
    private String name;
    private Long zoneId;
    private Long currencyId;
    private String isoCode;
    private Integer callPrefix;
    private Byte containsStates;
    private Byte needIdentificationNumber;
    private Byte needZipCode;
    private String zipCodeFormat;
    private Byte displayTaxLabel;
}
