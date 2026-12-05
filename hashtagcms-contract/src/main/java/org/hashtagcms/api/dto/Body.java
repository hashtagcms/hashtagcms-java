package org.hashtagcms.api.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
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
    @com.fasterxml.jackson.annotation.JsonProperty("content") // the PHP API's name
    @JsonAlias("bodyContent") // the Java API's name before 1.0
    private BodyContent bodyContent;

    /** Footer HTML snippets added before the closing body tag. */
    @com.fasterxml.jackson.annotation.JsonProperty("footer") // the PHP API's name
    @JsonAlias("bodyFooter") // the Java API's name before 1.0
    private BodyFooter bodyFooter;
}
