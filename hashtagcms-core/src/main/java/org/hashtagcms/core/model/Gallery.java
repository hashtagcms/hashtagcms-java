package org.hashtagcms.core.model;

import org.hibernate.annotations.SQLRestriction;
import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;

@EqualsAndHashCode(callSuper = true)
@Entity
@SQLRestriction("deleted_at IS NULL") // soft-deleted rows are hidden everywhere, like PHP SoftDeletes
@Table(name = "galleries")
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class Gallery extends CrudTimeProp implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "site_id", nullable = false)
    private Long siteId;

    @Column(nullable = false)
    private String path;

    @Column(name = "media_type", nullable = false, length = 50)
    private String mediaType;

    @Column(name = "group_name", length = 50)
    private String groupName;

    @Column(name = "media_key", length = 50)
    private String mediaKey;

    private Integer position;
}
