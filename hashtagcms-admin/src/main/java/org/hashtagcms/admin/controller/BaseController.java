package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.baseoperations.ListingOperations;
import org.hashtagcms.admin.baseoperations.dto.ListingInfo;
import org.hashtagcms.core.eloquent.EloquentWrapper;
import org.hashtagcms.admin.config.AdminUiConfig;
import org.hashtagcms.admin.service.ViewRenderer;
import org.hashtagcms.core.config.DataWhere;
import org.hashtagcms.core.exceptions.CustomServiceException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import jakarta.servlet.http.HttpServletRequest;
import org.hashtagcms.common.web.HashtagAdminController;
import lombok.Getter;
import lombok.Setter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import lombok.extern.slf4j.Slf4j;

import java.util.*;
import java.util.function.Supplier;

@Slf4j
@Getter
public abstract class BaseController<T, ID> {

    @Autowired
    private AdminUiConfig uiConfig;


    /**
     * Configuration fields initialized by the child controller to define
     * data sourcing, UI behavior, and API response structures.
     */

    /** The primary domain entity (e.g., Country, Site) acting as the base data source. */
    protected EloquentWrapper<T>             dataSource;

    // Listing configuration (set by subclasses in configure())
    @Setter private List<Object> dataFields = new ArrayList<>();
    @Setter private List<String> dataWith   = new ArrayList<>();
    @Setter private List<String> actionFields = new ArrayList<>();
    @Setter private List<Map<String, Object>> moreActions = new ArrayList<>();
    @Setter private List<Map<String, Object>> moreActionBarItems = new ArrayList<>();
    @Setter private List<DataWhere> dataWhere = new ArrayList<>();
    @Setter private Map<String, Supplier<Object>> bindData = new HashMap<>();
    @Setter private Map<String, Supplier<Object>> extraData = new HashMap<>();
    @Setter private long minResults = -1L;   // hide delete if count <= minResults

    /** Name of the module. */
    protected String      moduleName;

    /** Name of the module. */
    protected String      basePath2;

    @Autowired
    protected ViewRenderer viewRenderer;

    @Autowired
    private ObjectMapper objectMapper;

    // ── DSL setters (used inside configure()) ─────────────────────────────────────

    protected void dataFields(String... fields) { this.dataFields = new ArrayList<>(List.of(fields)); }
    protected void dataFields(Object... fields) { this.dataFields = new ArrayList<>(List.of(fields)); }
    protected void dataFields(List<?> fields) { this.dataFields = new ArrayList<>(fields); }
    protected void dataWith(String... withs) { this.dataWith = List.of(withs); }
    protected void actionFields(String... actions) { this.actionFields = List.of(actions); }
    protected void minResults(long min) { this.minResults = min; }
    protected void dataWhere(DataWhere... wheres) { this.dataWhere = List.of(wheres); }
    protected void moreActions(List<Map<String, Object>> actions) { this.moreActions = actions; }
    protected void moreActionBarItems(List<Map<String, Object>> items) { this.moreActionBarItems = items; }
    protected void bindData(String key, Supplier<Object> supplier) { this.bindData.put(key, supplier); }
    protected void extraData(String key, Supplier<Object> supplier) { this.extraData.put(key, supplier); }
    protected void editView(String editView) { this.editView = editView; }
    protected void listView(String listView) { this.listView = listView; }
    protected void showAddButton(boolean showAddButton) { this.showAddButton = showAddButton; }

    @Setter protected String editView;
    @Setter protected String listView;
    @Setter protected boolean showAddButton = true;

    /**
     * Classes providing CMS Operations - list, search, add/edit, delete.
     */
    @Autowired
    private ListingOperations<T, ID> listingOperations;

    @Autowired
    private org.hashtagcms.admin.baseoperations.AddEditOperations<T, ID> addEditOperations;

    @Autowired
    private org.hashtagcms.admin.baseoperations.DeleteOperations<T, ID> deleteOperations;

    @Autowired
    private org.hashtagcms.admin.baseoperations.UserOperations userOperations;

