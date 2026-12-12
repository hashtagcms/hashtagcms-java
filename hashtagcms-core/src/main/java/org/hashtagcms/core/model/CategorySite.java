package org.hashtagcms.core.model;

import org.hibernate.annotations.SQLRestriction;
import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;

@EqualsAndHashCode(callSuper = true)
@Entity
@SQLRestriction("deleted_at IS NULL") // soft-deleted rows are hidden everywhere, like PHP SoftDeletes
@Table(name = "category_site")
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class CategorySite extends CrudTimeProp implements Serializable {

    @Embeddable
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @EqualsAndHashCode
    public static class CategorySitePk implements Serializable {
        @Column(name = "category_id")
        private long categoryId;

        @Column(name = "platform_id")
        private long platformId;

        @Column(name = "site_id")
        private long siteId;
    }

    @EmbeddedId
    private CategorySitePk pk;

    @Column(name = "theme_id")
    private Long themeId;

    private String icon;
    private String iconCss;

    @Column(name = "header_content", columnDefinition = "text")
    private String headerContent;

    @Column(name = "footer_content", columnDefinition = "text")
    private String footerContent;

    @Column(name = "exclude_in_listing")
    private Integer excludeInListing;

    private Integer position;

    @Column(name = "cache_category")
    private String cacheCategory;

    @Override
    public CategorySitePk getPrimaryKey() {
        return pk;
    }

    @Override
    public boolean enableSoftDelete() {
        return true;
    }
}
