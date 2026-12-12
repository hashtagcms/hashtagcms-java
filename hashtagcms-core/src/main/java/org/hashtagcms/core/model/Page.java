package org.hashtagcms.core.model;

import org.hibernate.annotations.SQLRestriction;
import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;
import java.util.Date;

@EqualsAndHashCode(callSuper = true)
@Entity
@SQLRestriction("deleted_at IS NULL") // soft-deleted rows are hidden everywhere, like PHP SoftDeletes
@Table(name = "pages")
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class Page extends CrudTimeProp implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "parent_id")
    private Long parentId;

    @Column(name = "site_id", nullable = false)
    private Long siteId;

    @Column(name = "microsite_id")
    private Long micrositeId;

    @Column(name = "platform_id")
    private Long platformId;

    @Column(name = "category_id")
    private Long categoryId;

    @Column(name = "alias", length = 60)
    private String alias;

    @Column(name = "exclude_in_listing")
    private Integer excludeInListing;

    @Column(name = "content_type", nullable = false)
    private String contentType;

    @Column(name = "position")
    private Integer position;

    @Column(name = "link_rewrite", nullable = false)
    private String linkRewrite;

    @Column(name = "link_navigation")
    private String linkNavigation;

    @Column(name = "menu_placement", length = 100)
    private String menuPlacement;

    @Column(name = "header_content", columnDefinition = "TEXT")
    private String headerContent;

    @Column(name = "footer_content", columnDefinition = "TEXT")
    private String footerContent;

    @Column(name = "insert_by")
    private Long insertBy;

    @Column(name = "update_by")
    private Long updateBy;

    @Column(name = "enable_comments")
    private Integer enableComments;

    @Column(name = "required_login")
    private Integer requiredLogin;

    @Column(name = "publish_status")
    private Integer publishStatus;

    @Column(name = "read_count")
    private Long readCount;

    @Column(name = "publish_at")
    @Temporal(TemporalType.TIMESTAMP)
    private Date publishAt;

    @Column(name = "expire_at")
    @Temporal(TemporalType.TIMESTAMP)
    private Date expireAt;

    @Column(name = "attachment")
    private String attachment;

    @Column(name = "img", length = 500)
    private String img;

    @Column(name = "author")
    private String author;

    @Column(name = "content_source")
    private String contentSource;

    @OneToMany(mappedBy = "page")
    @com.fasterxml.jackson.annotation.JsonManagedReference
    private java.util.List<PageLang> langs;
}
