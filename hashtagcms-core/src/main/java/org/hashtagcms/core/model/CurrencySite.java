package org.hashtagcms.core.model;

import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;
import java.math.BigDecimal;

@Entity
@Table(name = "currency_site")
@Builder
@Data
@AllArgsConstructor
@NoArgsConstructor
public class CurrencySite implements Serializable {
    @EmbeddedId
    private CurrencySitePK pk;
    private BigDecimal conversionRate;
    private int markup;
    private String markupType;

    @OneToOne
    @JoinColumn(name = "currency_id", insertable = false, updatable = false)
    @org.hibernate.annotations.NotFound(action = org.hibernate.annotations.NotFoundAction.IGNORE) // soft-deleted: null, not an error
    private Currency currency;

    @Embeddable
    @Data
    @NoArgsConstructor
    @EqualsAndHashCode
    public static class CurrencySitePK implements Serializable {

        @Column(name = "currency_id", insertable = false, updatable = false)
        private long currencyId;

        @Column(name = "site_id", insertable = false, updatable = false)
        private long siteId;
    }
}
