package org.hashtagcms.core.model;

import org.hibernate.annotations.SQLRestriction;
import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;

@EqualsAndHashCode(callSuper = true)
@Entity
@SQLRestriction("deleted_at IS NULL") // soft-deleted rows are hidden everywhere, like PHP SoftDeletes
@Table(name = "permissions")
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class Permission extends CrudTimeProp implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long Id;
    private String name;
    private String label;

    @Column(columnDefinition = "TEXT")
    private String description;
}
