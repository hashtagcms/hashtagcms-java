package org.hashtagcms.api.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class KeyValuePair implements Serializable {

    private String name;

    private String value;

    /** The site property's group, as the PHP API sends it. */
    private String groupName;

    public KeyValuePair(String name, String value) {
        this(name, value, null);
    }
}
