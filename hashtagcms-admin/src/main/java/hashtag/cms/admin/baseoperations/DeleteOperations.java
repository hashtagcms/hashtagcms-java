package hashtag.cms.admin.baseoperations;

import hashtag.cms.admin.baseoperations.dto.ListingInfo;
import hashtag.cms.admin.service.PermissionService;
import hashtag.cms.admin.service.SiteAccessGuard;
import hashtag.cms.core.model.BaseEntity;
import hashtag.cms.core.model.CrudTimeProp;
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

    @Transactional
    public ResponseEntity<?> delete(ListingInfo<T> info, ID id, Long userId) {
        if (userId != null && !permissionService.canWrite(userId, info.moduleName())) {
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

        if (entity instanceof BaseEntity<?> base && base.enableSoftDelete()
                && entity instanceof CrudTimeProp crudEntity) {
            crudEntity.setDeletedAt(new Date());
            em.merge(entity);
            log.info("Soft-deleted [{}] id={}", info.dataSourceClass().getSimpleName(), id);
        } else {
            em.remove(entity);
            log.info("Hard-deleted [{}] id={}", info.dataSourceClass().getSimpleName(), id);
        }

        return ResponseEntity.ok(Map.of("id", id, "success", true));
    }
}
