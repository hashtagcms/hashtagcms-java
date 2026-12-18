package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.cmsmodel.CmsModuleWrapper;
import org.hashtagcms.admin.util.HashtagCmsValidator;
import org.hashtagcms.common.web.HashtagAdminController;
import org.hashtagcms.admin.service.ViewRenderer;
import org.hashtagcms.core.model.CMSModules;
import org.hashtagcms.core.repo.jparepos.CMSModulesRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Map;

/**
 * Default {@code /cmsmodule} admin controller.
 * Registered as an overridable default bean in {@code AdminAutoConfiguration}.
 */
@HashtagAdminController
@RequestMapping("/cmsmodule")
public class CmsmoduleController extends BaseController<CMSModules, Long> {



    @Autowired private CMSModulesRepository cmsModulesRepository;
    @Autowired private HashtagCmsValidator validator;

    public CmsmoduleController(CmsModuleWrapper cmsModuleWrapper) {
        super(cmsModuleWrapper);
    }

    @Autowired private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;
    @Autowired private org.springframework.context.ApplicationContext applicationContext;
    @Autowired private org.hashtagcms.admin.service.PermissionService permissionService;

    
    
    protected void configure() {
        dataFields("id", "name", "sub_title", "controller_name", "updated_at");
        actionFields("edit", "delete");

        bindData("cmsModules", () -> cmsModulesRepository.findAll());
        moreActionBarItems(java.util.List.of(
                java.util.Map.of(
                        "label", "Sort Modules",
                        "as", "icon",
                        "icon_css", "fa fa-sort",
                        "action", "cmsmodule/sort"
                )
        ));
    }

    @org.springframework.web.bind.annotation.GetMapping("/sort")
    public String sort(Model model) {
        var allModules = cmsModulesRepository.findAll(
                org.springframework.data.domain.Sort.by(org.springframework.data.domain.Sort.Direction.ASC, "position")
        );
        Map<String, Object> viewData = new java.util.HashMap<>();
        viewData.put("backURL", basePath2);
        viewData.put("data", allModules);
        viewData.put("fields", Map.of("id", "id", "label", "name"));
        viewData.put("moduleName", "CMS Module");
        viewData.put("controllerName", "cmsmodule");
        return viewRenderer.render(viewRenderer.view("common/sorting"), viewData, model);
    }

    @PostMapping("/updateIndex")
    @org.springframework.web.bind.annotation.ResponseBody
    public org.springframework.http.ResponseEntity<?> updateIndex(@org.springframework.web.bind.annotation.RequestBody Map<String, Object> payload) {
        Object rawData = payload.get("data");
        int count = 0;
        if (rawData instanceof java.util.List<?> list) {
            for (Object item : list) {
                if (item instanceof Map<?, ?> m) {
                    Object idObj = m.get("id");
                    Object posObj = m.get("position");
                    if (idObj != null && posObj != null) {
                        long id;
                        int pos;
                        try {
                            id = Long.parseLong(idObj.toString().trim());
                            pos = Integer.parseInt(posObj.toString().trim());
                        } catch (NumberFormatException e) {
                            continue; // not a row this list can hold: skipped, as PHP's (int) cast would not fail
                        }
                        count += jdbcTemplate.update("UPDATE cms_modules SET position = ? WHERE id = ?", pos, id);
                    }
                }
            }
        }
        clearSiteConfigCache(null);
        fireSorted(rawData);
        return org.springframework.http.ResponseEntity.ok(Map.of("isSaved", true, "indexUpdated", count, "affected", count));
    }

    /**
     * PHP-parity: {@code CmsmoduleController::create} — renders the module-creator UI
     * ({@code cmsmodule/add}) seeded with the list of DB tables and the parent CMS
     * modules, so a new admin module can be scaffolded from the panel.
     */
    @Override
    @org.springframework.web.bind.annotation.GetMapping(value = {"/create", "/add", "/edit/{id}"})
    public String form(@org.springframework.web.bind.annotation.PathVariable(required = false) Long id, Model model) {
        // Editing an existing CMS module uses the generic form; adding one opens the module
        // creator. Both routes live on this one method: a second @GetMapping("/create") next
        // to the inherited one made Spring reject the request as ambiguous.
        if (id != null) {
            return super.form(id, model);
        }
        return create(model);
    }

    public String create(Model model) {
        Map<String, Object> viewData = new java.util.HashMap<>();
        viewData.put("actionPerformed", "add");
        viewData.put("backURL", basePath2);
        viewData.put("allTables", getAllTables());
        viewData.put("cmsModules", cmsModulesRepository.findAll());
        viewData.put("moduleName", "CMS Module");
        viewData.put("controllerName", "cmsmodule");
        return viewRenderer.render(viewRenderer.view("cmsmodule/add"), viewData, model);
    }

    /**
     * PHP-parity: {@code CmsmoduleController::getFields} — returns the column names of a
     * DB table (used by the module-creator to pick data fields for the new module).
     */
    @org.springframework.web.bind.annotation.GetMapping("/getFields")
    @org.springframework.web.bind.annotation.ResponseBody
    public java.util.List<String> getFields(@RequestParam("table") String table) {
        if (table == null || !table.matches("[A-Za-z0-9_]+")) {
            return java.util.Collections.emptyList();
        }
        return jdbcTemplate.query(
                org.hashtagcms.core.db.SqlDialect.of(jdbcTemplate).listColumnsSql(),
                (rs, rowNum) -> rs.getString(1), table);
    }

