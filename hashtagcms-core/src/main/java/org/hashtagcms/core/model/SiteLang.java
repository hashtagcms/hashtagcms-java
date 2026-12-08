package org.hashtagcms.core.model;

import com.fasterxml.jackson.annotation.JsonBackReference;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;

@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "site_langs")
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class SiteLang extends CrudTimeProp implements Serializable {

    @EqualsAndHashCode
    // Unwrapped into the owner's JSON, so it can never carry a @class type id (Redis cache).
    @JsonTypeInfo(use = JsonTypeInfo.Id.NONE)
    @Embeddable
    @Data
    public static class SiteLangId implements Serializable {
        private Long siteId;
        private Long langId;
    }

    @EmbeddedId
    @JsonUnwrapped
    private SiteLangId siteLangId;

    @ManyToOne
    @MapsId("langId")
    @JoinColumn(name = "lang_id")
    @JsonBackReference("siteLang-lang")
    private Lang lang;

    @ManyToOne
    @MapsId("siteId")
    @JoinColumn(name = "site_id")
    @JsonBackReference("siteLang-site")
    private Site site;

    private String title;

    @Override
    public SiteLangId getPrimaryKey() {
        return siteLangId;
    }


    @Override
    public boolean enableSoftDelete() {
        return false;
    }
}
