package hashtag.cms.core.model;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import com.fasterxml.jackson.annotation.JsonBackReference;
import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;

@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "themes")
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class Theme extends CrudTimeProp implements Serializable {

    @Id
    private long id;

    private String alias;

    @Column(name = "body_class")
    private String bodyClass;

    private String directory;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)       // a text column read as a string (a @Lob String asks PostgreSQL for a large object and fails)
    @Column(name = "footer_content", columnDefinition = "longtext")
    private String footerContent;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)       // a text column read as a string (a @Lob String asks PostgreSQL for a large object and fails)
    @Column(name = "header_content", columnDefinition = "longtext")
    private String headerContent;

    @Column(name = "img_preview")
    private String imgPreview;

    private String name;

    @Column(name = "site_id")
    private Long siteId;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)       // a text column read as a string (a @Lob String asks PostgreSQL for a large object and fails)
    @Column(columnDefinition = "longtext")
    private String skeleton;

    @ManyToOne
    @MapsId("siteId")
    @JoinColumn(name = "site_id")
    @JsonBackReference
    private Site site;


}
