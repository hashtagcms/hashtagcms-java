package org.hashtagcms.api.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;


/**
 * This is used to capture Request Params in load-data and site-config API.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LoadDataRequest implements Serializable {

    /**
     * Site context
     */
    @NotBlank(message = "Site is mandatory")
    private String site;

    /**
     * Platform link rewrite.
     */
    @NotBlank(message = "Platform is mandatory")
    private String platform;

    /**
     * Language ISO code.
     */
    @NotBlank(message = "Language is mandatory")
    private String lang;

    /**
     * The category (page e.g. home, menu etc.) of content to be loaded.
     *
     */
    @NotBlank(message = "Category is mandatory")
    private String category;

    /**
     * The store id for which to load menu.
     */
    @NotBlank(message = "Store ID is mandatory")
    private String storeId;

}
