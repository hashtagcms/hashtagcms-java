package org.hashtagcms.core.model;


import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;

@EqualsAndHashCode
@Entity
@Table(name = "platform_site")
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
/**
 * The platform_site pivot table has only its two key columns: no created_at, updated_at or deleted_at (in the PHP HashtagCMS schema and in the
 * Flyway baseline), so this entity does not extend {@link CrudTimeProp}.
 */
public class PlatformSite implements BaseEntity<PlatformSite.PlatformSiteId>, Serializable {

    @EqualsAndHashCode
    @Embeddable
    @Data
    public static class PlatformSiteId implements Serializable {
        @Column(name = "site_id")
        private Long siteId;

        @Column(name = "platform_id")
        private Long platformId;
    }

    @EmbeddedId
    private PlatformSiteId platformSiteId;


    @Override
    public PlatformSiteId getPrimaryKey() {
        return platformSiteId;
    }

    @Override
    public boolean enableSoftDelete() {
        return false;
    }

}
