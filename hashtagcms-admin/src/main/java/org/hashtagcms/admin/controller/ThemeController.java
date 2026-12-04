package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.cmsmodel.ThemeWrapper;
import org.hashtagcms.admin.util.HashtagCmsValidator;
import org.hashtagcms.common.web.HashtagAdminController;
import org.hashtagcms.admin.service.ViewRenderer;
import org.hashtagcms.core.model.Theme;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.Map;

/**
 * Default {@code /theme} admin controller.
 * Registered as an overridable default bean in {@code AdminAutoConfiguration}.
 */
@HashtagAdminController
@RequestMapping("/theme")
public class ThemeController extends BaseController<Theme, Long> {



    @Autowired private HashtagCmsValidator validator;

    public ThemeController(ThemeWrapper themeWrapper) {
        super(themeWrapper);
    }

    
    
    protected void configure() {
        dataFields("id", "name", "alias", "directory", "updated_at");
        actionFields("edit", "delete");
        minResults(1);
    }

    @PostMapping("/save")
    public String store(@RequestParam Map<String, Object> request, org.springframework.ui.Model model) {
        var validation = validator.validate(request, Map.of(
                "name", "required|max:100",
                "alias", "required|max:100",
                "directory", "required|max:100"
        ));
        if (validation.fails()) return validationError(validation, request, model);

        Map<String, Object> saveData = pick(request, "id", "name", "alias", "directory", "skeleton", "body_class", "header_content", "footer_content", "site_id");
        saveData.putIfAbsent("site_id", 1L);
        Long userId = (viewRenderer != null && viewRenderer.getUser() != null) ? viewRenderer.getUser().getId() : 1L;
        boolean isCreate = !request.containsKey("id") || "0".equals(String.valueOf(request.get("id"))) || String.valueOf(request.get("id")).isBlank();
        if (isCreate) saveData.put("insert_by", userId);
        saveData.put("update_by", userId);

        return saveEntityData(request, saveData, model);
    }
}
