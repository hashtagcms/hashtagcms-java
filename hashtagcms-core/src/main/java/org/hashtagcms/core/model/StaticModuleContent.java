package org.hashtagcms.core.model;

import org.hibernate.annotations.SQLRestriction;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.*;

import java.io.Serializable;

@EqualsAndHashCode(callSuper = true)
@Entity
@SQLRestriction("deleted_at IS NULL") // soft-deleted rows are hidden everywhere, like PHP SoftDeletes
@Table(name = "static_module_contents")
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class StaticModuleContent extends CrudTimeProp implements Serializable {

    @Id
    @jakarta.persistence.GeneratedValue(strategy = jakarta.persistence.GenerationType.IDENTITY)
    private Long id;

    private String alias;
    private Long insertBy;
    private Long siteId;
    private Long updateBy;

    @OneToMany(mappedBy = "staticModuleContent")
    @com.fasterxml.jackson.annotation.JsonManagedReference
    private java.util.List<StaticModuleContentLang> langs;
}
