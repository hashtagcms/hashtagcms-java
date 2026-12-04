package org.hashtagcms.core.model;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.*;

import java.io.Serializable;

@EqualsAndHashCode(callSuper = true)
@Entity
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
