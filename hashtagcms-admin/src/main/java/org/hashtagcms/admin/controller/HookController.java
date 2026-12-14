package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.util.validation.Rule;
import org.hashtagcms.admin.util.AdminMessages;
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
    @Autowired private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    public HookController(HookWrapper hookWrapper) {
        super(hookWrapper);
    }

    
    protected void configure() {
        dataFields("id", "name", "alias", "description", "direction", "created_at", "updated_at");
        actionFields("edit", "delete");

        bindData("directions", () -> List.of("Horizontal", "Vertical"));
    }

    /** Saves a hook as PHP does: the alias is upper case and unique among live hooks; name and alias at most 64. */
    @PostMapping("/save")
    public String store(@RequestParam Map<String, Object> request, Model model) {
        String alias = java.util.Objects.toString(request.get("alias"), "").trim().toUpperCase(java.util.Locale.ROOT);
        Map<String, Object> data = new java.util.HashMap<>(request);
        data.put("alias", alias); // checked as it is saved: upper case
        var validation = validator.validate(data, Map.of(
                "name", "required|max:64",
                "alias", List.of("required", "max:64",
                        Rule.unique("hooks").whereNull("deleted_at").ignore(editingId(request)))
        ), Map.of("alias.unique", AdminMessages.get("admin.alias_taken.hook", alias)));
        if (validation.fails()) return validationError(validation, request, model);

        Map<String, Object> saveData = pick(request, "id", "name", "description", "direction");
        saveData.put("alias", alias);
        if (saveData.containsKey("direction") && saveData.get("direction") != null) {
            String dir = saveData.get("direction").toString().toLowerCase().trim();
            saveData.put("direction", dir.startsWith("h") ? "horizotnal" : "vertical");
        }
        return saveEntityData(request, saveData, model);
    }
}
