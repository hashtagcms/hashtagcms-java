package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.cmsmodel.ModuleWrapper;
import org.hashtagcms.admin.util.HashtagCmsValidator;
import org.hashtagcms.common.web.HashtagAdminController;
import org.hashtagcms.admin.service.ViewRenderer;
import org.hashtagcms.core.model.Module;
import org.hashtagcms.core.repo.jparepos.SiteRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import org.hashtagcms.core.model.Site;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Default {@code /module} admin controller.
 * Registered as an overridable default bean in {@code AdminAutoConfiguration}.
 */
@HashtagAdminController
@RequestMapping("/module")
public class ModuleController extends BaseController<Module, Long> {

    private static final Logger LOG = LoggerFactory.getLogger(ModuleController.class);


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

    /** PHP {@code ModuleController::store} rules (the kit form posts JSON). */
    static final Map<String, String> RULES = Map.of(
            "site_id", "required|numeric",
            "name", "required|max:60",
            "alias", "required|max:60",
            "linked_module", "max:60",
            "view_name", "required|max:200",
            "data_type", "required",
            "service_params", "max:255",
            "cache_group", "max:100");

    /** The columns the form saves, as in PHP. */
    private static final String[] FIELDS = {
            "name", "alias", "view_name", "service_params", "data_type", "method_type", "is_mandatory",
            "data_handler", "data_key_map", "description", "cache_group", "individual_cache", "shared",
            "is_seo_module", "headers", "query_statement", "query_as", "linked_module", "live_edit", "site_id"};

    /**
     * Saves a module from the kit's module creator, which posts JSON and expects JSON back: 400
     * {@code {errors:{field:[message]}}} when invalid, otherwise {@code {id, isSaved, backURL}}.
     * Mirrors PHP: the alias is unique per site, upper case with underscores; the view name is
     * kebab case; spaces are removed from the data type; "update in all sites" writes the module to
     * every site by alias, unless an edit changed the alias.
     */
    @PostMapping("/save")
    @org.springframework.web.bind.annotation.ResponseBody
    public ResponseEntity<?> store(@RequestParam(required = false) Map<String, Object> formParams,
                                   @RequestBody(required = false) Map<String, Object> bodyParams) {
        Map<String, Object> request = new HashMap<>(bodyParams != null && !bodyParams.isEmpty() ? bodyParams
                : (formParams != null ? formParams : Map.of()));

        Map<String, List<String>> errors = new LinkedHashMap<>();
        validator.validate(request, RULES).getErrors().forEach((k, v) -> errors.put(k, List.of(v)));
        String alias = alias(request.get("alias"));
        Long siteId = errors.containsKey("site_id") ? null : Long.valueOf(request.get("site_id").toString().trim());
        boolean isEdit = isEdit(request);
        Long id = isEdit ? parseId(request) : null;
        if (!errors.containsKey("alias") && siteId != null && aliasTaken(siteId, alias, id)) {
            errors.put("alias", List.of("The alias has already been taken."));
        }
        if (!errors.isEmpty()) {
            // "errors" as PHP sends it; "message" fills the kit's error box beside the save button
            String message = String.join(" ", errors.values().stream().map(l -> l.get(0)).toList());
            return ResponseEntity.badRequest().body(Map.of("errors", errors, "message", message));
        }

        Map<String, Object> saveData = new HashMap<>();
        for (String field : FIELDS) {
            if (request.containsKey(field)) saveData.put(field, request.get(field));
        }
        saveData.put("alias", alias);
        saveData.put("view_name", viewName(request.get("view_name")));
        saveData.put("data_type", request.get("data_type").toString().replace(" ", ""));
        saveData.put("site_id", siteId);
        sanitizeData(saveData);

        Object backUrl = request.getOrDefault("backURL", "");
        try {
            Long savedId;
            boolean syncAll = "1".equals(String.valueOf(request.get("update_inAllSites")))
                    || Boolean.TRUE.equals(request.get("update_inAllSites"));
            if (syncAll && !(isEdit && aliasChanged(id, alias))) {
                savedId = saveInAllSites(saveData, siteId);
            } else if (isEdit) {
                saveData(saveData, id);
                savedId = id;
            } else {
                savedId = saveDataWithLangReturningId(saveData, null);
            }
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("id", savedId);
            body.put("isSaved", true);
            body.put("backURL", backUrl);
            return ResponseEntity.ok(body);
        } catch (Exception e) {
            LOG.error("Error saving module: {}", e.getMessage(), e);
            return ResponseEntity.badRequest().body(Map.of("isSaved", false, "message", saveErrorMessage(e)));
        }
    }

    /** Writes the module to every site, matched by alias (PHP {@code updateOrCreate}); returns this site's id. */
    private Long saveInAllSites(Map<String, Object> saveData, Long currentSiteId) {
        Long currentId = null;
        for (Site site : siteRepository.findAll()) {
            Map<String, Object> data = new HashMap<>(saveData);
            data.put("site_id", site.getId());
            List<Long> existing = jdbcTemplate.queryForList(
                    "SELECT id FROM modules WHERE site_id = ? AND alias = ? AND deleted_at IS NULL ORDER BY id LIMIT 1",
                    Long.class, site.getId(), saveData.get("alias"));
            Long savedId;
            if (existing.isEmpty()) {
                savedId = saveDataWithLangReturningId(data, null);
            } else {
                savedId = existing.get(0);
                saveData(data, savedId);
            }
            if (site.getId() != null && site.getId().equals(currentSiteId)) currentId = savedId;
        }
        return currentId;
    }

    /** True when another live module of the site already uses this alias. */
    boolean aliasTaken(Long siteId, String alias, Long ownId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM modules WHERE site_id = ? AND alias = ? AND deleted_at IS NULL AND id <> ?",
                Integer.class, siteId, alias, ownId == null ? 0L : ownId);
        return count != null && count > 0;
    }

    private boolean aliasChanged(Long id, String alias) {
        List<String> current = jdbcTemplate.queryForList("SELECT alias FROM modules WHERE id = ?", String.class, id);
        return !current.isEmpty() && !alias.equals(current.get(0));
    }

    /** PHP {@code strtoupper(str_replace(" ", "_", alias))}. */
    static String alias(Object value) {
        return value == null ? null : value.toString().replace(" ", "_").toUpperCase(Locale.ROOT);
    }

    /** PHP {@code Str::kebab(strtolower(view_name))}. */
    static String viewName(Object value) {
        return kebabLower(value);
    }
}
