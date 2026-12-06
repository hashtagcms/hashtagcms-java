package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.cmsmodel.UserWrapper;
import org.hashtagcms.admin.service.ViewRenderer;
import org.hashtagcms.admin.util.HashtagCmsValidator;
import org.hashtagcms.common.web.HashtagAdminController;
import org.hashtagcms.core.model.CMSPermission;
import org.hashtagcms.core.model.User;
import org.hashtagcms.core.repo.jparepos.CMSPermissionRepository;
import org.hashtagcms.core.repo.jparepos.RoleRepository;
import org.hashtagcms.core.repo.jparepos.SiteRepository;
import org.hashtagcms.core.repo.jparepos.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * Default {@code /author} admin controller — manages staff users and their
 * role/site assignments ({@code role_user}, {@code site_user}) plus the per-user
 * module-access grid ({@code cms_permissions}), mirroring Laravel HashtagCMS.
 */
@HashtagAdminController
@RequestMapping("/author")
public class AuthorController extends BaseController<User, Long> {



    @Autowired private RoleRepository roleRepository;
    @Autowired private SiteRepository siteRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private CMSPermissionRepository cmsPermissionRepository;
    @Autowired private HashtagCmsValidator validator;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired(required = false) private org.hashtagcms.admin.baseoperations.UserOperations userOps;
    @Autowired(required = false) private org.hashtagcms.admin.service.SiteAccessGuard siteAccessGuard;
    @Autowired(required = false) private javax.sql.DataSource dataSource;

    /** PHP AuthorController: these role names grant everything on every site (RoleManager::isSuperAdmin). */
    static final Set<String> SUPER_ADMIN_ROLES = Set.of("super-admin", "super-duper-admin");

    public AuthorController(UserWrapper userWrapper) {
        super(userWrapper);
    }

    
    protected void configure() {
        dataFields("id", "name", "user_type", "roles.name as role", "email", "updated_at");
        dataWith("roles", "sites");
        minResults(1);
        actionFields("edit", "permission", "delete");

        bindData("allRoles", () -> roleRepository.findAll());
        bindData("allSites", () -> siteRepository.findAll());
        // PHP: 'userTypes' => User::getUserTypes() and getExtraDataForEdit()'s rolePermissionsMap.
        bindData("userTypes", () -> dataSource == null ? UserTypes.DEFAULT : UserTypes.read(dataSource));
        bindData("rolePermissionsMap", () -> rolePermissionsMap(roleRepository.findAll()));
    }

