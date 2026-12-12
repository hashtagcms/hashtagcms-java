package org.hashtagcms.core.model;

import org.hibernate.annotations.SQLRestriction;
import com.fasterxml.jackson.annotation.JsonBackReference;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;

@EqualsAndHashCode(callSuper = true)
@Entity
@SQLRestriction("deleted_at IS NULL") // soft-deleted rows are hidden everywhere, like PHP SoftDeletes
@Table(name = "page_langs")
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class PageLang extends CrudTimeProp implements Serializable {

    @EqualsAndHashCode
    // Unwrapped into the owner's JSON, so it can never carry a @class type id (Redis cache).
    @JsonTypeInfo(use = JsonTypeInfo.Id.NONE)
    @Embeddable
    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    public static class PageLangId implements Serializable {
        @Column(name = "page_id")
        private Long pageId;

        @Column(name = "lang_id")
        private Long langId;
    }

    @EmbeddedId
    @JsonUnwrapped
    private PageLangId pageLangId;

    @Column(nullable = false, length = 128)
    private String name;

    @Column(nullable = false, length = 128)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "page_content", nullable = false, length = org.hibernate.Length.LONG32)
    private String pageContent;

    @Column(name = "link_relation")
    private String linkRelation;

    @Column(name = "target")
    private String target;

    @Column(name = "active_key", length = 128)
    private String activeKey;

    @Column(name = "meta_title", length = 160)
    private String metaTitle;

    @Column(name = "meta_keywords")
    private String metaKeywords;

    @Column(name = "meta_description")
    private String metaDescription;

    @Column(name = "meta_robots")
    private String metaRobots;

    @Column(name = "meta_canonical")
    private String metaCanonical;

    @ManyToOne(fetch = FetchType.LAZY)
    @MapsId("pageId")
    @JoinColumn(name = "page_id")
    @JsonBackReference
    private Page page;

    @Override
    public PageLangId getPrimaryKey() {
        return pageLangId;
    }

    @Override
    public boolean enableSoftDelete() {
        return false;
    }
}
