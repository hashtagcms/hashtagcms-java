package org.hashtagcms.core.model;

import org.hibernate.annotations.SQLRestriction;
import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;

@EqualsAndHashCode(callSuper = true)
@Entity
@SQLRestriction("deleted_at IS NULL") // soft-deleted rows are hidden everywhere, like PHP SoftDeletes
@Table(name = "module_site")
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class ModuleSite extends CrudTimeProp implements Serializable {

    @Embeddable
    @Data
    @EqualsAndHashCode
    public static class ModuleSitePk {
        @Column
        private long siteId;

        @Column
        private long platformId;

        @Column
        private long categoryId;

        @Column
        private long hookId;

        @Column
        private long moduleId;
    }

    @EmbeddedId
    private ModuleSitePk moduleSitePk;

    @Column
    private Long approvedBy;

    @Column
    private Long insertBy;

    @Column
    private Long micrositeId;
    private int position;

    private byte publishStatus;

    private Long updateBy;
}
