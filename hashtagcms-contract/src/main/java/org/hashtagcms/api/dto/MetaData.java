package org.hashtagcms.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class MetaData implements Serializable {

    /**
     * meta-data of requested site.
     */
    private SiteData site;

    /**
     * meta-data of requested category.
     */
    private CategoryData category;

    /**
     * meta-data of requested lang.
     */
    private LangData lang;

    /**
     * theme containing theme meta info, page skeleton,
     * data divided into a structure of hooks and modules.
     */
    private ThemeData theme;

    /**
     * meta-data of requested platform.
     */
    private PlatformData platform;

    /** The page shown, from the module flagged {@code is_seo_module}; id -1 when none (PHP {@code meta.page}). */
    private PageInfo page;

    /** Site properties for the requested platform as key/value pairs. */
    private List<KeyValuePair> props;

    /**
     * The page's canonical URL (PHP {@code meta.canonicalUrl}): the default language and platform left out, any other
     * keeping both; a canonical URL set on the category or page in the admin wins.
     */
    private String canonicalUrl;

    /** hreflang links: one per language of the site plus {@code x-default}; empty for a one-language site. */
    private List<AlternateLink> alternates;

}
