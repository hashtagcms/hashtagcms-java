package org.hashtagcms.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;
import java.io.Serializable;


@Data
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class SiteData implements Serializable {

    /**
     * Primary Key.
     */
    private long id;

    /**
     * The display name of the site.
     */
    private String name;

    /** The site's default category, as the PHP API sends it (as do the other defaults below). */
    private long categoryId;

    /** The site's default theme. */
    private long themeId;

    /** The site's default platform. */
    private long platformId;

    /** The site's default language. */
    private long langId;

    /** The site's country. */
    private long countryId;

    /** The site's currency. */
    private long currencyId;

    /** Flag (0/1): the site is in maintenance mode. */
    private byte underMaintenance;

    /**
     * The primary domain name associated with the site.
     */
    private String domain;

    /**
     * The web context path for the site.
     * This is the path segment after the domain where the site is deployed.
     */
    private String context;

    /** Path or URL of the site favicon. */
    private String favicon;

    /** Number of languages the site supports (a number in the JSON, as the PHP API sends it). */
    private String langCount;

    /** {@link #langCount} as a number, as the PHP API sends it; null when it is not one. */
    @com.fasterxml.jackson.annotation.JsonGetter("langCount")
    Integer langCountForJson() {
        try {
            return langCount == null ? null : Integer.valueOf(langCount.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * The default title of the site.
     * This is typically displayed in the browser's title bar and search engine results.
     */
    private String title;


}
