package org.hashtagcms.core.repo.jparepos;

import org.hashtagcms.core.model.Permission;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * CRUD access to the {@code permissions} table (read/edit/delete/approve/publish),
 * used to manage a role's granted permissions ({@code permission_role}).
 */
public interface PermissionRepository extends JpaRepository<Permission, Long> {
}
