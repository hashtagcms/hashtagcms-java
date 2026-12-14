package org.hashtagcms.core.model;

import org.hibernate.annotations.SQLRestriction;
import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;

@EqualsAndHashCode(callSuper = true)
@Entity
@SQLRestriction("deleted_at IS NULL") // soft-deleted rows are hidden everywhere, like PHP SoftDeletes
@Table(name = "cms_modules")
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class CMSModules extends CrudTimeProp implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String name;
    private String controllerName;
    private String subTitle;
    private String displayName;
    private Long parentId;
    private String iconCss;
    private String listViewName;
    private String editViewName;
    private Long position;

    /** Package the module belongs to, e.g. {@code hashtagcms-pro} (PHP {@code cms_modules.package}). */
    @Column(name = "package")
    private String packageName;

    /** The left menu's section heading for a top-level row, e.g. {@code HashtagCMS}; null = no heading (shown as before). */
    @Column(name = "menu_group")
    private String menuGroup;
}
