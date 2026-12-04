package org.hashtagcms.api.dto;

import java.io.Serializable;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** A link element for the page head. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class Links implements Serializable {

    /** Value of the {@code rel} attribute, e.g. {@code canonical}. */
    private String rel;

    /** Target URL of the link. */
    private String href;
}
