package org.hashtagcms.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.*;
import lombok.experimental.SuperBuilder;

import java.io.Serializable;

// todo - are these default ?
@EqualsAndHashCode(callSuper = true)
@Data
@AllArgsConstructor
@NoArgsConstructor
@SuperBuilder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class SiteTitleData extends SiteData implements Serializable {

    /**
     * The ID of the category associated with this site.
     */
    private long categoryId;
    
    /**
     * The ID of the country context for this site.
     */
    private long countryId;
    
    /**
     * The ID of the language for this site.
     */
    private long langId;
    
    /**
     * The ID of the platform for this site.
     */
    private long platformId;
    
    /**
     * The ID of the theme associated with this site.
     */
    private long themeId;
    
    /**
     * The ID of the currency context for this site.
     */
    private long currencyId;
}
