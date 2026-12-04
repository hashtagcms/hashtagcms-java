package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.cmsmodel.StaticModuleContentWrapper;
import org.hashtagcms.admin.service.ViewRenderer;
import org.hashtagcms.admin.util.HashtagCmsValidator;
import org.hashtagcms.common.web.HashtagAdminController;
import org.hashtagcms.core.model.StaticModuleContent;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Map;

/**
 * Default {@code /staticmodule} admin controller.
 * Registered as an overridable default bean in {@code AdminAutoConfiguration}.
 */
@HashtagAdminController
@RequestMapping("/staticmodule")
public class StaticmoduleController extends BaseController<StaticModuleContent, Long> {



    @Autowired private HashtagCmsValidator validator;

    public StaticmoduleController(StaticModuleContentWrapper staticModuleContentWrapper) {
        super(staticModuleContentWrapper);
    }

    
    protected void configure() {
        dataFields("id", "lang.title as title", "alias", "updated_at");
        dataWith("lang");
        actionFields("edit", "delete");
    }

    @PostMapping("/save")
    public String store(@RequestParam Map<String, Object> request, Model model) {
        var validation = validator.validate(request, Map.of(
                "alias", "required|max:100",
                "lang_title", "required|max:255"
        ));
        if (validation.fails()) return validationError(validation, request, model);

        Map<String, Object> saveData = pick(request, "id", "alias", "site_id");

        Long userId = (viewRenderer != null && viewRenderer.getUser() != null) ? viewRenderer.getUser().getId() : 1L;
        boolean isCreate = !request.containsKey("id") || "0".equals(String.valueOf(request.get("id"))) || String.valueOf(request.get("id")).isBlank();
        if (isCreate) saveData.put("insert_by", userId);
        saveData.put("update_by", userId);

        Map<String, Object> langData = Map.of(
                "title", request.getOrDefault("lang_title", ""),
                "content", request.getOrDefault("lang_content", "")
        );
        return saveWithLang(request, saveData, langData, model);
    }
}
