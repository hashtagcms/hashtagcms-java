package org.hashtagcms.core.model;

import org.hibernate.annotations.SQLRestriction;
import com.fasterxml.jackson.annotation.JsonManagedReference;
import org.hashtagcms.core.config.HasOne;
import lombok.*;
import jakarta.persistence.*;

import java.io.Serializable;
import java.util.List;

@EqualsAndHashCode(callSuper = true)
@Entity
@SQLRestriction("deleted_at IS NULL") // soft-deleted rows are hidden everywhere, like PHP SoftDeletes
@Table(name = "categories")
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class Category extends CrudTimeProp implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "controller_name")
    private String controllerName;

    @Column(name = "has_some_special_module")
    private byte hasSomeSpecialModule;

    @Column(name = "has_wap")
    private byte hasWap;

    @Column(name = "insert_by")
    private Long insertBy;

    @Column(name = "is_new")
    private byte isNew;

    @Column(name = "is_root_category")
    private byte isRootCategory;

    @Column(name = "is_site_default")
    private byte isSiteDefault;

    @Column(name = "link_navigation")
    private String linkNavigation;

    @Column(name = "link_rewrite")
    private String linkRewrite;

    @Column(name = "link_rewrite_pattern")
    private String linkRewritePattern;

    @Column(name = "parent_id")
    private Long parentId;

    @Column(name = "publish_status")
    private byte publishStatus;

    @Column(name = "read_count")
    private Long readCount;

    @Column(name = "required_login")
    private byte requiredLogin;

    @Column(name = "site_id")
    private Long siteId;

    @Column(name = "special_module_alias")
    private String specialModuleAlias;

    @Column(name = "update_by")
    private Long updateBy;

    @Column(name = "wap_url")
    private String wapUrl;

    /** Start showing the category (PHP {@code publish_at}); null shows it straight away. */
    @Column(name = "publish_at")
    @Temporal(TemporalType.TIMESTAMP)
    private java.util.Date publishAt;

    /** Stop showing the category (PHP {@code expire_at}); null never expires. */
    @Column(name = "expire_at")
    @Temporal(TemporalType.TIMESTAMP)
    private java.util.Date expireAt;

    @Transient
    @HasOne(mappedBy = "langs", linkedId = "lang_id", linkedIValue = "1")
    private CategoryLang lang;

    public CategoryLang getLang() {
        if (this.lang != null) {
            return this.lang;
        }
        if (this.langs != null && !this.langs.isEmpty()) {
            return this.langs.get(0);
        }
        return null;
    }

    /** Per-language rows (category_langs). Enables save-with-lang + eager lang resolution. */
    @OneToMany(mappedBy = "category")
    @JsonManagedReference
    private List<CategoryLang> langs;
}
