package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.cmsmodel.SitePropWrapper;
import org.hashtagcms.admin.util.HashtagCmsValidator;
import org.hashtagcms.common.web.HashtagAdminController;
import org.hashtagcms.admin.service.ViewRenderer;
import org.hashtagcms.core.model.SiteProp;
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
 * Default {@code /siteprop} admin controller.
 * Registered as an overridable default bean in {@code AdminAutoConfiguration}.
 */
@HashtagAdminController
@RequestMapping("/siteprop")
public class SitepropController extends BaseController<SiteProp, Long> {



    @Autowired private PlatformRepository platformRepository;
    @Autowired private HashtagCmsValidator validator;
    @Autowired private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;
    @Autowired private org.hashtagcms.core.repo.jparepos.SitePropRepository sitePropRepository;

    /** Site properties the CMS manages itself; PHP {@code SiteProp::SYSTEM_PROPS}. */
    static final java.util.Set<String> SYSTEM_PROPS = java.util.Set.of("site_installed");

    /** PHP refuses to delete a system site property (SiteProp deleting listener); same answer here. */
    @Override
    protected String deleteDenied(Long id) {
        if (id == null) return null;
        return sitePropRepository.findById(id)
                .filter(p -> SYSTEM_PROPS.contains(String.valueOf(p.getName())))
                .map(p -> "This record is used by HashtagCMS itself and cannot be deleted.")
                .orElse(null);
    }

    public SitepropController(SitePropWrapper sitePropWrapper) {
        super(sitePropWrapper);
    }

    /**
     * PHP-parity: {@code SitepropController::getSiteGroup} — distinct site-prop group
     * namespaces for the active site matching the term (hc-auto-suggest typeahead).
     */
    @org.springframework.web.bind.annotation.GetMapping("/getSiteGroup")
    @org.springframework.web.bind.annotation.ResponseBody
    public java.util.List<String> getSiteGroup(@RequestParam(value = "q", required = false) String q,
                                               @RequestParam(value = "site_id", required = false) Long siteId) {
        Long site = (siteId != null) ? siteId : (viewRenderer != null ? viewRenderer.getActiveAdminSiteId() : 1L);
        String term = "%" + (q == null ? "" : q) + "%";
        return jdbcTemplate.query(
                "SELECT DISTINCT group_name FROM site_props WHERE site_id = ? " +
                "AND group_name IS NOT NULL AND group_name != '' AND group_name LIKE ? AND deleted_at IS NULL ORDER BY group_name",
                (rs, rowNum) -> rs.getString(1), site, term);
    }

    
    
    protected void configure() {
        dataFields("id", "name", "value", "platform.name", "group_name", "updated_at");
        dataWith("platform");
        actionFields("edit", "delete");

        bindData("platforms", () -> platformRepository.findAll());
        bindData("siteGroups", () -> List.of("common", "social", "contact", "meta", "config"));
    }

    /** PHP's messages for a blank key or value. */
    private static final Map<String, String> MESSAGES = Map.of(
            "name.required", "The property key (name) cannot be blank.",
            "value.required", "The property value cannot be blank.");

    /**
     * Saves a site property as PHP does. The add form takes several platforms and makes one property for
     * each; the name must be unique per site, platform and group.
     */
    @PostMapping("/save")
    public String store(@RequestParam Map<String, Object> request, Model model) {
        var validation = validator.validate(request, Map.of(
                "name", "required|max:100",
                "value", "required",
                "group_name", "max:100"), MESSAGES);
        if (validation.fails()) return validationError(validation, request, model);
        List<String> platforms = submittedValues("platform_id", request);
        if (platforms.isEmpty()) return formWithErrors(request, model, "Please select a platform.");

        boolean isEdit = isEdit(request);
        Long editId = isEdit ? parseId(request) : null;
        Long siteId = Long.valueOf(request.get("site_id").toString().trim());
        String group = request.get("group_name") == null ? "" : request.get("group_name").toString().trim();
        String name = request.get("name").toString().trim();
        Object camel = lastSubmittedValue("convert_camelcase", request.get("convert_camelcase"));
        if (camel != null && !camel.toString().isBlank() && !"0".equals(camel.toString())) name = toCamelCase(name);

        for (String platformId : platforms) {
            if (propTaken(siteId, Long.valueOf(platformId), name, group, editId)) {
                return formWithErrors(request, model, "A property named \"" + name
                        + "\" already exists for this site / platform / group combination.");
            }
        }

        Object isPublic = lastSubmittedValue("is_public", request.get("is_public"));
        Map<String, Object> saveData = new HashMap<>();
        saveData.put("name", name);
        saveData.put("value", request.get("value"));
        saveData.put("site_id", siteId);
        saveData.put("group_name", group);
        saveData.put("is_public", isPublic == null || isPublic.toString().isBlank() ? 0 : isPublic);
        try {
            if (isEdit) {
                saveData.put("platform_id", Long.valueOf(platforms.get(0)));
                saveData(saveData, editId);
            } else {
                for (String platformId : platforms) {
                    Map<String, Object> row = new HashMap<>(saveData);
                    row.put("platform_id", Long.valueOf(platformId));
                    saveData(row);
                }
            }
            clearSiteConfigCache(siteId);
            return renderSaveInfo(request, model, null);
        } catch (Exception e) {
            return formWithErrors(request, model, saveErrorMessage(e));
        }
    }

    /** True when a live property with this name and group exists for the site and platform. */
    boolean propTaken(Long siteId, Long platformId, String name, String group, Long ownId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM site_props WHERE site_id = ? AND platform_id = ? AND name = ? "
                        + "AND COALESCE(group_name, '') = ? AND deleted_at IS NULL AND id <> ?",
                Integer.class, siteId, platformId, name, group, ownId == null ? 0L : ownId);
        return count != null && count > 0;
    }
}
