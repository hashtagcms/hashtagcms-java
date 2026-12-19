package org.hashtagcms.core.model;

import org.hashtagcms.core.model.type.FlagType;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.annotations.Type;
import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;
import java.util.Date;

@EqualsAndHashCode(callSuper = true)
@Entity
@SQLRestriction("deleted_at IS NULL") // soft-deleted rows are hidden everywhere, like PHP SoftDeletes
@Table(name = "festivals")
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class Festival extends CrudTimeProp implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "site_id", nullable = false)
    private Long siteId;

    @Column(nullable = false)
    private String name;

    private String image;

    @Column(name = "body_css")
    private String bodyCss;

    private String lottie;

    @Column(length = 50)
    private String width;

    @Column(length = 50)
    private String height;

    @Column(length = 50)
    private String background;

    private Integer speed;

    @Column(name = "position_css", length = 50)
    private String positionCss;

    @Column(name = "top", length = 50)
    private String top;

    @Column(name = "`left`", length = 50)
    private String left;

    @Column(name = "z_index")
    private Integer zIndex;

    @Column(name = "play_mode", length = 50)
    private String playMode;

    private Integer direction;

    // Flags: smallint / tinyint(1) in the library's baselines, boolean in a PostgreSQL database built by PHP.
    @Type(FlagType.class)
    private Integer autoplay;

    @Type(FlagType.class)
    @Column(name = "`loop`")
    private Integer loop;

    @Type(FlagType.class)
    private Integer hover;

    @Type(FlagType.class)
    private Integer controls;

    @Type(FlagType.class)
    @Column(name = "hide_on_complete")
    private Integer hideOnComplete;

    @Column(columnDefinition = "TEXT")
    private String extra;

    @Column(name = "start_date", nullable = false)
    @Temporal(TemporalType.TIMESTAMP)
    private Date startDate;

    @Column(name = "end_date", nullable = false)
    @Temporal(TemporalType.TIMESTAMP)
    private Date endDate;

    @Column(name = "publish_status")
    private Integer publishStatus;

    private Integer position;
}
