package org.hashtagcms.core.model;

import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;

@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "module_types")
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class ModuleType extends CrudTimeProp implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 60)
    private String name;

    @Column(length = 100)
    private String label;

    @Column(length = 60)
    private String icon;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "field_hint", length = 200)
    private String fieldHint;

    @Column(length = 200)
    private String placeholder;

    @Column(name = "publish_status", nullable = false)
    private Integer publishStatus;
}
