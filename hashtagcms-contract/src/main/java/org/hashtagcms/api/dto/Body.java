package org.hashtagcms.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.io.Serializable;

/** Body section of the rendered page. */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class Body implements Serializable {

    /** Main page content rendered from the theme skeleton. */
    private BodyContent bodyContent;

    /** Footer HTML snippets added before the closing body tag. */
    private BodyFooter bodyFooter;
}
