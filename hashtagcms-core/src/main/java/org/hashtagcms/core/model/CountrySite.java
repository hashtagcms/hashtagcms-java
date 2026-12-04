package org.hashtagcms.core.model;

import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;

@Entity
@Table(name = "country_site")
@Builder
@Data
@AllArgsConstructor
@NoArgsConstructor
public class CountrySite {
    @EmbeddedId
    private CountrySite.CountrySitePK pk;

    @Embeddable
    @Data
    @NoArgsConstructor
    @EqualsAndHashCode
    public static class CountrySitePK implements Serializable {

        @Column(name = "country_id", insertable = false, updatable = false)
        private long countryId;

        @Column(name = "site_id", insertable = false, updatable = false)
        private long siteId;
    }
}
