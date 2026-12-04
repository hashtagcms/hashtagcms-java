package org.hashtagcms.api.dto;

import java.io.Serializable;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** An ordered HTML snippet injected into the head or footer. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class HtmlContent implements Serializable {

    /** Position of this snippet relative to the others; lower comes first. */
    private Integer order;

    /** Raw HTML of the snippet. */
    private String html;

}
