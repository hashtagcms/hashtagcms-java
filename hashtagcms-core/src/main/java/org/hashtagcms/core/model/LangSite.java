package org.hashtagcms.core.model;

import org.hibernate.annotations.SQLRestriction;
import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;

@EqualsAndHashCode(callSuper = true)
@Entity
@SQLRestriction("deleted_at IS NULL") // soft-deleted rows are hidden everywhere, like PHP SoftDeletes
@Table(name = "lang_site")
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class LangSite extends CrudTimeProp implements Serializable {

    @Embeddable
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @EqualsAndHashCode
    public static class LangSitePk implements Serializable {
        @Column(name = "lang_id")
        private long langId;

        @Column(name = "site_id")
        private long siteId;
    }

    @EmbeddedId
    private LangSitePk pk;

    private Integer position;

    @Override
    public LangSitePk getPrimaryKey() {
        return pk;
    }

    @Override
    public boolean enableSoftDelete() {
        return true;
    }
}
