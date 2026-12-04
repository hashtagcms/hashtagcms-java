package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.cmsmodel.ModulePropWrapper;
import org.hashtagcms.admin.util.HashtagCmsValidator;
import org.hashtagcms.common.web.HashtagAdminController;
import org.hashtagcms.admin.service.ViewRenderer;
import org.hashtagcms.core.model.ModuleProp;
import org.hashtagcms.core.repo.jparepos.ModuleRepository;
import org.hashtagcms.core.repo.jparepos.PlatformRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Map;

/**
 * Default {@code /moduleproperty} admin controller.
 * Registered as an overridable default bean in {@code AdminAutoConfiguration}.
 */
@HashtagAdminController
@RequestMapping("/moduleproperty")
public class ModulepropertyController extends BaseController<ModuleProp, Long> {



    @Autowired private ModuleRepository moduleRepository;
    @Autowired private PlatformRepository platformRepository;
    @Autowired private HashtagCmsValidator validator;
    @Autowired private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    public ModulepropertyController(ModulePropWrapper modulePropWrapper) {
        super(modulePropWrapper);
    }

    /**
     * PHP-parity: {@code ModulepropertyController::getModuleGroup} — distinct property
     * groups for the active site matching the term (hc-auto-suggest typeahead on the
     * "group" field). Returns an array of strings.
     */
    @org.springframework.web.bind.annotation.GetMapping("/getModuleGroup")
    @org.springframework.web.bind.annotation.ResponseBody
    public java.util.List<String> getModuleGroup(@RequestParam(value = "q", required = false) String q,
                                                 @RequestParam(value = "site_id", required = false) Long siteId) {
        Long site = (siteId != null) ? siteId : (viewRenderer != null ? viewRenderer.getActiveAdminSiteId() : 1L);
        String term = "%" + (q == null ? "" : q) + "%";
        String group = org.hashtagcms.core.db.SqlDialect.of(jdbcTemplate).quote("group");
        return jdbcTemplate.query(
                "SELECT DISTINCT " + group + " FROM module_props WHERE site_id = ? " +
                "AND " + group + " IS NOT NULL AND " + group + " <> '' AND " + group + " LIKE ? ORDER BY " + group,
                (rs, rowNum) -> rs.getString(1), site, term);
    }

    @Override

    protected void configure() {
        dataFields("id", "name", "lang.value as value", "group", "module.alias", "platform.name", "updated_at");
        dataWith("lang", "module", "platform");
        actionFields("edit", "delete");
        bindData("modules", () -> moduleRepository.findAll());
        bindData("platforms", () -> platformRepository.findAll());
    }

    @PostMapping("/save")
    public String store(@RequestParam Map<String, Object> request, Model model) {
        var validation = validator.validate(request, Map.of(
                "name", "required|max:100"
        ));
        if (validation.fails()) return validationError(validation, request, model);

        Map<String, Object> saveData = pick(request, "id", "name", "group", "module_id", "platform_id", "site_id");
        if (request.containsKey("group_name") && (!saveData.containsKey("group") || saveData.get("group") == null || saveData.get("group").toString().isBlank())) {
            saveData.put("group", request.get("group_name"));
        }

        if ("1".equals(String.valueOf(request.get("convert_camelcase"))) || "true".equalsIgnoreCase(String.valueOf(request.get("convert_camelcase")))) {
            String rawName = String.valueOf(saveData.get("name"));
            saveData.put("name", toCamelCase(rawName));
        }

        Object val = request.containsKey("lang_value") ? request.get("lang_value") : request.get("value");
        Map<String, Object> langData = Map.of("value", val != null ? val : "");
        Long userId = (viewRenderer != null && viewRenderer.getUser() != null) ? viewRenderer.getUser().getId() : 1L;
        boolean isCreate = !request.containsKey("id") || "0".equals(String.valueOf(request.get("id"))) || String.valueOf(request.get("id")).isBlank();
        if (isCreate) saveData.put("insert_by", userId);
        saveData.put("update_by", userId);

        return saveWithLang(request, saveData, langData, model);
    }

    private String toCamelCase(String s) {
        if (s == null || s.isBlank()) return s;
        String[] parts = s.trim().split("[\\s_\\-]+");
        if (parts.length == 0) return s;
        StringBuilder sb = new StringBuilder(parts[0].toLowerCase());
        for (int i = 1; i < parts.length; i++) {
            if (!parts[i].isEmpty()) {
                sb.append(Character.toUpperCase(parts[i].charAt(0)))
                  .append(parts[i].substring(1).toLowerCase());
            }
        }
        return sb.toString();
    }
}
