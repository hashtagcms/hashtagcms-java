package org.hashtagcms.api.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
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

    /** Link elements for the page head (favicon and the like). */
    @JsonFormat(with = JsonFormat.Feature.ACCEPT_SINGLE_VALUE_AS_ARRAY) // the PHP API sends a list
    private List<Links> links;
}
