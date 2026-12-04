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

    /** Number of languages the site supports. */
    private String langCount;

    /**
     * The default title of the site.
     * This is typically displayed in the browser's title bar and search engine results.
     */
    private String title;


}
