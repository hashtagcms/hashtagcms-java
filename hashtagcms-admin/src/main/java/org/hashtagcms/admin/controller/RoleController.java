package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.cmsmodel.RoleWrapper;
import org.hashtagcms.admin.service.ViewRenderer;
import org.hashtagcms.admin.util.HashtagCmsValidator;
import org.hashtagcms.common.web.HashtagAdminController;
import org.hashtagcms.core.model.Role;
import org.hashtagcms.core.repo.jparepos.PermissionRepository;
import org.hashtagcms.core.repo.jparepos.RoleRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Default {@code /role} admin controller — manages roles and their granted
 * permissions (the {@code permission_role} "roles right" grid), mirroring Laravel.
 * Persistence is done via JPA so the role row and the permission pivot are saved
 * together.
 */
@HashtagAdminController
@RequestMapping("/role")
public class RoleController extends BaseController<Role, Long> {



    @Autowired private PermissionRepository permissionRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private HashtagCmsValidator validator;
    @Autowired(required = false) private org.hashtagcms.admin.service.StaffRules staffRules;

    public RoleController(RoleWrapper roleWrapper) {
        super(roleWrapper);
    }

    
    protected void configure() {
        dataFields("id", "name", "label", "updated_at");
        dataWith("permissions");
        actionFields("edit", "delete");
        // Full permission list for the role's "roles right" grid.
        bindData("allPermissions", () -> permissionRepository.findAll());
    }

    @PostMapping("/save")
    public String store(@RequestParam Map<String, Object> request,
                        @RequestParam(value = "permissions", required = false) List<Long> permissions,
                        Model model) {
        var validation = validator.validate(request, Map.of(
                "name", "required|max:100",
                "label", "required|max:100"
        ));
        if (validation.fails()) return validationError(validation, request, model);

        try {
            Long id = toLong(request.get("id"));
            boolean edit = "edit".equals(request.get("actionPerformed")) && id != null && id > 0;
            Role existing = edit ? roleRepository.findById(id).orElse(null) : null;
            String denied = roleSaveDenied(existing, (String) request.get("name"));
            if (denied != null) return renderSaveInfo(request, model, denied);
            Role role = existing != null ? existing : new Role();
            role.setName((String) request.get("name"));
            role.setLabel((String) request.get("label"));
            role.setDescription((String) request.get("description"));
            role.setPermissions((permissions == null || permissions.isEmpty())
                    ? List.of()
                    : permissionRepository.findAllById(permissions));

            roleRepository.save(role);
            return renderSaveInfo(request, model, null);
        } catch (Exception e) {
            return formWithErrors(request, model, e.getMessage());
        }
    }

    /** Why the signed-in user may not save this role, or null when allowed: see {@link StaffRules}. */
    String roleSaveDenied(Role existing, String newName) {
        return staffRules == null ? null : staffRules.roleSaveDenied(existing, newName);
    }

    /** {@link StaffRules}: the super admin roles are never deleted; anyone but a super admin deletes only roles below them. */
    @Override
    protected String deleteDenied(Long id) {
        if (staffRules == null || id == null) return null;
        return roleRepository.findById(id).map(staffRules::roleDeleteDenied).orElse(null);
    }

    private static Long toLong(Object v) {
        if (v == null || v.toString().isBlank()) {
            return null;
        }
        try {
            return Long.valueOf(v.toString());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
