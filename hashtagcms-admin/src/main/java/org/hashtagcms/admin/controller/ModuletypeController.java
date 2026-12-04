package org.hashtagcms.admin.controller;

import org.hashtagcms.common.web.HashtagAdminController;
import org.hashtagcms.admin.cmsmodel.ModuleTypeWrapper;
import org.hashtagcms.core.model.ModuleType;
import org.springframework.web.bind.annotation.RequestMapping;

import org.hashtagcms.admin.util.HashtagCmsValidator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Map;

/**
 * Default {@code /moduletype} admin controller.
 * Registered as an overridable default bean in {@code AdminAutoConfiguration}.
 */
@HashtagAdminController
@RequestMapping("/moduletype")
public class ModuletypeController extends BaseController<ModuleType, Long> {



    @Autowired private HashtagCmsValidator validator;

    public ModuletypeController(ModuleTypeWrapper moduleTypeWrapper) {
        super(moduleTypeWrapper);
    }

    @Override
    protected void configure() {
        dataFields("id", "name", "label", "publish_status", "updated_at");
        actionFields("edit", "delete");
    }

    @PostMapping("/save")
    public String store(@RequestParam Map<String, Object> request, Model model) {
        var validation = validator.validate(request, Map.of(
                "name", "required|max:255"
        ));
        if (validation.fails()) return validationError(validation, request, model);

        Map<String, Object> saveData = pick(request, "id", "name", "label", "icon", "description", "field_hint", "placeholder", "publish_status");
        if (!saveData.containsKey("publish_status") || saveData.get("publish_status") == null) {
            saveData.put("publish_status", 0);
        }
        return saveEntityData(request, saveData, model);
    }
}
