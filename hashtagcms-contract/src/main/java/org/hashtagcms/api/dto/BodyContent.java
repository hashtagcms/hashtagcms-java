package org.hashtagcms.api.dto;

import java.io.Serializable;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

/** Main content of the page body. */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class BodyContent implements Serializable {

    /** Theme skeleton HTML with hook placeholders (e.g. {@code %{cms.hook.ALIAS}%}) replaced by module output. */
    private String skeleton;

}
