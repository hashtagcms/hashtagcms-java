package org.hashtagcms.core.model;


import org.hibernate.annotations.SQLRestriction;
import com.fasterxml.jackson.annotation.JsonManagedReference;
import org.hashtagcms.core.config.HasOne;
import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;
import java.util.List;
import java.util.Set;

@EqualsAndHashCode(callSuper = true)
@Entity
@SQLRestriction("deleted_at IS NULL") // soft-deleted rows are hidden everywhere, like PHP SoftDeletes
@Table(name = "sites")
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class Site extends CrudTimeProp implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;
    private Long categoryId;
    private Long themeId;
    private Long platformId;
    private Long langId;
    private Long countryId;
    private Long currencyId;
    private Byte underMaintenance;
    private String domain;
    private String context;
    private String favicon;
    private int langCount;

    @Transient
    @HasOne(mappedBy = "langs", linkedId = "lang_id", linkedIValue = "1")
    private SiteLang lang;

    @OneToMany(mappedBy = "site")
    @JsonManagedReference("siteLang-site")
    private List<SiteLang> langs;

    @Override
    public Long getPrimaryKey() {
        return id;
    }

    @Override
    public boolean enableSoftDelete() {
        return false;
    }

    @ManyToMany
    @JoinTable(
            name = "platform_site",
            joinColumns = @JoinColumn(name = "site_id"),
            inverseJoinColumns = @JoinColumn(name = "platform_id")
    )
    private Set<Platform> platform;

}
