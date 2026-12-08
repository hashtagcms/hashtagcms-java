package org.hashtagcms.core.model;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.*;

import java.io.Serializable;

@Entity
@Table(name = "cms_permissions")
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class CMSPermission implements Serializable {


    @EqualsAndHashCode
    // Unwrapped into the owner's JSON, so it can never carry a @class type id (Redis cache).
    @JsonTypeInfo(use = JsonTypeInfo.Id.NONE)
    @Embeddable
    @Data
    public static class CMSPermissionId implements Serializable {
        private Long moduleId;
        private Long userId;
    }

    @EmbeddedId
    @JsonUnwrapped
    private CMSPermissionId id;

    @JdbcTypeCode(SqlTypes.SMALLINT)          // stored as 0/1 in a smallint column
    private boolean readonly;

}
