package org.hashtagcms.admin.service;

import lombok.extern.slf4j.Slf4j;
import org.hashtagcms.core.model.CMSModules;
import org.hashtagcms.core.model.CMSPermission;
import org.hashtagcms.core.repo.jparepos.CMSModulesRepository;
import org.hashtagcms.core.repo.jparepos.CMSPermissionRepository;
import org.hashtagcms.core.repo.jparepos.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The admin panel's policy, the Java form of PHP's {@code Viewer::checkPolicy} with
 * {@code CmsPolicy} / {@code BaseCmsPolicy}. Every admin permission check goes through
 * {@link #can(Long, String, String, Object)}, which decides in PHP's order:
 * <ol>
 *   <li>no user: refused;</li>
 *   <li>super admin or admin (by role name, or role id 1 or 2): allowed ({@code before()});</li>
 *   <li>a {@link ModulePolicy} bean for the module, if there is one, decides; otherwise the
 *       standard rules below;</li>
 *   <li>the module must be granted to the user ({@code cms_permissions});</li>
 *   <li>a read-only grant allows only the actions in {@code htcms.admin.permissions.read-only-actions}
 *       (default read and download): every other action is refused;</li>
 *   <li>the user's roles must hold the action ({@code permission_role}), read included; any
 *       action name in the {@code permissions} table works;</li>
 *   <li>with a record, a contributor must own it ({@code insert_by}, else {@code user_id}).</li>
 * </ol>
 * Modules are resolved by their {@code controller_name} (the admin URL segment). Whether a module
 * offers an action at all ({@code BaseController#moduleAllows}) is checked by the controller first,
 * as in PHP.
 */
@Slf4j
@Service
public class PermissionService {

    private static final long ROLE_SUPER_ADMIN = 1L;
    private static final long ROLE_ADMIN = 2L;
    /** PHP {@code User::isAdmin()}: {@code isSuperAdmin()} or the {@code admin} role. */
    private static final Set<String> ADMIN_ROLE_NAMES = Set.of("super-admin", "super-duper-admin", "admin");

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

    /** Contributor ownership of a record; optional so mock-built tests keep working. */
    @Lazy
    @Autowired(required = false)
    private SiteAccessGuard siteAccessGuard;

    /** Admin settings, for the actions a read-only grant still allows; optional so mock-built tests keep working. */
    @Autowired(required = false)
    private org.hashtagcms.admin.config.AdminProperties adminProperties;

    /** Modules with their own rules, by controller name. */
    private Map<String, ModulePolicy> modulePolicies = Map.of();

    @Autowired(required = false)
    void setModulePolicies(List<ModulePolicy> policies) {
        this.modulePolicies = policies == null ? Map.of() : policies.stream()
                .collect(Collectors.toMap(p -> p.module().toLowerCase(Locale.ROOT), Function.identity(), (a, b) -> b));
    }

    /** Read access to a module (menu visibility / index / search / edit form). */
    public boolean canAccess(Long userId, String controllerName) {
        return can(userId, controllerName, "read");
    }

    /** Edit access to a module (open a form, save). */
    public boolean canWrite(Long userId, String controllerName) {
        return can(userId, controllerName, "edit");
    }

    /** Whether {@code userId} may perform {@code action} on the module, before any record is loaded. */
    public boolean can(Long userId, String controllerName, String action) {
        return can(userId, controllerName, action, null);
    }

    /**
     * Whether {@code userId} may perform {@code action} (read, edit, delete, approve, publish, or any
     * other permission name) on the module identified by {@code controllerName}, and on
     * {@code record} when one is given. See the class comment for the order of the checks.
     */
    public boolean can(Long userId, String controllerName, String action, Object record) {
        if (userId == null || controllerName == null || action == null) {
            return false;
        }
        if (canSeeAll(userId)) {
            return true;
        }
        ModulePolicy policy = modulePolicies.get(controllerName.toLowerCase(Locale.ROOT));
        if (policy != null) {
            return policy.allows(new ModulePolicy.PolicyCheck(userId, controllerName, action, record,
                    () -> standardRules(userId, controllerName, action, record)));
        }
        return standardRules(userId, controllerName, action, record);
    }

    /** PHP {@code BaseCmsPolicy::canPerform} with the read-only rule of {@code Viewer::checkPolicy}. */
    private boolean standardRules(Long userId, String controllerName, String action, Object record) {
        CMSModules module = controllerName.isBlank() ? null : cmsModulesRepository.findByControllerName(controllerName);
        if (module == null) {
            // Fail closed (PHP CmsModuleInfo): an admin controller that is not a registered
            // module is open to non-admins only when it is one of the self-checking utilities.
            return UNREGISTERED_ALLOWED.contains(controllerName.toLowerCase(Locale.ROOT));
        }

        Optional<CMSPermission> grant = grantOf(userId, module);
        if (grant.isEmpty()) {
            return deny(userId, controllerName, action, "module not granted");
        }
        if (!readOnlyActions().contains(action) && grant.get().isReadonly()) {
            return deny(userId, controllerName, action, "read-only grant");
        }
        Set<String> rights = userRepository.getUserRightsByUserId(userId);
        if (rights == null || !rights.contains(action)) {
            return deny(userId, controllerName, action, "role lacks the right");
        }
        if (record != null && siteAccessGuard != null && !siteAccessGuard.isOwnerIfContributor(record)) {
            return deny(userId, controllerName, action, "contributor does not own the record");
        }
        return true;
    }

    /**
     * Whether the user has been granted any admin module at all. A staff user with a role but no module grant is
     * refused everywhere, the dashboard included, so the refusal can say what is missing.
     */
    public boolean hasAnyModule(Long userId) {
        if (userId == null) {
            return false;
        }
        try {
            return canSeeAll(userId) || cmsPermissionRepository.countByUserId(userId) > 0;
        } catch (RuntimeException e) {
            return true; // never let the hint itself break the refusal
        }
    }

    /** Actions a read-only grant still allows ({@code htcms.admin.permissions.read-only-actions}). */
    public List<String> readOnlyActions() {
        if (adminProperties == null || adminProperties.getPermissions().getReadOnlyActions() == null) {
            return org.hashtagcms.admin.config.AdminProperties.Permissions.DEFAULT_READ_ONLY_ACTIONS;
        }
        return adminProperties.getPermissions().getReadOnlyActions();
    }

    private boolean deny(Long userId, String module, String action, String reason) {
        log.debug("[policy] denied: user={} module='{}' action='{}' reason={}", userId, module, action, reason);
        return false;
    }

    private Optional<CMSPermission> grantOf(Long userId, CMSModules module) {
        CMSPermission.CMSPermissionId id = new CMSPermission.CMSPermissionId();
        id.setUserId(userId);
        id.setModuleId(module.getId());
        return cmsPermissionRepository.findById(id);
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
        return grantOf(userId, module).map(CMSPermission::isReadonly).orElse(false);
    }

    /**
     * PHP {@code BaseCmsPolicy::before()}: super admins and admins bypass every module check. Matched
     * by role name ({@code super-admin}, {@code super-duper-admin}, {@code admin}) or role id 1 or 2.
     */
    public boolean canSeeAll(Long userId) {
        if (userId == null) {
            return false;
        }
        List<Long> roles = userRepository.findRoleIdsByUserId(userId);
        if (roles != null && (roles.contains(ROLE_SUPER_ADMIN) || roles.contains(ROLE_ADMIN))) {
            return true;
        }
        List<String> names = userRepository.findRoleNamesByUserId(userId);
        return names != null && names.stream().anyMatch(n -> n != null && ADMIN_ROLE_NAMES.contains(n.toLowerCase(Locale.ROOT)));
    }
}
