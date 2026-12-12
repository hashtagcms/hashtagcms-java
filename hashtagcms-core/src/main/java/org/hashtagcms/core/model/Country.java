package org.hashtagcms.core.model;

import org.hibernate.annotations.SQLRestriction;
import com.fasterxml.jackson.annotation.JsonManagedReference;
import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;
import java.util.List;

@EqualsAndHashCode(callSuper = true)
@Entity
@SQLRestriction("deleted_at IS NULL") // soft-deleted rows are hidden everywhere, like PHP SoftDeletes
@Table(name = "countries")
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class Country extends CrudTimeProp implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String isoCode;
    private Integer callPrefix;
    private Byte containsStates;
    private Byte needIdentificationNumber;
    private Byte needZipCode;
    private String zipCodeFormat;
    private Byte displayTaxLabel;

    @OneToMany(mappedBy = "country")
    @JsonManagedReference
    private List<CountryLang> langs;

    @ManyToOne
    @JoinColumn(name = "zone_id", nullable = false)
    @org.hibernate.annotations.NotFound(action = org.hibernate.annotations.NotFoundAction.IGNORE) // soft-deleted: null, not an error
    private Zone zone;

    @ManyToOne
    @JoinColumn(name = "currency_id")
    @org.hibernate.annotations.NotFound(action = org.hibernate.annotations.NotFoundAction.IGNORE) // soft-deleted: null, not an error
    private Currency currency;

    @ManyToMany
    @JoinTable(
            name = "country_site",
            joinColumns = @JoinColumn(name = "country_id"),
            inverseJoinColumns = @JoinColumn(name = "site_id")
    )
    private List<Site> sites;

}
