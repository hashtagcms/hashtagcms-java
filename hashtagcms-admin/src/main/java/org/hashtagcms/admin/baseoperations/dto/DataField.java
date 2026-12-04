package org.hashtagcms.admin.baseoperations.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Rich field descriptor for admin listing table headers and queries.
 * Mirrors PHP HashtagCMS array-based $dataFields descriptors, e.g.:
 * <pre>
 * ['label' => 'image', 'key' => 'path', 'isImage' => true, 'width' => '50']
 * ['label' => 'Tags', 'key' => 'tag.name', 'showAllScopes' => true]
 * </pre>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class DataField implements Serializable {

    private String label;
    private String key;

    @JsonProperty("isImage")
    private Boolean isImage;

    private String width;
    private String height;

    @JsonProperty("showAllScopes")
    private Boolean showAllScopes;

    /**
     * Create from plain column string or "key as label" alias string.
     */
    public static DataField of(String field) {
        if (field != null && field.contains(" as ")) {
            String[] parts = field.split(" as ", 2);
            return DataField.builder()
                    .key(parts[0].trim())
                    .label(parts[1].trim())
                    .build();
        }
        return DataField.builder()
                .key(field)
                .label(field)
                .build();
    }

    /**
     * Create from explicit label and key.
     */
    public static DataField of(String label, String key) {
        return DataField.builder()
                .label(label)
                .key(key)
                .build();
    }

    /**
     * Create an image thumbnail field descriptor.
     */
    public static DataField image(String label, String key) {
        return DataField.builder()
                .label(label)
                .key(key)
                .isImage(true)
                .build();
    }

    /**
     * Create an image thumbnail field descriptor with explicit width.
     */
    public static DataField image(String label, String key, String width) {
        return DataField.builder()
                .label(label)
                .key(key)
                .isImage(true)
                .width(width)
                .build();
    }

    /**
     * Create a relation scope field descriptor that joins all collection values with commas.
     */
    public static DataField scope(String label, String key) {
        return DataField.builder()
                .label(label)
                .key(key)
                .showAllScopes(true)
                .build();
    }

    /**
     * Convert this descriptor to a Map representation compatible with Vue data-headers.
     */
    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        if (label != null) map.put("label", label);
        if (key != null) map.put("key", key);
        if (isImage != null) map.put("isImage", isImage);
        if (width != null) map.put("width", width);
        if (height != null) map.put("height", height);
        if (showAllScopes != null) map.put("showAllScopes", showAllScopes);
        return map;
    }
}
