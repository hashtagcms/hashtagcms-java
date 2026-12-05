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
    @Autowired private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    public StaticmoduleController(StaticModuleContentWrapper staticModuleContentWrapper) {
        super(staticModuleContentWrapper);
    }

    
    protected void configure() {
        dataFields("id", "lang.title as title", "alias", "updated_at");
        dataWith("lang");
        actionFields("edit", "delete");
    }

    /**
     * Saves a static module as PHP does: the alias is upper case and unique among the site's live static
     * modules; the title and the content are required.
     */
    @PostMapping("/save")
    public String store(@RequestParam Map<String, Object> request, Model model) {
        var validation = validator.validate(request, Map.of(
                "site_id", "required|numeric",
                "alias", "required|max:60",
                "lang_title", "required|max:255",
                "lang_content", "required"
        ));
        if (validation.fails()) return validationError(validation, request, model);

        String alias = request.get("alias").toString().trim().toUpperCase(java.util.Locale.ROOT);
        Long siteId = Long.valueOf(request.get("site_id").toString().trim());
        if (aliasTaken(siteId, alias, isEdit(request) ? parseId(request) : null)) {
            return renderSaveInfo(request, model, "The alias \"" + alias + "\" is already used by another static module of this site.");
        }

        Map<String, Object> saveData = pick(request, "id");
        saveData.put("alias", alias);
        saveData.put("site_id", siteId);
        Long userId = (viewRenderer != null && viewRenderer.getUser() != null) ? viewRenderer.getUser().getId() : 1L;
        if (!isEdit(request)) saveData.put("insert_by", userId);
        saveData.put("update_by", userId);

        Map<String, Object> langData = Map.of(
                "title", request.getOrDefault("lang_title", ""),
                "content", request.getOrDefault("lang_content", "")
        );
        return saveWithLang(request, saveData, langData, model);
    }

    /** True when another live static module of the site already uses this alias. */
    boolean aliasTaken(Long siteId, String alias, Long ownId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM static_module_contents WHERE site_id = ? AND alias = ? AND deleted_at IS NULL AND id <> ?",
                Integer.class, siteId, alias, ownId == null ? 0L : ownId);
        return count != null && count > 0;
    }
}