    @Autowired(required = false)
    protected org.hashtagcms.core.storage.MediaStorageService mediaStorageService;

    /**
     * Upload a file for a module (mirrors PHP BaseAdminController UploadManager trait).
     *
     * @param module CMS module identifier (e.g. "gallery", "site", "festival", "theme")
     * @param file the uploaded file
     * @return path of the stored file relative to media root (e.g. "gallery/2026/september/filename.png"), matching PHP UploadManager parity
     */
    protected String upload(String module, org.springframework.web.multipart.MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return null;
        }
        try {
            if (mediaStorageService != null) {
                String stored = mediaStorageService.upload(module, file);
                // PHP parity: UploadManager strips config('hashtagcmsadmin.media.upload_path') + '/' ('media/')
                // so the stored database path is '<module>/<year>/<month>/<filename>'
                if (stored != null) {
                    if (stored.startsWith("media/")) {
                        stored = stored.substring("media/".length());
                    } else if (stored.startsWith("/media/")) {
                        stored = stored.substring("/media/".length());
                    }
                }
                return stored;
            } else {
                String mod = (module != null && !module.isBlank()) ? module.toLowerCase() : "general";
                java.time.LocalDate now = java.time.LocalDate.now();
                String year = String.valueOf(now.getYear());
                String month = now.getMonth().name().toLowerCase();
                String uploadDir = "uploads/media/" + mod + "/" + year + "/" + month + "/";
                java.io.File dir = new java.io.File(uploadDir);
                if (!dir.exists()) dir.mkdirs();
                String safeName = org.hashtagcms.core.storage.MediaStorageService.sanitizeFilename(file.getOriginalFilename());
                org.hashtagcms.core.storage.MediaStorageService.assertAllowed(
                        safeName, org.hashtagcms.core.storage.MediaStorageService.DEFAULT_ALLOWED_EXTENSIONS);
                String fileName = System.currentTimeMillis() + "_" + safeName;
                file.transferTo(new java.io.File(dir, fileName));
                return mod + "/" + year + "/" + month + "/" + fileName;
            }
        } catch (IllegalArgumentException e) {
            throw e; // file type not allowed: report it instead of silently skipping the file
        } catch (Exception e) {
            log.error("Error uploading file for module '{}': {}", module, e.getMessage(), e);
            return null;
        }
    }

    /**
     * Template Inputs for Operations.
     */
    private ListingInfo<T> listingInfo;

    /**
     * Constructor
     * @param dataSource
     */
    protected BaseController() {
    }

    protected BaseController(EloquentWrapper<T> dataSource) {
        this.dataSource = dataSource;
    }

    @PostConstruct
    private void init() {
        configure();    // subclass sets config fields via DSL

        String path = this.getClass().getAnnotation(RequestMapping.class).value()[0];
        this.moduleName = path.startsWith("/") ? path.substring(1) : path;
        this.basePath2  = org.hashtagcms.core.web.ContextPaths.join(
                uiConfig.getContextPath(), uiConfig.getAdminPrefix(), path);

        if (dataSource == null) {
            return;
        }

        // construct input for listing operations
        listingInfo = new ListingInfo<>(
                dataSource.getParentClass(),
                dataFields,
                dataWith,
                actionFields,
                dataWhere,
                extraData,
                basePath2,
                minResults,
                moreActions,
                moreActionBarItems,
                moduleName,
                dataSource
        );
    }

    /**
     * Subclasses override this to set their config — mirrors PHP's protected properties.
     *
     * <pre>
     * {@literal @}Override
     * protected void configure() {
     *     dataFields("id", "name", "updated_at");
     *     dataWith("lang");
     *     actionFields("edit", "delete");
     *     bindData("zones", () -> zoneRepository.findAll());
     * }
     * </pre>
     */
    protected void configure() { /* default: no-op */ }

    @GetMapping(value = {"","/", "/list"})
    public String index(HttpServletRequest req, Model model,
                         @RequestParam(value = "q", required = false) String query,
                         @RequestParam(value = "page", defaultValue = "1") Long page)
            throws tools.jackson.core.JacksonException {
        log.info(req.getRequestURI());
        if (query != null && !query.isBlank()) {
            return search(req, model, query, page);
        }
        Map<String, Object> response = listingOperations.indexV3(listingInfo, page);
        response.put("showAddButton", this.showAddButton);
        model.addAttribute("showAddButton", this.showAddButton);
        return viewRenderer.render(resolveListingView(), response, model);
    }

    @GetMapping("/search")
    public String search(HttpServletRequest req, Model model,
                         @RequestParam(value = "q", defaultValue = "") String query,
                         @RequestParam(value = "page", defaultValue = "1") Long page)
            throws tools.jackson.core.JacksonException {

        log.info(req.getRequestURI());
        Map<String, String> params;
        String trimmed = query != null ? query.trim() : "";
        if (trimmed.startsWith("{")) {
            try {
                params = objectMapper.readValue(trimmed, new TypeReference<>() {});
            } catch (Exception e) {
                try {
                    String decoded = java.net.URLDecoder.decode(trimmed, java.nio.charset.StandardCharsets.UTF_8);
                    params = objectMapper.readValue(decoded, new TypeReference<>() {});
                } catch (Exception ignored) {
                    params = new HashMap<>();
                    params.put("q", trimmed);
                }
            }
        } else {
            params = new HashMap<>();
            params.put("f", req.getParameter("f") != null ? req.getParameter("f") : "id");
            params.put("o", req.getParameter("o") != null ? req.getParameter("o") : "=");
            params.put("q", trimmed);
        }
        if (!params.containsKey("f") || params.get("f") == null || params.get("f").isBlank()) params.put("f", "id");
        if (!params.containsKey("o") || params.get("o") == null || params.get("o").isBlank()) params.put("o", "=");
        if (!params.containsKey("q")) params.put("q", "");

        Map<String, Object> response = listingOperations.searchV3(listingInfo, params, page);
        response.put("showAddButton", this.showAddButton);
        model.addAttribute("showAddButton", this.showAddButton);
        return viewRenderer.render(resolveListingView(), response, model);
    }

    protected String resolveListingView() {
        if (listView != null && !listView.isBlank()) {
            return viewRenderer.view(listView);
        }
        if (viewRenderer.viewExists(moduleName + "/listing")) {
            return viewRenderer.view(moduleName + "/listing");
        }
        return uiConfig.getCommonViewPath() + "/listing";
    }

    /**
     * Generic add/edit form — renders {theme}/{module}/addedit (theme from config).
     * {@code /create} mirrors the PHP add route (the admin UI's "Add New" button and
     * Laravel dispatch use {@code {controller}/create}); {@code /add} is kept as an alias.
     */
    @GetMapping(value = {"/create", "/add", "/edit/{id}"})
    public String form(@org.springframework.web.bind.annotation.PathVariable(required = false) ID id, Model model) {
        boolean canEdit = actionFields == null || actionFields.contains("edit");
        if ((!showAddButton && id == null) || (id != null && !canEdit)) {
            // Spring prefixes the context path to "redirect:/..." itself, so use the
            // context-relative path here (basePath2 already includes the context path).
            return "redirect:" + org.hashtagcms.core.web.ContextPaths.join(uiConfig.getAdminPrefix(), moduleName);
        }
        Map<String, Object> response = addEditOperations.createFormResponse(listingInfo, id, bindData);
        String targetView = (editView != null && !editView.isBlank()) ? editView : (moduleName + "/addedit");
        return viewRenderer.render(viewRenderer.view(targetView), response, model);
    }

    @GetMapping("/edit")
    public org.springframework.http.ResponseEntity<Map<String, Object>> editJson(@RequestParam("id") ID id) {
        Map<String, Object> response = addEditOperations.createEditJsonResponse(listingInfo, id, bindData);
        return org.springframework.http.ResponseEntity.ok(response);
    }

    /**
     * PHP-parity: {@code BaseAdminController::getById} — returns a single record
     * (with its configured {@code dataWith} relations) wrapped as
     * {@code {"results": <record>}}, or an empty {@code results} when nothing matches.
     * Called generically by {@code AjaxController.getInfo} to serve any model's record.
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> getByIdData(Object rawId) {
        Map<String, Object> response = new HashMap<>();
        ID id = null;
        if (rawId != null && !String.valueOf(rawId).isBlank()) {
            try {
                id = (rawId instanceof Number n)
                        ? (ID) Long.valueOf(n.longValue())
                        : (ID) Long.valueOf(String.valueOf(rawId).trim());
            } catch (NumberFormatException ignored) { /* leave id null -> empty results */ }
        }
        Object entity = (id != null) ? addEditOperations.getEditData(listingInfo, id) : null;
        response.put("results", entity != null ? entity : Collections.emptyList());
        return response;
    }

    @GetMapping(value = {"/publish/{id}/{status}", "/publish/{id}", "/publish"})
    public org.springframework.http.ResponseEntity<Object> publish(
            @org.springframework.web.bind.annotation.PathVariable(required = false) ID id,
            @org.springframework.web.bind.annotation.PathVariable(required = false) Byte status,
            @RequestParam(value = "id", required = false) ID queryId,
            @RequestParam(value = "status", required = false) Byte queryStatus,
            @RequestParam(value = "page", defaultValue = "1") Long page) {
        ID targetId = id != null ? id : queryId;
        Optional<Byte> targetStatus = Optional.ofNullable(status != null ? status : queryStatus);
        return addEditOperations.publish(listingInfo, targetId, targetStatus, page, userOperations.getUserId());
    }

    @org.springframework.web.bind.annotation.RequestMapping(
            value = {"/destroy/{id}", "/destroy"},
            method = {org.springframework.web.bind.annotation.RequestMethod.DELETE, org.springframework.web.bind.annotation.RequestMethod.GET}
    )
    public org.springframework.http.ResponseEntity<?> delete(
            @org.springframework.web.bind.annotation.PathVariable(required = false) ID id,
            @RequestParam(value = "id", required = false) ID queryId) {
        ID targetId = id != null ? id : queryId;
        return deleteOperations.delete(listingInfo, targetId, userOperations.getUserId());
    }

    // ── Save & View rendering (mirrors PHP common.saveinfo) ─────────────────────


    /**
     * Renders the PHP-style saveinfo view (Success or Error) with module title,
     * countdown timer, and navigation buttons ("Add New" & "Back to Listing").
     */
    public String renderSaveInfo(Map<String, Object> requestData, Model model, String error) {
        Map<String, Object> viewData = new HashMap<>();
        String modName = this.moduleName != null ? capitalize(this.moduleName) : "Module";
        viewData.put("moduleName", modName);

        String backUrl = requestData != null && requestData.get("backURL") != null
                && !requestData.get("backURL").toString().isBlank()
                ? requestData.get("backURL").toString()
                : (this.basePath2 != null ? this.basePath2 : "");
        viewData.put("backURL", backUrl);

        String createUrl = (this.basePath2 != null ? this.basePath2 : "") + "/create";
        viewData.put("createURL", createUrl);

        if (error != null) {
            viewData.put("error", error);
            viewData.put("isSaved", Map.of("status", 400, "message", error));
        } else {
            viewData.put("isSaved", true);
        }

        String viewPath = "site".equalsIgnoreCase(this.moduleName) ? "site/saveinfo" : "common/saveinfo";
        return viewRenderer.render(viewRenderer.view(viewPath), viewData, model);
    }

    /** Save without lang and render saveinfo view. */
    public String saveEntityData(Map<String, Object> requestData,
                                 Map<String, Object> entityData,
                                 Model model) {
        try {
            if (isEdit(requestData)) {
                saveData(entityData, parseId(requestData));
            } else {
                saveData(entityData);
            }
            return renderSaveInfo(requestData, model, null);
        } catch (Exception e) {
            log.error("Error saving entity in {}: {}", moduleName, e.getMessage(), e);
            return renderSaveInfo(requestData, model, e.getMessage());
        }
    }

    protected void ensureLangId(Map<String, Object> requestData, Map<String, Object> langData) {
        if (langData == null) return;
        if (langData.containsKey("lang_id") && langData.get("lang_id") != null) return;
        Long langId = resolveSessionLanguageId(requestData);
        if (langId != null) {
            langData.put("lang_id", langId);
        }
    }

    private Long resolveSessionLanguageId(Map<String, Object> requestData) {
        try {
            org.springframework.web.context.request.RequestAttributes attrs = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
            if (attrs instanceof org.springframework.web.context.request.ServletRequestAttributes sAttrs) {
                jakarta.servlet.http.HttpSession session = sAttrs.getRequest().getSession(false);
                if (session != null) {
                    Object sLang = session.getAttribute("lang_id");
                    if (sLang == null) {
                        sLang = session.getAttribute("admin_language_id");
                    }
                    if (sLang instanceof Number n) {
                        return n.longValue();
                    } else if (sLang != null && !sLang.toString().isBlank()) {
                        return Long.valueOf(sLang.toString().trim());
                    }
                }
            }
        } catch (Exception ignored) {}

        if (requestData != null && !"site".equalsIgnoreCase(this.moduleName)) {
            Object rLang = requestData.get("lang_id");
            if (rLang instanceof Number n) {
                return n.longValue();
            } else if (rLang != null && !rLang.toString().isBlank()) {
                try {
                    return Long.valueOf(rLang.toString().trim());
                } catch (NumberFormatException ignored) {}
            }
        }
        return org.hashtagcms.core.config.Constants.DEFAULT_LANG_ID;
    }

    /** Save with lang and render saveinfo view. */
    public String saveWithLang(Map<String, Object> requestData,
                               Map<String, Object> entityData,
                               Map<String, Object> langData,
                               Model model) {
        try {
            ensureLangId(requestData, langData);
            sanitizeData(entityData);
            sanitizeData(langData);
            if (isEdit(requestData)) {
                saveDataWithLang(entityData, langData, parseId(requestData));
            } else {
                saveDataWithLang(entityData, langData);
            }
            return renderSaveInfo(requestData, model, null);
        } catch (Exception e) {
            log.error("Error saving entity with lang in {}: {}", moduleName, e.getMessage(), e);
            return renderSaveInfo(requestData, model, e.getMessage());
        }
    }

    /** Helper for formatting validation errors into the saveinfo view. */
    public String validationError(org.hashtagcms.admin.util.HashtagCmsValidator.ValidationResult validation,
                                  Map<String, Object> requestData,
                                  Model model) {
        String errorMsg = String.join("<br/>", validation.getErrors().values());
        return renderSaveInfo(requestData, model, errorMsg);
    }

    /** Save with lang (JSON response helper). */
    protected org.springframework.http.ResponseEntity<?> saveWithLang(Map<String, Object> requestData,
                                                                      Map<String, Object> entityData,
                                                                      Map<String, Object> langData) {
        ensureLangId(requestData, langData);
        sanitizeData(entityData);
        sanitizeData(langData);
        if (isEdit(requestData)) {
            saveDataWithLang(entityData, langData, parseId(requestData));
        } else {
            saveDataWithLang(entityData, langData);
        }
        return ok();
    }

    /** Save without lang (JSON response helper). */
    protected org.springframework.http.ResponseEntity<?> saveEntityData(Map<String, Object> requestData,
                                                                        Map<String, Object> entityData) {
        sanitizeData(entityData);
        if (isEdit(requestData)) {
            saveData(entityData, parseId(requestData));
        } else {
            saveData(entityData);
        }
        return ok();
    }

    protected void sanitizeData(Map<String, Object> data) {
        if (data == null) return;
        for (Map.Entry<String, Object> entry : data.entrySet()) {
            Object val = entry.getValue();
            if (val instanceof String s && s.trim().isEmpty()) {
                String key = entry.getKey();
                if ("target".equalsIgnoreCase(key) || "link_relation".equalsIgnoreCase(key)
                        || "markup_type".equalsIgnoreCase(key) || "direction".equalsIgnoreCase(key)
                        || "menu_type".equalsIgnoreCase(key) || "method_type".equalsIgnoreCase(key)) {
                    entry.setValue(null);
                }
            }
        }
    }

    @SafeVarargs
    public final void saveData(Map<String, Object> data, ID... id) {
        addEditOperations.saveDataAll(listingInfo, data, null, null, null, id != null && id.length > 0 ? id[0] : null);
    }

    @SafeVarargs
    public final void saveDataWithLang(Map<String, Object> data, Map<String, Object> langData, ID... id) {
        addEditOperations.saveDataAll(listingInfo, data, langData, null, null, id != null && id.length > 0 ? id[0] : null);
    }

    @SafeVarargs
    public final void saveDataWithLangAndSite(Map<String, Object> data, Map<String, Object> langData,
                                             Map<String, Object> siteData, ID... id) {
        addEditOperations.saveDataAll(listingInfo, data, langData, siteData, null, id != null && id.length > 0 ? id[0] : null);
    }

    @SafeVarargs
    public final void saveDataWithLangAndPlatform(Map<String, Object> data, Map<String, Object> langData,
                                                 Map<String, Object> platformData, ID... id) {
        addEditOperations.saveDataAll(listingInfo, data, langData, null, platformData, id != null && id.length > 0 ? id[0] : null);
    }

    protected Map<String, Object> pick(Map<String, Object> source, String... keys) {
        Map<String, Object> result = new HashMap<>();
        for (String key : keys) {
            if (source.containsKey(key)) result.put(key, lastSubmittedValue(key, source.get(key)));
        }
        return result;
    }

    /**
     * Checkbox fields render as a hidden input carrying the default (e.g. "0")
     * <b>followed</b> by a checkbox with the same {@code name} and value "1". When the
     * box is checked the browser submits <b>both</b> values, so the parameter arrives
     * with two values. Spring's {@code @RequestParam Map} keeps only the <b>first</b>
     * ("0"), which would silently drop every checked checkbox (publish_status, has_wap,
     * is_new, is_root_category, required_login, …). Matching PHP's {@code $_POST}
     * semantics, the <b>last</b> submitted value wins — so when the raw request carries
     * more than one value for a key, use the last one instead of the collapsed map value.
     */
    private Object lastSubmittedValue(String key, Object fallback) {
        try {
            org.springframework.web.context.request.RequestAttributes attrs =
                    org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
            if (attrs instanceof org.springframework.web.context.request.ServletRequestAttributes sAttrs) {
                String[] values = sAttrs.getRequest().getParameterValues(key);
                if (values != null && values.length > 1) {
                    return values[values.length - 1];
                }
            }
        } catch (Exception ignored) {
            // No active servlet request (e.g. unit test passing a plain map) — use fallback.
        }
        return fallback;
    }

    protected org.springframework.http.ResponseEntity<?> badRequest(Object errors) {
        return org.springframework.http.ResponseEntity.badRequest().body(errors);
    }

    protected org.springframework.http.ResponseEntity<?> ok() {
        return org.springframework.http.ResponseEntity.ok(Map.of("success", true, "message", "Data saved successfully"));
    }

    @SuppressWarnings("unchecked")
    protected ID parseId(Map<String, Object> data) {
        Object id = data.get("id");
        if (id instanceof Number n) {
            return (ID) Long.valueOf(n.longValue());
        }
        return (ID) Long.valueOf(String.valueOf(id));
    }

    protected boolean isEdit(Map<String, Object> data) {
        return "edit".equals(data.get("actionPerformed"));
    }

    protected String capitalize(String s) {
        if (s == null || s.isEmpty()) return s;
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

}
