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

import java.util.HashMap;
import java.util.List;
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

    /** PHP's messages for a blank key or value. */
    private static final Map<String, String> MESSAGES = Map.of(
            "name.required", "The property key (name) cannot be blank.",
            "value.required", "The property value cannot be blank.");

    /**
     * Saves a module property as PHP does. The add form takes several modules and platforms and makes
     * one property for each pair; the name must be unique per module, site, platform and group; "update
     * in all languages" writes the value to every language of the property when editing.
     */
    @PostMapping("/save")
    public String store(@RequestParam Map<String, Object> request, Model model) {
        var validation = validator.validate(request, Map.of(
                "name", "required|max:100",
                "value", "required|max:500",
                "group", "max:100"), MESSAGES);
        if (validation.fails()) return validationError(validation, request, model);
        List<String> modules = submittedValues("module_id", request);
        List<String> platforms = submittedValues("platform_id", request);
        if (modules.isEmpty()) return formWithErrors(request, model, "Please select a module.");
        if (platforms.isEmpty()) return formWithErrors(request, model, "Please select a platform.");

        boolean isEdit = isEdit(request);
        Long editId = isEdit ? parseId(request) : null;
        Long siteId = Long.valueOf(request.get("site_id").toString().trim());
        Object rawGroup = request.get("group") != null && !request.get("group").toString().isBlank()
                ? request.get("group") : request.get("group_name");
        String group = rawGroup == null ? "" : rawGroup.toString().trim();
        String name = request.get("name").toString().trim();
        if (isTicked(lastSubmittedValue("convert_camelcase", request.get("convert_camelcase")))) name = toCamelCase(name);

        for (String moduleId : modules) {
            for (String platformId : platforms) {
                if (propTaken(Long.valueOf(moduleId), siteId, Long.valueOf(platformId), name, group, editId)) {
                    return formWithErrors(request, model, "A property named \"" + name
                            + "\" already exists for this module / site / platform / group combination.");
                }
            }
        }

        Map<String, Object> saveData = new HashMap<>();
        saveData.put("name", name);
        saveData.put("group", group);
        saveData.put("site_id", siteId);
        Map<String, Object> langData = new HashMap<>();
        langData.put("value", request.get("value"));
        ensureLangId(request, langData);
        try {
            if (isEdit) {
                saveData.put("module_id", Long.valueOf(modules.get(0)));
                saveData.put("platform_id", Long.valueOf(platforms.get(0)));
                saveDataWithLang(saveData, langData, editId);
                if (isTicked(lastSubmittedValue("update_in_all_language", request.get("update_in_all_language")))) {
                    jdbcTemplate.update("UPDATE module_prop_langs SET value = ?, updated_at = ? WHERE module_prop_id = ?",
                            request.get("value"), new java.sql.Timestamp(System.currentTimeMillis()), editId);
                }
            } else {
                for (String platformId : platforms) {
                    for (String moduleId : modules) {
                        Map<String, Object> row = new HashMap<>(saveData);
                        row.put("platform_id", Long.valueOf(platformId));
                        row.put("module_id", Long.valueOf(moduleId));
                        saveDataWithLang(row, new HashMap<>(langData));
                    }
                }
            }
            return renderSaveInfo(request, model, null);
        } catch (Exception e) {
            return formWithErrors(request, model, saveErrorMessage(e));
        }
    }

    /** True when a live property with this name and group exists for the module, site and platform. */
    boolean propTaken(Long moduleId, Long siteId, Long platformId, String name, String group, Long ownId) {
        String col = org.hashtagcms.core.db.SqlDialect.of(jdbcTemplate).quote("group");
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM module_props WHERE module_id = ? AND site_id = ? AND platform_id = ? AND name = ? "
                        + "AND COALESCE(" + col + ", '') = ? AND deleted_at IS NULL AND id <> ?",
                Integer.class, moduleId, siteId, platformId, name, group, ownId == null ? 0L : ownId);
        return count != null && count > 0;
    }

    private static boolean isTicked(Object value) {
        return value != null && !value.toString().isBlank() && !"0".equals(value.toString());
    }
}
