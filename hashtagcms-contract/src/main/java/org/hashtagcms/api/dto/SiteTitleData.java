package org.hashtagcms.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.*;
import lombok.experimental.SuperBuilder;

import java.io.Serializable;

// todo - are these default ?
@EqualsAndHashCode(callSuper = true)
@Data
@NoArgsConstructor
@SuperBuilder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class SiteTitleData extends SiteData implements Serializable {
    // The site's defaults (categoryId, countryId, langId, platformId, themeId, currencyId) are in SiteData, as the
    // PHP API sends them in the page's site too.
}
