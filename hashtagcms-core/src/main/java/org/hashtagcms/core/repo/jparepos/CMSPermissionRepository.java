package org.hashtagcms.core.repo.jparepos;

import org.hashtagcms.core.model.CMSPermission;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public interface CMSPermissionRepository extends JpaRepository<CMSPermission, CMSPermission.CMSPermissionId> {

    /** Remove all module grants for a user (used before re-inserting the grid). */
    @Modifying
    @Transactional
    @Query(value = "DELETE FROM cms_permissions WHERE user_id = :userId", nativeQuery = true)
    void deleteByUserId(@Param("userId") Long userId);

    /** How many modules a user has been granted; 0 means the admin panel has nothing to show them. */
    @Query(value = "SELECT COUNT(*) FROM cms_permissions WHERE user_id = :userId", nativeQuery = true)
    long countByUserId(@Param("userId") Long userId);
}
