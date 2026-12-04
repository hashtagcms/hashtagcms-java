package org.hashtagcms.core.model;

import com.fasterxml.jackson.annotation.JsonManagedReference;
import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;
import java.util.List;

@EqualsAndHashCode(callSuper = true)
@Entity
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
    private Zone zone;

    @ManyToOne
    @JoinColumn(name = "currency_id")
    private Currency currency;

    @ManyToMany
    @JoinTable(
            name = "country_site",
            joinColumns = @JoinColumn(name = "country_id"),
            inverseJoinColumns = @JoinColumn(name = "site_id")
    )
    private List<Site> sites;

}
