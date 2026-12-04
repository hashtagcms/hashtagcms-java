package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.cmsmodel.ModuleWrapper;
import org.hashtagcms.admin.util.HashtagCmsValidator;
import org.hashtagcms.common.web.HashtagAdminController;
import org.hashtagcms.admin.service.ViewRenderer;
import org.hashtagcms.core.model.Module;
import org.hashtagcms.core.repo.jparepos.SiteRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;
import java.util.Map;

/**
 * Default {@code /module} admin controller.
 * Registered as an overridable default bean in {@code AdminAutoConfiguration}.
 */
@HashtagAdminController
@RequestMapping("/module")
public class ModuleController extends BaseController<Module, Long> {


    @Autowired private SiteRepository siteRepository;
    @Autowired private org.hashtagcms.core.repo.jparepos.ModuleTypeRepository moduleTypeRepository;
    @Autowired private HashtagCmsValidator validator;
    @Autowired private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    public ModuleController(ModuleWrapper moduleWrapper) {
        super(moduleWrapper);
    }

    /**
     * PHP-parity: {@code ModuleController::getModuleAlias} — typeahead for the
     * module-alias field (used by the frontend module-creator). Returns up to 10
     * matching aliases as {@code [{alias: ...}]} (hc-auto-suggest display-field="alias").
     */
    @org.springframework.web.bind.annotation.GetMapping("/getModuleAlias")
    @org.springframework.web.bind.annotation.ResponseBody
    public List<Map<String, Object>> getModuleAlias(@RequestParam(value = "q", required = false) String q) {
        String term = "%" + (q == null ? "" : q) + "%";
        return jdbcTemplate.query(
                "SELECT alias FROM modules WHERE alias LIKE ? AND deleted_at IS NULL ORDER BY alias LIMIT 10",
                (rs, rowNum) -> Map.of("alias", rs.getString("alias")), term);
    }

    protected void configure() {
        dataFields("id", "name", "alias", "view_name", "data_type", "updated_at");
        actionFields("edit", "delete");

        bindData("sites", () -> siteRepository.findAll());
        bindData("methodTypes", () -> List.of(
                Map.of("name", "GET", "value", "GET"),
                Map.of("name", "POST", "value", "POST")
        ));
        bindData("moduleTypes", () -> moduleTypeRepository.findAll());
        bindData("dataTypes", () -> List.of("Query", "Custom", "Service"));
        bindData("dataTypesInfo", () -> Map.of("Query", "Database query based", "Custom", "Custom code based", "Service", "Service call based"));
    }

    @PostMapping("/save")
    public String store(@RequestParam Map<String, Object> request, Model model) {
        var validation = validator.validate(request, Map.of(
                "name", "required|max:100",
                "alias", "required|max:100"
        ));
        if (validation.fails()) return validationError(validation, request, model);

        Map<String, Object> saveData = pick(request,
                "id", "name", "alias", "view_name", "data_type", "method_type", "query_statement",
                "query_as", "data_handler", "data_key_map", "description", "service_params",
                "headers", "cache_group", "individual_cache", "shared", "is_seo_module",
                "linked_module", "live_edit", "site_id");

        if (saveData.containsKey("alias") && saveData.get("alias") != null) {
            saveData.put("alias", saveData.get("alias").toString().replace(" ", "_").toUpperCase());
        }

        Long userId = (viewRenderer != null && viewRenderer.getUser() != null) ? viewRenderer.getUser().getId() : 1L;
        boolean isCreate = !request.containsKey("id") || "0".equals(String.valueOf(request.get("id"))) || String.valueOf(request.get("id")).isBlank();
        if (isCreate) saveData.put("insert_by", userId);
        saveData.put("update_by", userId);

        return saveEntityData(request, saveData, model);
    }
}