    /**
     * For the role hint on the form, as PHP builds it: per role id its name, description, whether it is a
     * super-admin role (all sites, all permissions) and the permissions it grants.
     */
    static Map<String, Object> rolePermissionsMap(List<org.hashtagcms.core.model.Role> roles) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (var role : roles) {
            boolean superAdmin = role.getName() != null && SUPER_ADMIN_ROLES.contains(role.getName().toLowerCase(Locale.ROOT));
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("name", role.getName());
            entry.put("description", role.getDescription() == null ? "" : role.getDescription());
            entry.put("is_super_admin", superAdmin);
            entry.put("site_access", superAdmin ? "all" : "manual");
            entry.put("site_access_label", superAdmin
                    ? "All sites (automatic — no site assignment needed)"
                    : "Specific sites only — must be manually assigned below");
            List<Map<String, Object>> permissions = new ArrayList<>();
            if (role.getPermissions() != null) {
                for (var p : role.getPermissions()) {
                    permissions.add(Map.of("id", p.getId(), "name", p.getName()));
                }
            }
            entry.put("permissions", permissions);
            map.put(String.valueOf(role.getId()), entry);
        }
        return map;
    }

    @PostMapping("/save")
    public String store(@RequestParam Map<String, Object> request,
                        @RequestParam(value = "roles", required = false) List<Long> roles,
                        @RequestParam(value = "sites", required = false) List<Long> sites,
                        Model model) {
        var validation = validator.validate(request, Map.of(
                "name", "required|max:100",
                "email", "required|email"
        ));
        if (validation.fails()) return validationError(validation, request, model);

        String denied = roleChangeDenied(isEdit(request) ? parseId(request) : null, roles, sites);
        if (denied != null) return renderSaveInfo(request, model, denied);

        Map<String, Object> saveData = pick(request, "id", "name", "email", "user_type");
        saveData.putIfAbsent("user_type", "Staff");
        if (request.containsKey("password") && !request.get("password").toString().isBlank()) {
            saveData.put("password", passwordEncoder.encode(request.get("password").toString()));
        }

        try {
            if (isEdit(request)) {
                saveData(saveData, parseId(request));
            } else {
                saveData(saveData);
            }

            // Sync role_user + site_user for the saved user: by id when editing, so a
            // submitted email can't point the grants at a different account.
            Optional<User> saved = isEdit(request)
                    ? userRepository.findById(parseId(request).intValue())
                    : userRepository.getUserByEmail((String) request.get("email"));
            // PHP: only a Staff author has roles and sites; saving a Visitor leaves them as they are.
            boolean staff = "Staff".equals(String.valueOf(saveData.get("user_type")));
            saved.filter(user -> staff).ifPresent(user -> {
                if (roles != null) {
                    user.setRoles(roles.isEmpty() ? List.of() : roleRepository.findAllById(roles));
                }
                if (sites != null) {
                    user.setSites(sites.isEmpty() ? List.of() : siteRepository.findAllById(sites));
                }
                userRepository.save(user);
            });

            return renderSaveInfo(request, model, null);
        } catch (Exception e) {
            return renderSaveInfo(request, model, e.getMessage());
        }
    }

    /** Per-user module-access grid (cms_permissions). */
    @GetMapping("/permission/{userId}")
    public String permission(@PathVariable Long userId, Model model) {
        User user = userRepository.findById(userId.intValue()).orElse(null);
        List<Map<String, Object>> grants = new ArrayList<>();
        for (CMSPermission p : userRepository.getUserModules(userId)) {
            grants.add(Map.of("id", p.getId().getModuleId(), "readonly", p.isReadonly() ? 1 : 0));
        }
        boolean superAdmin = userRepository.findRoleIdsByUserId(userId).stream()
                .anyMatch(r -> r == 1L || r == 2L);

        Map<String, Object> viewData = new HashMap<>();
        viewData.put("moduleName", "Author");
        viewData.put("backURL", "/admin/author");
        viewData.put("isSuperAdmin", superAdmin);
        viewData.put("userModules", Map.of(
                "id", userId,
                "name", user != null ? user.getName() : "",
                "cmsmodules", grants));
        return viewRenderer.render(viewRenderer.view("author/permission"), viewData, model);
    }

    /** Persist the module-access grid posted by the Vue module-permission component. */
    @PostMapping("/saveModulePermissions")
    @ResponseBody
    @SuppressWarnings("unchecked")
    public ResponseEntity<?> saveModulePermissions(@RequestBody Map<String, Object> payload) {
        Long userId = Long.valueOf(String.valueOf(payload.get("userId")));
        if (!currentUserIsSuperAdmin()
                && (userId.equals(currentUserId()) || isPrivileged(userId))) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("isSaved", false, "status", 403,
                    "message", "Only a super admin can change these permissions."));
        }
        List<Map<String, Object>> tree = (List<Map<String, Object>>) payload.getOrDefault("cmsModuleData", List.of());

        List<CMSPermission> grants = new ArrayList<>();
        collectSelected(tree, userId, grants);

        cmsPermissionRepository.deleteByUserId(userId);
        if (!grants.isEmpty()) {
            cmsPermissionRepository.saveAll(grants);
        }
        return ResponseEntity.ok(Map.of("isSaved", true, "status", 200,
                "message", "Permissions updated successfully!"));
    }

    /** Roles 1 (super admin) and 2 (admin) can manage users and permissions. */
    static final Set<Long> PRIVILEGED_ROLE_IDS = Set.of(1L, 2L);

    /**
     * Why the current user may not make this role/site change, or null when allowed. Only a
     * super admin may grant the admin roles, change an admin's account, or change their own
     * roles and sites; others may assign only the sites they manage themselves.
     */
    String roleChangeDenied(Long targetUserId, List<Long> roles, List<Long> sites) {
        if (currentUserIsSuperAdmin()) {
            return null;
        }
        if (roles != null && roles.stream().anyMatch(PRIVILEGED_ROLE_IDS::contains)) {
            return "Only a super admin can grant admin roles.";
        }
        if (targetUserId != null) {
            if (targetUserId.equals(currentUserId()) && (roles != null || sites != null)) {
                return "You cannot change your own roles or sites.";
            }
            if (isPrivileged(targetUserId)) {
                return "Only a super admin can edit an admin account.";
            }
        }
        if (sites != null && siteAccessGuard != null
                && !sites.stream().allMatch(siteAccessGuard::canAccessSite)) {
            return "You can only assign sites you manage.";
        }
        return null;
    }

    private boolean isPrivileged(Long userId) {
        List<Long> roleIds = userRepository.findRoleIdsByUserId(userId);
        return roleIds != null && roleIds.stream().anyMatch(PRIVILEGED_ROLE_IDS::contains);
    }

    private boolean currentUserIsSuperAdmin() {
        return userOps != null && userOps.isSuperAdmin();
    }

    private Long currentUserId() {
        return userOps != null ? userOps.getUserId() : null;
    }

    @SuppressWarnings("unchecked")
    private void collectSelected(List<Map<String, Object>> modules, Long userId, List<CMSPermission> out) {
        if (modules == null) {
            return;
        }
        for (Map<String, Object> m : modules) {
            boolean selected = Boolean.TRUE.equals(m.get("selected")) || "true".equals(String.valueOf(m.get("selected")));
            if (selected) {
                Long moduleId = Long.valueOf(String.valueOf(m.get("id")));
                boolean readonly = Boolean.TRUE.equals(m.get("readonly")) || "true".equals(String.valueOf(m.get("readonly")));
                CMSPermission.CMSPermissionId id = new CMSPermission.CMSPermissionId();
                id.setUserId(userId);
                id.setModuleId(moduleId);
                CMSPermission perm = new CMSPermission();
                perm.setId(id);
                perm.setReadonly(readonly);
                out.add(perm);
            }
            collectSelected((List<Map<String, Object>>) m.get("child"), userId, out);
        }
    }
}
