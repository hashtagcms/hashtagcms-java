package org.hashtagcms.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.io.Serializable;

@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class PlatformData implements Serializable {

    /** 
     * Unique identifier for the platform.
     * This is the primary key used to reference the platform in the system.
     */
    private long id;

    /** 
     * Display name of the platform (e.g., "Web", "Mobile", "API").
     * This is the human-readable name used in the UI and reports.
     */
    private String name;

    /** 
     * URL-friendly version of the platform name.
     * This is used in routes and API endpoints to identify the platform.
     * Should be lowercase with hyphens instead of spaces (e.g., "mobile-app").
     */
    private String linkRewrite;
}
