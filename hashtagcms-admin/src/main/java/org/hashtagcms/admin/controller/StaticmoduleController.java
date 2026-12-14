package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.util.validation.Rule;
import org.hashtagcms.admin.util.AdminMessages;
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
        String alias = java.util.Objects.toString(request.get("alias"), "").trim().toUpperCase(java.util.Locale.ROOT);
        Map<String, Object> data = new java.util.HashMap<>(request);
        data.put("alias", alias); // checked as it is saved: upper case
        var validation = validator.validate(data, Map.of(
                "site_id", "required|numeric",
                "alias", java.util.List.of("required", "max:60",
                        Rule.unique("static_module_contents").where("site_id", longOrNull(request.get("site_id")))
                                .whereNull("deleted_at").ignore(editingId(request))),
                "lang_title", "required|max:255",
                "lang_content", "required"
        ), Map.of("alias.unique", AdminMessages.get("admin.alias_taken.static_module", alias)));
        if (validation.fails()) return validationError(validation, request, model);
        Long siteId = Long.valueOf(request.get("site_id").toString().trim());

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
}
