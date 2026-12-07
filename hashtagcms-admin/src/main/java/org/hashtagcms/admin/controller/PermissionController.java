package org.hashtagcms.admin.controller;

import org.hashtagcms.common.web.HashtagAdminController;
import org.hashtagcms.admin.cmsmodel.PermissionWrapper;
import org.hashtagcms.core.model.Permission;
import org.springframework.web.bind.annotation.RequestMapping;

import org.hashtagcms.admin.util.HashtagCmsValidator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Map;

/**
 * Default {@code /permission} admin controller.
 * Registered as an overridable default bean in {@code AdminAutoConfiguration}.
 */
@HashtagAdminController
@RequestMapping("/permission")
public class PermissionController extends BaseController<Permission, Long> {



    @Autowired private HashtagCmsValidator validator;

    public PermissionController(PermissionWrapper permissionWrapper) {
        super(permissionWrapper);
    }

    @Override
    protected void configure() {
        dataFields("id", "name", "label", "updated_at");
        // PHP has no add/edit form for permissions (no permission/addedit view, no menu entry), so the routes
        // went to a missing template and answered 500 (QA 2026-12-07, J10). Like PHP: no form, list and delete only;
        // /create and /edit/{id} go back to the list.
        actionFields("delete");
        showAddButton(false);
    }

    @PostMapping("/save")
    public String store(@RequestParam Map<String, Object> request, Model model) {
        var validation = validator.validate(request, Map.of(
                "name", "required|max:255"
        ));
        if (validation.fails()) return validationError(validation, request, model);

        Map<String, Object> saveData = pick(request, "id", "name", "label");
        return saveEntityData(request, saveData, model);
    }
}
