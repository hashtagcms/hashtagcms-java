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
                "AND group_name IS NOT NULL AND group_name != '' AND group_name LIKE ? ORDER BY group_name",
                (rs, rowNum) -> rs.getString(1), site, term);
    }

    
    
    protected void configure() {
        dataFields("id", "name", "value", "platform.name", "group_name", "updated_at");
        dataWith("platform");
        actionFields("edit", "delete");

        bindData("platforms", () -> platformRepository.findAll());
        bindData("siteGroups", () -> List.of("common", "social", "contact", "meta", "config"));
    }

    @PostMapping("/save")
    public String store(@RequestParam Map<String, Object> request, Model model) {
        var validation = validator.validate(request, Map.of(
                "name", "required|max:100",
                "group_name", "required|max:100"
        ));
        if (validation.fails()) return validationError(validation, request, model);

        Map<String, Object> saveData = pick(request, "id", "name", "value", "group_name", "platform_id", "is_public", "site_id");
        if ("1".equals(String.valueOf(request.get("convert_camelcase"))) || "true".equalsIgnoreCase(String.valueOf(request.get("convert_camelcase")))) {
            String rawName = String.valueOf(saveData.get("name"));
            saveData.put("name", toCamelCase(rawName));
        }

        Long userId = (viewRenderer != null && viewRenderer.getUser() != null) ? viewRenderer.getUser().getId() : 1L;
        boolean isCreate = !request.containsKey("id") || "0".equals(String.valueOf(request.get("id"))) || String.valueOf(request.get("id")).isBlank();
        if (isCreate) saveData.put("insert_by", userId);
        saveData.put("update_by", userId);

        return saveEntityData(request, saveData, model);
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
