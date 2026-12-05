package org.hashtagcms.admin.service;

import org.hashtagcms.core.model.CMSModules;
import org.hashtagcms.core.model.CMSPermission;
import org.hashtagcms.core.repo.jparepos.CMSModulesRepository;
import org.hashtagcms.core.repo.jparepos.CMSPermissionRepository;
import org.hashtagcms.core.repo.jparepos.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Central authorization for the admin panel, mirroring Laravel HashtagCMS:
 * <ul>
 *   <li>super-admin (role 1) and admin (role 2) have full access to every module;</li>
 *   <li>other roles may only access modules granted via {@code cms_permissions};</li>
 *   <li>write actions (edit/delete/approve/publish) additionally require the role to
 *       hold that permission ({@code permission_role}) and the grant not to be read-only.</li>
 * </ul>
 * Modules are resolved by their {@code controller_name} (the admin URL segment).
 */
@Service
public class PermissionService {

    private static final long ROLE_SUPER_ADMIN = 1L;
    private static final long ROLE_ADMIN = 2L;
    private static final Set<String> WRITE_ACTIONS = Set.of("edit", "delete", "approve", "publish");

    /**
     * Admin controllers that are not CMS modules but check access themselves (PHP
     * {@code CmsModuleInfo}: {@code ajax}, {@code dashboard} and the admin home). Any other
     * controller missing from {@code cms_modules} is closed to non-admins.
     */
    private static final Set<String> UNREGISTERED_ALLOWED = Set.of("ajax", "dashboard", "");

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CMSModulesRepository cmsModulesRepository;

    @Autowired
    private CMSPermissionRepository cmsPermissionRepository;

    /** Read access to a module (menu visibility / index / search / edit form). */
    public boolean canAccess(Long userId, String controllerName) {
        return can(userId, controllerName, "read");
    }

    /** Convenience: any write access to a module (not read-only). */
    public boolean canWrite(Long userId, String controllerName) {
        return can(userId, controllerName, "edit");
    }

    /**
     * Whether {@code userId} may perform {@code action} on the module identified by
     * {@code controllerName}. {@code action} is one of read/edit/delete/approve/publish.
     */
    public boolean can(Long userId, String controllerName, String action) {
        if (userId == null || controllerName == null) {
            return false;
        }
        if (canSeeAll(userId)) {
            return true;
        }

        CMSModules module = controllerName.isBlank() ? null : cmsModulesRepository.findByControllerName(controllerName);
        if (module == null) {
            // Fail closed (PHP CmsModuleInfo): an admin controller that is not a registered
            // module is open to non-admins only when it is one of the self-checking utilities.
            return UNREGISTERED_ALLOWED.contains(controllerName.toLowerCase());
        }

        CMSPermission.CMSPermissionId id = new CMSPermission.CMSPermissionId();
        id.setUserId(userId);
        id.setModuleId(module.getId());
        Optional<CMSPermission> grant = cmsPermissionRepository.findById(id);
        if (grant.isEmpty()) {
            return false; // module not granted to this user
        }

        boolean write = WRITE_ACTIONS.contains(action);
        if (write && grant.get().isReadonly()) {
            return false; // granted read-only
        }
        if ("read".equals(action)) {
            return true; // granted (any grant implies read)
        }

        // Write action: the user's roles must include this permission.
        Set<String> rights = userRepository.getUserRightsByUserId(userId);
        return rights != null && rights.contains(action);
    }

    /**
     * PHP: {@code CmsPermission::isReadyOnly($moduleId, $userId)} — whether the user's grant
     * on the module is read-only. Super-admins/admins are never read-only.
     */
    public boolean isReadOnly(Long userId, String controllerName) {
        if (userId == null || controllerName == null || canSeeAll(userId)) {
            return false;
        }
        CMSModules module = cmsModulesRepository.findByControllerName(controllerName);
        if (module == null) {
            return false;
        }
        CMSPermission.CMSPermissionId id = new CMSPermission.CMSPermissionId();
        id.setUserId(userId);
        id.setModuleId(module.getId());
        return cmsPermissionRepository.findById(id).map(CMSPermission::isReadonly).orElse(false);
    }

    /** Roles 1 (super-admin) and 2 (admin) bypass all module/permission checks. */
    public boolean canSeeAll(Long userId) {
        if (userId == null) {
            return false;
        }
        List<Long> roles = userRepository.findRoleIdsByUserId(userId);
        return roles.contains(ROLE_SUPER_ADMIN) || roles.contains(ROLE_ADMIN);
    }
}
