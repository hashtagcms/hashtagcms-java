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
public class HookDataWithModule implements Serializable {

    /**
     * The display name of the hook.
     */
    private String name;

    /**
     * A unique identifier for the hook.
     * This is used in the theme templates to identify where the hook should be rendered.
     */
    private String alias;

    /**
     * The placeholder string for the hook.
     * This is used to identify where the hook should be rendered in templates.
     */
    private String placeholder;

    /**
     * A description of the hook's purpose and location.
     * This helps content editors understand where the hook will appear.
     */
    private String description;

    /**
     * The list of loaded modules attached to this hook.
     */
    private List<ModuleData> modules;

    /** The hook's id, as the PHP API sends it. */
    private Long id;

    /** How the hook lays out its modules: {@code vertical} or {@code horizontal}. */
    private String direction;
}
