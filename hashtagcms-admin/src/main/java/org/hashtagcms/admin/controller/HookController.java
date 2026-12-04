package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.cmsmodel.HookWrapper;
import org.hashtagcms.admin.util.HashtagCmsValidator;
import org.hashtagcms.common.web.HashtagAdminController;
import org.hashtagcms.admin.service.ViewRenderer;
import org.hashtagcms.core.model.Hook;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;
import java.util.Map;

/**
 * Default {@code /hook} admin controller.
 * Registered as an overridable default bean in {@code AdminAutoConfiguration}.
 */
@HashtagAdminController
@RequestMapping("/hook")
public class HookController extends BaseController<Hook, Long> {



    @Autowired private HashtagCmsValidator validator;

    public HookController(HookWrapper hookWrapper) {
        super(hookWrapper);
    }

    
    protected void configure() {
        dataFields("id", "name", "alias", "description", "direction", "created_at", "updated_at");
        actionFields("edit", "delete");

        bindData("directions", () -> List.of("Horizontal", "Vertical"));
    }

    @PostMapping("/save")
    public String store(@RequestParam Map<String, Object> request, Model model) {
        var validation = validator.validate(request, Map.of(
                "name", "required|max:100",
                "alias", "required|max:100"
        ));
        if (validation.fails()) return validationError(validation, request, model);

        Long userId = (viewRenderer != null && viewRenderer.getUser() != null) ? viewRenderer.getUser().getId() : 1L;
        boolean isCreate = !request.containsKey("id") || "0".equals(String.valueOf(request.get("id"))) || String.valueOf(request.get("id")).isBlank();

        Map<String, Object> saveData = pick(request, "id", "name", "alias", "description", "direction");
        if (saveData.containsKey("direction") && saveData.get("direction") != null) {
            String dir = saveData.get("direction").toString().toLowerCase().trim();
            if (dir.startsWith("h")) {
                saveData.put("direction", "horizotnal");
            } else {
                saveData.put("direction", "vertical");
            }
        }
        if (isCreate) saveData.put("insert_by", userId);
        saveData.put("update_by", userId);

        return saveEntityData(request, saveData, model);
    }
}
