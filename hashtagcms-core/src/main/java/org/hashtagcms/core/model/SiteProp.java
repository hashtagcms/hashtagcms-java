package org.hashtagcms.core.model;

import org.hibernate.annotations.SQLRestriction;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;

@EqualsAndHashCode(callSuper = true)
@Entity
@SQLRestriction("deleted_at IS NULL") // soft-deleted rows are hidden everywhere, like PHP SoftDeletes
@Table(name = "site_props")
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class SiteProp extends CrudTimeProp implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY) // the database assigns the id (MySQL AUTO_INCREMENT, PostgreSQL IDENTITY)
    private long id;

    @Column(name = "group_name")
    private String groupName;

    @Column(name = "is_public")
    private byte isPublic;

    private String name;

    @Column(name = "site_id")
    private Long siteId;

    @Column(name = "platform_id")
    private Long platformId;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)       // a text column read as a string (a @Lob String asks PostgreSQL for a large object and fails)
    private String value;


}
