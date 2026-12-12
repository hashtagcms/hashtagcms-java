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
@Table(name = "module_prop_langs")
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class ModulePropLang extends CrudTimeProp implements Serializable {

    @EqualsAndHashCode
    // Unwrapped into the owner's JSON, so it can never carry a @class type id (Redis cache).
    @JsonTypeInfo(use = JsonTypeInfo.Id.NONE)
    @Embeddable
    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    public static class ModulePropLangId implements Serializable {
        @Column(name = "module_prop_id")
        private Long modulePropId;

        @Column(name = "lang_id")
        private Long langId;
    }

    @EmbeddedId
    @JsonUnwrapped
    private ModulePropLangId modulePropLangId;

    @Column(nullable = false, length = 500)
    private String value;

    @ManyToOne(fetch = FetchType.LAZY)
    @MapsId("modulePropId")
    @JoinColumn(name = "module_prop_id")
    @JsonBackReference
    private ModuleProp moduleProp;

    @Override
    public ModulePropLangId getPrimaryKey() {
        return modulePropLangId;
    }

    @Override
    public boolean enableSoftDelete() {
        return false;
    }
}
