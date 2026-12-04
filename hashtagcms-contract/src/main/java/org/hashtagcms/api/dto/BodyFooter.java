package org.hashtagcms.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

import lombok.experimental.SuperBuilder;

import java.util.List;

/** Footer section of the page body. */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class BodyFooter implements Serializable {

    /** Ordered HTML snippets. */
    private List<HtmlContent> footerContent;
}
