package hashtag.cms.admin.controller;

import hashtag.cms.common.web.HashtagAdminController;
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
        actionFields("edit", "delete");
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
