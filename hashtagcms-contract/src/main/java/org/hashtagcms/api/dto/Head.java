package org.hashtagcms.api.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

/** Head section of the rendered page. */
@AllArgsConstructor
@Builder
@Data
@NoArgsConstructor
public class Head implements Serializable {

    /** Ordered HTML snippets for the head. */
    private List<HtmlContent> headerContent;

    /** Page title for the {@code <title>} tag. */
    private String title;

    /** SEO meta values for the page. */
    private CategoryMeta meta;

    /** Link element for the page head. */
    private Links links;
}
