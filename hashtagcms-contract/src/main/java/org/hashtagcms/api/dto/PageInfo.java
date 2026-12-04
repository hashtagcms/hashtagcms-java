package org.hashtagcms.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * The page (blog post, story, etc.) shown on a category page, taken from the module flagged
 * {@code is_seo_module} (PHP {@code meta.page}). {@code id} is -1 when no SEO module returned data.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class PageInfo implements Serializable {

    /** Id of the page, or -1 when there is no SEO module data. */
    private Long id;

    /** URL slug of the page. */
    private String linkRewrite;

    /** Key used to mark the page's menu entry as active. */
    private String activeKey;

    /** Name of the page. */
    private String name;
}
