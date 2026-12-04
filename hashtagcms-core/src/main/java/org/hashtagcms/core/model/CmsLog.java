package org.hashtagcms.core.model;

import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;
import java.util.Date;

@EqualsAndHashCode
@Entity
@Table(name = "logs")
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
/**
 * The logs table has created_at and updated_at but no deleted_at (a log line is never soft deleted), so this entity does not extend {@link CrudTimeProp}.
 */
public class CmsLog implements BaseEntity<Long>, Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "created_at")
    @Temporal(TemporalType.TIMESTAMP)
    private Date createdAt;

    @Column(name = "updated_at")
    @Temporal(TemporalType.TIMESTAMP)
    private Date updatedAt;

    @Column(name = "site_id", nullable = false)
    private Long siteId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "module_id")
    private Long moduleId;

    @Column(name = "record_id")
    private Long recordId;

    @Column(name = "action_performed", nullable = false, length = 60)
    private String actionPerformed;

    @Column(name = "query", length = org.hibernate.Length.LONG32)
    private String query;

    @Column(name = "executed_query", length = org.hibernate.Length.LONG32)
    private String executedQuery;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", insertable = false, updatable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "module_id", insertable = false, updatable = false)
    private CMSModules module;

    @PrePersist
    protected void onCreate() {
        Date now = new Date();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = new Date();
    }

    @Override
    public Long getPrimaryKey() {
        return id;
    }

    @Override
    public boolean enableSoftDelete() {
        return false;
    }
}
