package org.hashtagcms.api.dto;

import java.io.Serializable;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** SEO meta values for a category page. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.ALWAYS) // all five keys, nulls included, as the PHP API sends them
public class CategoryMeta implements Serializable {

    /** Canonical URL for the page ({@code <link rel="canonical">}). */
    private String metaCanonical;

    /** Meta description for search engines. */
    private String metaDescription;

    /** Meta keywords for search engines. */
    private String metaKeywords;

    /** Robots directive, e.g. {@code index, follow}. */
    private String metaRobots;

    /** Title used in the {@code <title>} tag and search results. */
    private String metaTitle;
}
