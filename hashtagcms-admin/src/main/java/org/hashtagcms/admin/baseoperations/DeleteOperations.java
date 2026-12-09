package org.hashtagcms.admin.baseoperations;

import org.hashtagcms.admin.baseoperations.dto.ListingInfo;
import org.hashtagcms.admin.service.PermissionService;
import org.hashtagcms.admin.service.SiteAccessGuard;
import org.hashtagcms.core.model.BaseEntity;
import org.hashtagcms.core.model.CrudTimeProp;
import jakarta.persistence.EntityManager;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;
import java.util.Map;

@Service
@Slf4j
public class DeleteOperations<T, ID> {

    @Autowired
    private PermissionService permissionService;

    @Autowired
    private EntityManager em;

    /** Multi-site isolation; optional so unit tests built with mocks keep working. */
    @Autowired(required = false)
    private SiteAccessGuard siteAccessGuard;

    /** Admin audit trail (PHP QueryLogger); optional so mock-built tests keep working. */
    @Autowired(required = false)
    private org.hashtagcms.admin.service.AuditLogger auditLogger;

    /** Fires CmsDataChanged after the delete commits; optional so mock-built tests keep working. */
    @Autowired(required = false)
    private org.hashtagcms.admin.events.CmsEvents cmsEvents;

    @Transactional
    public ResponseEntity<?> delete(ListingInfo<T> info, ID id, Long userId) {
        if (userId != null && !permissionService.can(userId, info.moduleName(), "delete")) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("id", id, "success", false, "message", "Access Denied"));
        }

        if (info.minResults() > 0) {
            // No dataSource → cannot count, so don't block the delete.
            long currentCount = info.dataSource() != null
                    ? info.dataSource().read().totalCount()
                    : Long.MAX_VALUE;

            if (currentCount <= info.minResults()) {
                return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                        .body(Map.of("error", "Cannot delete: minimum records limit reached (" + info.minResults() + ")"));
            }
        }

        T entity = em.find(info.dataSourceClass(), id);
        if (entity == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("id", id, "success", false, "message", "No entry with id: " + id));
        }
        if (siteAccessGuard != null && !siteAccessGuard.canAccessRecord(entity)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("id", id, "success", false, "message", "Access Denied"));
        }
        // PHP checkPolicy('delete', $source): the policy sees the record too (ownership, module policies).
        if (userId != null && !permissionService.can(userId, info.moduleName(), "delete", entity)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("id", id, "success", false, "message", "Access Denied"));
        }

        Map<String, Object> before = cmsEvents != null ? org.hashtagcms.admin.events.CmsEvents.snapshot(entity) : null;
        if (entity instanceof BaseEntity<?> base && base.enableSoftDelete()
                && entity instanceof CrudTimeProp crudEntity) {
            crudEntity.setDeletedAt(new Date());
            em.merge(entity);
            log.info("Soft-deleted [{}] id={}", info.dataSourceClass().getSimpleName(), id);
        } else {
            em.remove(entity);
            log.info("Hard-deleted [{}] id={}", info.dataSourceClass().getSimpleName(), id);
        }

        if (auditLogger != null) {
            auditLogger.log("delete", info.moduleName(),
                    Map.of("table", info.dataSourceClass().getSimpleName(), "id", String.valueOf(id)),
                    null, id, userId);
        }
        if (cmsEvents != null) {
            cmsEvents.admin(org.hashtagcms.core.event.CmsDataChanged.DELETED, info.moduleName(), id, null, before,
                    info.dataSource());
        }
        return ResponseEntity.ok(Map.of("id", id, "success", true));
    }
}