    /**
     * PHP-parity: {@code CmsmoduleController::isControllerExists} — reports whether an
     * admin controller already exists for {@code name}. In Java the runtime-accurate
     * check is the Spring bean registry (bean {@code <name>Controller}); returns 1/0
     * (the module-creator checks {@code res.data === 1}).
     */
    @org.springframework.web.bind.annotation.GetMapping("/isControllerExists")
    @org.springframework.web.bind.annotation.ResponseBody
    public int isControllerExists(@RequestParam("name") String name) {
        if (name == null || name.isBlank()) return 0;
        String bean = Character.toLowerCase(name.charAt(0)) + name.substring(1) + "Controller";
        return applicationContext.containsBean(bean) ? 1 : 0;
    }

    /**
     * PHP-parity: {@code CmsmoduleController::createModule} — validates and persists the
     * new module's {@code cms_modules} record (so it registers in the admin menu).
     *
     * <p>Note: PHP additionally invokes Artisan ({@code cms:controller/model/validator})
     * to scaffold source files at runtime. A compiled JVM cannot hot-load new
     * controllers/entities, so source scaffolding is handled by the {@code cms:module}
     * CLI generator followed by a rebuild; this endpoint creates the module record.</p>
     */
    @PostMapping("/createModule")
    @org.springframework.web.bind.annotation.ResponseBody
    public org.springframework.http.ResponseEntity<?> createModule(
            @RequestParam(required = false) Map<String, Object> formParams,
            @org.springframework.web.bind.annotation.RequestBody(required = false) Map<String, Object> bodyParams) {
        // The kit's module creator posts JSON; a plain form post still works.
        Map<String, Object> request = new java.util.HashMap<>(bodyParams != null && !bodyParams.isEmpty() ? bodyParams
                : (formParams != null ? formParams : Map.of()));
        Long userId = (viewRenderer != null && viewRenderer.getUser() != null) ? viewRenderer.getUser().getId() : 1L;
        if (userId != null && !permissionService.can(userId, "cmsmodule", "edit")) {
            return org.springframework.http.ResponseEntity.status(org.springframework.http.HttpStatus.FORBIDDEN)
                    .body(Map.of("created", 0, "message", "Access Denied"));
        }

        var validation = validator.validate(request, Map.of(
                "name", "required|max:255",
                "controller_name", "required|max:255",
                "sub_title", "required|max:100"
        ));
        if (validation.fails()) {
            return org.springframework.http.ResponseEntity.badRequest()
                    .body(Map.of("created", 0, "errors", validation.getErrors()));
        }

        String controllerName = String.valueOf(request.get("controller_name"));
        if (cmsModulesRepository.findByControllerName(controllerName) != null) {
            return org.springframework.http.ResponseEntity.badRequest()
                    .body(Map.of("created", 0, "message", "A module with controller '" + controllerName + "' already exists"));
        }

        Map<String, Object> saveData = pick(request, "name", "sub_title", "controller_name", "parent_id", "icon_css", "list_view_name", "edit_view_name");
        Object parent = saveData.get("parent_id");
        saveData.put("parent_id", (parent == null || String.valueOf(parent).isBlank()) ? 0 : parent);
        saveData.put("position", cmsModulesRepository.count() + 1);
        saveData.put("insert_by", userId);
        saveData.put("update_by", userId);

        try {
            saveData(saveData);
        } catch (Exception e) {
            return org.springframework.http.ResponseEntity.badRequest().body(Map.of("created", 0, "message", e.getMessage()));
        }
        return org.springframework.http.ResponseEntity.ok(Map.of(
                "created", Map.of("controller_name", controllerName, "name", String.valueOf(request.get("name"))),
                "note", "Module record created. Generate its Java sources with `cms:module " + controllerName + "` and rebuild to activate."));
    }

    /**
     * DB table names for the module-creator's table pickers
     * (PHP: {@code CmsModule::getAllTables}).
     */
    private java.util.List<String> getAllTables() {
        try {
            return jdbcTemplate.query(
                    org.hashtagcms.core.db.SqlDialect.of(jdbcTemplate).listTablesSql(false),
                    (rs, rowNum) -> rs.getString(1));
        } catch (Exception e) {
            return java.util.Collections.emptyList();
        }
    }

    @PostMapping("/save")
    public String store(@RequestParam Map<String, Object> request, Model model) {
        var validation = validator.validate(request, Map.of(
                "controller_name", "required|max:100",
                "menu_group", "max:50"
        ));
        if (validation.fails()) return validationError(validation, request, model);

        Map<String, Object> saveData = pick(request, "id", "name", "sub_title", "controller_name", "parent_id", "icon_css", "list_view_name", "edit_view_name", "menu_group");
        if (saveData.containsKey("menu_group") && String.valueOf(saveData.get("menu_group")).isBlank()) {
            saveData.put("menu_group", null); // empty = no section heading
        }
        Long userId = (viewRenderer != null && viewRenderer.getUser() != null) ? viewRenderer.getUser().getId() : 1L;
        boolean isCreate = !request.containsKey("id") || "0".equals(String.valueOf(request.get("id"))) || String.valueOf(request.get("id")).isBlank();
        if (isCreate) saveData.put("insert_by", userId);
        saveData.put("update_by", userId);

        return saveEntityData(request, saveData, model);
    }
}
