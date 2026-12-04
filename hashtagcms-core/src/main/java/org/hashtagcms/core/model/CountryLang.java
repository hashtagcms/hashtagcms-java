package org.hashtagcms.core.model;

import com.fasterxml.jackson.annotation.JsonBackReference;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import org.hashtagcms.core.model.BaseEntity;
import org.hashtagcms.core.model.CrudTimeProp;
import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;

@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "country_langs")
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class CountryLang extends CrudTimeProp implements Serializable {

    @EqualsAndHashCode
    @Embeddable
    @Data
    public static class CountryLangId implements Serializable {

        private Long countryId;
        private Long langId;
    }

    @EmbeddedId
    @JsonUnwrapped
    private CountryLangId countryLangId;

    private String name;

    @ManyToOne
    @MapsId("countryId")
    @JoinColumn(name = "country_id")
    @JsonBackReference
    Country country;

    @Override
    public CountryLangId getPrimaryKey() {
        return countryLangId;
    }

    @Override
    public boolean enableSoftDelete() {
        return false;
    }


}
