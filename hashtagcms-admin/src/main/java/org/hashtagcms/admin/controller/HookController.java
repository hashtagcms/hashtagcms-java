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
        var validation = validator.validate(request, Map.of(
                "name", "required|max:64",
                "alias", "required|max:64"
        ));
        if (validation.fails()) return validationError(validation, request, model);

        String alias = request.get("alias").toString().trim().toUpperCase(java.util.Locale.ROOT);
        if (aliasTaken(alias, isEdit(request) ? parseId(request) : null)) {
            return renderSaveInfo(request, model, "The alias \"" + alias + "\" is already used by another hook.");
        }

        Map<String, Object> saveData = pick(request, "id", "name", "description", "direction");
        saveData.put("alias", alias);
        if (saveData.containsKey("direction") && saveData.get("direction") != null) {
            String dir = saveData.get("direction").toString().toLowerCase().trim();
            saveData.put("direction", dir.startsWith("h") ? "horizotnal" : "vertical");
        }
        return saveEntityData(request, saveData, model);
    }

    /** True when another live hook already uses this alias. */
    boolean aliasTaken(String alias, Long ownId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM hooks WHERE alias = ? AND deleted_at IS NULL AND id <> ?",
                Integer.class, alias, ownId == null ? 0L : ownId);
        return count != null && count > 0;
    }
}
