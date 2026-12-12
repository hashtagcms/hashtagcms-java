package org.hashtagcms.core.model;

import org.hibernate.annotations.SQLRestriction;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;

@EqualsAndHashCode(callSuper = true)
@Entity
@SQLRestriction("deleted_at IS NULL") // soft-deleted rows are hidden everywhere, like PHP SoftDeletes
@Table(name = "static_module_content_langs")
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class StaticModuleContentLang extends CrudTimeProp implements Serializable {

    @EmbeddedId
    @JsonUnwrapped
    private StaticModuleContentLangPk pk;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)       // a text column read as a string (a @Lob String asks PostgreSQL for a large object and fails)
    private String content;
    private String title;

    @ManyToOne(fetch = FetchType.LAZY)
    @MapsId("staticModuleContentId")
    @JoinColumn(name = "static_module_content_id")
    @com.fasterxml.jackson.annotation.JsonBackReference
    private StaticModuleContent staticModuleContent;

    @Override
    public StaticModuleContentLangPk getPrimaryKey() {
        return pk;
    }

    @Override
    public boolean enableSoftDelete() {
        return false;
    }

    // Unwrapped into the owner's JSON, so it can never carry a @class type id (Redis cache).
    @JsonTypeInfo(use = JsonTypeInfo.Id.NONE)
    @Embeddable
    @Data
    @EqualsAndHashCode
    @AllArgsConstructor
    @NoArgsConstructor
    public static class StaticModuleContentLangPk implements Serializable {
        @Column(name = "static_module_content_id")
        private long staticModuleContentId;

        @Column(name = "lang_id")
        private long langId;
    }

}
