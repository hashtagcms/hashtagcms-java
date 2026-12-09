package org.hashtagcms.core.repo.jparepos;

import org.hashtagcms.core.model.CMSPermission;
import org.hashtagcms.core.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface UserRepository extends JpaRepository<User, Integer> {

    Optional<User> getUserByEmail(final String email);

    @Query("SELECT DISTINCT p.name " +
            "FROM User u " +
            "JOIN u.roles r " +
            "JOIN r.permissions p " +
            "WHERE u.email = :email")
    Set<String> getUserRightsByEmail(@Param("email") String email);

    @Query("SELECT DISTINCT p.name " +
            "FROM User u " +
            "JOIN u.roles r " +
            "JOIN r.permissions p " +
            "WHERE u.id = :userId")
    Set<String> getUserRightsByUserId(@Param("userId") Long userId);

    @Query(value = "SELECT module_id, user_id, readonly FROM cms_permissions WHERE user_id = :userId",
            nativeQuery = true)
    List<CMSPermission> getUserModules(@Param("userId") Long userId);

    @Query(value = "SELECT site_id FROM site_user WHERE user_id = :userId LIMIT 1", nativeQuery = true)
    Long getSiteForUser(@Param("userId") Long userId);

    @Query("SELECT r.id FROM User u JOIN u.roles r WHERE u.id = :userId")
    List<Long> findRoleIdsByUserId(@Param("userId") Long userId);

    /** Staff accounts other than this one that hold a super admin role (role id 1, super-admin or super-duper-admin). */
    @Query("SELECT COUNT(DISTINCT u.id) FROM User u JOIN u.roles r WHERE u.id <> :userId AND u.deletedAt IS NULL"
            + " AND u.userType = org.hashtagcms.core.config.UserType.Staff"
            + " AND (r.id = 1 OR LOWER(r.name) IN ('super-admin', 'super-duper-admin'))")
    long countOtherSuperAdmins(@Param("userId") Long userId);

    @Query("SELECT r.name FROM User u JOIN u.roles r WHERE u.id = :userId")
    List<String> findRoleNamesByUserId(@Param("userId") Long userId);

}
