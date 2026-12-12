package org.hashtagcms.core.model;

import org.hibernate.annotations.SQLRestriction;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import com.fasterxml.jackson.annotation.JsonBackReference;
import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;

@EqualsAndHashCode(callSuper = true)
@Entity
@SQLRestriction("deleted_at IS NULL") // soft-deleted rows are hidden everywhere, like PHP SoftDeletes
@Table(name = "themes")
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class Theme extends CrudTimeProp implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY) // the database assigns the id (MySQL AUTO_INCREMENT, PostgreSQL IDENTITY)
    private long id;

    private String alias;

    @Column(name = "body_class")
    private String bodyClass;

    private String directory;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)       // a text column read as a string (a @Lob String asks PostgreSQL for a large object and fails)
    @Column(name = "footer_content", length = org.hibernate.Length.LONG32)
    private String footerContent;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)       // a text column read as a string (a @Lob String asks PostgreSQL for a large object and fails)
    @Column(name = "header_content", length = org.hibernate.Length.LONG32)
    private String headerContent;

    @Column(name = "img_preview")
    private String imgPreview;

    private String name;

    @Column(name = "site_id")
    private Long siteId;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)       // a text column read as a string (a @Lob String asks PostgreSQL for a large object and fails)
    @Column(length = org.hibernate.Length.LONG32)
    private String skeleton;

    @ManyToOne
    @MapsId("siteId")
    @JoinColumn(name = "site_id")
    @JsonBackReference
    @org.hibernate.annotations.NotFound(action = org.hibernate.annotations.NotFoundAction.IGNORE) // soft-deleted: null, not an error
    private Site site;


}
