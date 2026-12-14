package org.hashtagcms.core.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CMSModuleDTO {
    private Long id;
    private String name;
    private String controller_name;
    private String sub_title;
    private String display_name;
    private Long parent_id;
    private String icon_css;
    private String pkg; // 'package' is a reserved keyword
    private String list_view_name;
    private String edit_view_name;
    private Long position;
    private Date created_at;
    private Date updated_at;
    private Date deleted_at;
    /** Left menu section heading (cms_modules.menu_group), e.g. "HashtagCMS"; null = none. */
    private String menu_group;

    // For nested hierarchy
    private List<CMSModuleDTO> child = new ArrayList<>();

    // Simple constructor used for JPQL query projection
    public CMSModuleDTO(Long id, String name, String controllerName, String subTitle,
                        String displayName, Long parentId, String iconCss,
                        String listViewName, String editViewName, Long position,
                        Date createdAt, Date updatedAt, Date deletedAt) {
        this(id, name, controllerName, subTitle, displayName, parentId, iconCss, listViewName, editViewName, position,
                createdAt, updatedAt, deletedAt, null);
    }

    /** As above, with the menu section heading. */
    public CMSModuleDTO(Long id, String name, String controllerName, String subTitle,
                        String displayName, Long parentId, String iconCss,
                        String listViewName, String editViewName, Long position,
                        Date createdAt, Date updatedAt, Date deletedAt, String menuGroup) {
        this.id = id;
        this.name = name;
        this.controller_name = controllerName;
        this.sub_title = subTitle;
        this.display_name = displayName;
        this.parent_id = parentId;
        this.icon_css = iconCss;
        this.list_view_name = listViewName;
        this.edit_view_name = editViewName;
        this.position = position;
        this.created_at = createdAt;
        this.updated_at = updatedAt;
        this.deleted_at = deletedAt;
        this.menu_group = menuGroup;
    }
}
