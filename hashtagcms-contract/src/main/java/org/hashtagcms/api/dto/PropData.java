package org.hashtagcms.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Data
@AllArgsConstructor
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class PropData implements Serializable {

    /**
     * The name of the property.
     */
    private String name;

    /**
     * The value associated with the property.
     */
    private String value;

    /** Group the property belongs to, used to organize site properties. */
    private String groupName;

}
