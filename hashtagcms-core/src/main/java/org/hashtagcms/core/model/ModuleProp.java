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
@Table(name = "module_props")
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class ModuleProp extends CrudTimeProp implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;

    @Column(name = "site_id")
    private Long siteId;

    @Column(name = "platform_id")
    private Long platformId;

    @Column(name = "module_id")
    private Long moduleId;

    private String name;

    @Column(name = "`group`")
    private String group;

    @OneToMany(mappedBy = "moduleProp")
    @JsonManagedReference
    private List<ModulePropLang> langs;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "module_id", insertable = false, updatable = false)
    private Module module;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "platform_id", insertable = false, updatable = false)
    private Platform platform;

    @Transient
    private String value;

    public String getValue() {
        if (value != null) {
            return value;
        }
        if (langs != null && !langs.isEmpty()) {
            return langs.get(0).getValue();
        }
        return null;
    }

    public void setValue(String value) {
        this.value = value;
    }

    /** A property with its value in one language, not attached to the session (see ModulePropsRepository). */
    public ModuleProp(long id, Long siteId, Long platformId, Long moduleId, String name, String group, String value) {
        this.id = id;
        this.siteId = siteId;
        this.platformId = platformId;
        this.moduleId = moduleId;
        this.name = name;
        this.group = group;
        this.value = value;
    }
}

