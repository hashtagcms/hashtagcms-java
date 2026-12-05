package org.hashtagcms.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.io.Serializable;
import java.util.List;

@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ThemeData implements Serializable {

    /**
     * Primary Key.
     */
    private long id;

    /** The site the theme belongs to. */
    private Long siteId;
    /**
     * Name of theme.
     */
    private String name;
    /**
     * Alias for the theme.
     */
    private String alias;

    /** Directory that holds the theme's templates and assets. */
    private String directory;

    /** CSS class added to the body element for this theme. */
    private String bodyClass;

    /** Preview image of the theme shown in the admin. */
    private String imgPreview;

    /** HTML the theme adds to the page head. */
    private String headerContent;

    /** HTML the theme adds before the closing body tag. */
    private String footerContent;

    /**
     * This defines the overall layout structure where content will be injected.
     * Contains HOOKS or independent MODULES to be displayed on the page.
     */
    private String skeleton;

    /**
     * List of hooks defined in the theme.
     * This is populated by load-data API and contains modules with their data loaded.
     */
    private List<HookDataWithModule> hooks;

    /**
     * List of independent modules defined in the theme.
     * This again is populated with data by load-data API.
     */
    private List<ModuleData> modules;

}
