package hashtag.cms.admin.controller;

import hashtag.cms.common.web.HashtagAdminController;
import hashtag.cms.admin.service.ViewRenderer;
import hashtag.cms.admin.cmsmodel.PermissionWrapper;
import hashtag.cms.core.model.Permission;
import org.springframework.web.bind.annotation.RequestMapping;

import hashtag.cms.admin.util.HashtagCmsValidator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Map;

/**
 * Default {@code /rolesright} admin controller.
 * Registered as an overridable default bean in {@code AdminAutoConfiguration}.
 */
@HashtagAdminController
@RequestMapping("/rolesright")
public class RolesrightController extends BaseController<Permission, Long> {



    @Autowired private HashtagCmsValidator validator;

    public RolesrightController(PermissionWrapper permissionWrapper) {
        super(permissionWrapper);
    }

    
    
    protected void configure() {
        dataFields("id", "name", "label", "updated_at");
        actionFields("edit", "delete");
    }

    @PostMapping("/save")
    public String store(@RequestParam Map<String, Object> request, Model model) {
        var validation = validator.validate(request, Map.of(
                "name", "required|max:255"
        ));
        if (validation.fails()) return validationError(validation, request, model);

        Map<String, Object> saveData = pick(request, "id", "name", "label");
        Long userId = (viewRenderer != null && viewRenderer.getUser() != null) ? viewRenderer.getUser().getId() : 1L;
        boolean isCreate = !request.containsKey("id") || "0".equals(String.valueOf(request.get("id"))) || String.valueOf(request.get("id")).isBlank();
        if (isCreate) saveData.put("insert_by", userId);
        saveData.put("update_by", userId);

        return saveEntityData(request, saveData, model);
    }
}
