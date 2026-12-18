package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.baseoperations.ListingOperations;
import org.hashtagcms.admin.baseoperations.dto.ListingInfo;
import org.hashtagcms.core.eloquent.EloquentWrapper;
import org.hashtagcms.admin.config.AdminUiConfig;
import org.hashtagcms.admin.service.ViewRenderer;
import org.hashtagcms.support.config.DataWhere;
import org.hashtagcms.support.exceptions.CustomServiceException;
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
    private List<String> actionFields = new ArrayList<>();
    /**
     * Whether the module declared its action fields (PHP: the {@code $actionFields} property exists).
     * An undeclared list offers every action; a declared empty list offers none.
     */
    private boolean actionFieldsDeclared = false;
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

    /** Drops a site's cached config after a change to it (PHP {@code Site::clearConfigCache}). */
    @Autowired(required = false)
    private org.hashtagcms.core.repo.jparepos.CMSModulesRepository cmsModulesRepository;

    @Autowired(required = false)
    private org.hashtagcms.core.cache.SiteConfigCacheEvictor siteConfigCacheEvictor;

    @Autowired
    private ObjectMapper objectMapper;

    // ── DSL setters (used inside configure()) ─────────────────────────────────────

    protected void dataFields(String... fields) { this.dataFields = new ArrayList<>(List.of(fields)); }
    protected void dataFields(Object... fields) { this.dataFields = new ArrayList<>(List.of(fields)); }
    protected void dataFields(List<?> fields) { this.dataFields = new ArrayList<>(fields); }
    protected void dataWith(String... withs) { this.dataWith = List.of(withs); }
    protected void actionFields(String... actions) { setActionFields(List.of(actions)); }
    public void setActionFields(List<String> actions) {
        this.actionFields = actions == null ? new ArrayList<>() : actions;
        this.actionFieldsDeclared = actions != null;
    }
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

    /** The admin policy, for {@link #can(String)} and {@link #authorize(String)}. */
    @Autowired(required = false)
    private org.hashtagcms.admin.service.PermissionService permissionService;

    @Autowired(required = false)
    protected org.hashtagcms.admin.service.RequiredRecords requiredRecords;

    @Autowired(required = false)
    protected org.hashtagcms.core.storage.MediaStorageService mediaStorageService;

    /** Reads the table's own column order for the CSV download; optional so mock-built tests keep working. */
    @Autowired(required = false)
    private org.springframework.jdbc.core.JdbcTemplate csvJdbcTemplate;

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
                return withoutMediaPrefix(mediaStorageService.upload(module, file));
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
     * PHP parity: UploadManager strips config('hashtagcmsadmin.media.upload_path') + '/' ('media/'),
     * so the stored database path is '<module>/<year>/<month>/<filename>'.
     */
    private static String withoutMediaPrefix(String stored) {
        if (stored == null) return null;
        if (stored.startsWith("media/")) return stored.substring("media/".length());
        if (stored.startsWith("/media/")) return stored.substring("/media/".length());
        return stored;
    }

    /**
     * Uploads a JSON file (a festival's Lottie animation) as {@code <uuid>.json}, like PHP's
     * {@code upload($module, $file, null, true)}. Returns null when no file was sent; a file that is not
     * JSON throws {@link IllegalArgumentException} with a message for the save page.
     */
    protected String uploadJson(String module, org.springframework.web.multipart.MultipartFile file) {
        if (file == null || file.isEmpty()) return null;
        try {
            byte[] data = file.getBytes();
            org.hashtagcms.core.storage.MediaStorageService.assertJson(data);
            if (mediaStorageService != null) {
                return withoutMediaPrefix(mediaStorageService.uploadJson(module, data));
            }
            String mod = (module != null && !module.isBlank()) ? module.toLowerCase() : "general";
            java.time.LocalDate now = java.time.LocalDate.now();
            String folder = mod + "/" + now.getYear() + "/" + now.getMonth().name().toLowerCase() + "/";
            java.io.File dir = new java.io.File("uploads/media/" + folder);
            if (!dir.exists()) dir.mkdirs();
            String fileName = java.util.UUID.randomUUID() + ".json";
            java.nio.file.Files.write(new java.io.File(dir, fileName).toPath(), data);
            return folder + fileName;
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            log.error("Error uploading JSON file for module '{}': {}", module, e.getMessage(), e);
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
        this.basePath2  = org.hashtagcms.support.web.ContextPaths.join(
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
            return "redirect:" + org.hashtagcms.support.web.ContextPaths.join(uiConfig.getAdminPrefix(), moduleName);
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

    @org.springframework.web.bind.annotation.RequestMapping(value = {"/publish/{id}/{status}", "/publish/{id}", "/publish"},
            method = {org.springframework.web.bind.annotation.RequestMethod.GET, org.springframework.web.bind.annotation.RequestMethod.POST})
    public org.springframework.http.ResponseEntity<Object> publish(
            @org.springframework.web.bind.annotation.PathVariable(required = false) ID id,
            @org.springframework.web.bind.annotation.PathVariable(required = false) Byte status,
            @RequestParam(value = "id", required = false) ID queryId,
            @RequestParam(value = "status", required = false) Byte queryStatus,
            @RequestParam(value = "page", defaultValue = "1") Long page) {
        ID targetId = id != null ? id : queryId;
        if (!moduleAllows("publish")) {
            return org.springframework.http.ResponseEntity.status(org.springframework.http.HttpStatus.FORBIDDEN)
                    .body(Map.of("id", String.valueOf(targetId), "success", false, "message", "This module does not publish records."));
        }
        Optional<Byte> targetStatus = Optional.ofNullable(status != null ? status : queryStatus);
        return addEditOperations.publish(listingInfo, targetId, targetStatus, page, userOperations.getUserId());
    }

    @org.springframework.web.bind.annotation.RequestMapping(
            value = {"/destroy/{id}", "/destroy"},
            method = {org.springframework.web.bind.annotation.RequestMethod.DELETE, org.springframework.web.bind.annotation.RequestMethod.POST}
    )
    public org.springframework.http.ResponseEntity<?> delete(
            @org.springframework.web.bind.annotation.PathVariable(required = false) ID id,
            @RequestParam(value = "id", required = false) ID queryId) {
        ID targetId = id != null ? id : queryId;
        if (!moduleAllows("delete")) {
            return org.springframework.http.ResponseEntity.status(org.springframework.http.HttpStatus.FORBIDDEN)
                    .body(Map.of("id", String.valueOf(targetId), "success", false, "message", "This module does not delete records."));
        }
        String denied = requiredRecordDenied(targetId);
        if (denied == null) denied = deleteDenied(targetId);
        if (denied != null) {
            return org.springframework.http.ResponseEntity.status(org.springframework.http.HttpStatus.FORBIDDEN)
                    .body(Map.of("id", String.valueOf(targetId), "success", false, "message", denied));
        }
        return deleteOperations.delete(listingInfo, targetId, userOperations.getUserId());
    }

    /** Records HashtagCMS can't run without (record 1, a site's defaults, hooks/themes in use, core admin modules). */
    protected String requiredRecordDenied(ID id) {
        if (requiredRecords == null || id == null || listingInfo == null || listingInfo.dataSourceClass() == null) return null;
        jakarta.persistence.Table table = listingInfo.dataSourceClass().getAnnotation(jakarta.persistence.Table.class);
        return table == null ? null : requiredRecords.deleteDenied(table.name(), id);
    }

    /** Why this record may not be deleted by the signed-in user, or null when it may (a module's own rule). */
    protected String deleteDenied(ID id) {
        return null;
    }

    /**
     * Whether the signed-in user may perform {@code action} (read, edit, delete, publish, download, or any
     * permission in the {@code permissions} table) on this module. PHP: {@code $this->can('download')}.
     */
    protected boolean can(String action) {
        return can(action, null);
    }

    /** {@link #can(String)} for one record: a contributor must own it, and module policies see it. */
    protected boolean can(String action, Object record) {
        Long userId = userOperations != null ? userOperations.getUserId() : null;
        return permissionService != null && permissionService.can(userId, moduleName, action, record);
    }

    /** Like {@link #can(String)}, but a refusal throws, which answers with a 403. PHP: {@code $this->authorize('download')}. */
    protected void authorize(String action) {
        authorize(action, null);
    }

    /** {@link #authorize(String)} for one record. */
    protected void authorize(String action, Object record) {
        if (!can(action, record)) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "You do not have permission to " + action + " " + moduleName + ".");
        }
    }

    /** The entity's fields as snake_case column names, superclass fields first (the order of the table). */
    static List<String> entityColumnOrder(Class<?> type) {
        java.util.Deque<Class<?>> chain = new java.util.ArrayDeque<>();
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) chain.push(c);
        List<String> names = new java.util.ArrayList<>();
        for (Class<?> c : chain) {
            for (java.lang.reflect.Field f : c.getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                String snake = f.getName().replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(java.util.Locale.ROOT);
                if (!names.contains(snake)) names.add(snake);
            }
        }
        return names;
    }

    /**
     * The table's columns in the order the database holds them, which is the order of PHP's CSV
     * ({@code id, zone_id, currency_id, iso_code, ...}). Falls back to the entity's field order, where a
     * {@code @JoinColumn} such as {@code zone_id} would come last.
     */
    private List<String> tableColumnOrder(Class<?> type) {
        List<String> fallback = entityColumnOrder(type);
        jakarta.persistence.Table table = type == null ? null : type.getAnnotation(jakarta.persistence.Table.class);
        if (csvJdbcTemplate == null || table == null || !table.name().matches("^\\w+$")) {
            return fallback;
        }
        try {
            List<String> names = csvJdbcTemplate.query("SELECT * FROM " + table.name() + " WHERE 1 = 0", rs -> {
                List<String> cols = new java.util.ArrayList<>();
                java.sql.ResultSetMetaData meta = rs.getMetaData();
                for (int i = 1; i <= meta.getColumnCount(); i++) {
                    cols.add(meta.getColumnLabel(i).toLowerCase(java.util.Locale.ROOT));
                }
                return cols;
            });
            return names == null || names.isEmpty() ? fallback : names;
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    /**
     * CSV of the module's records (PHP {@code Downloader::download}), for the listing's Download
     * button. Needs the {@code download} permission on the module (checked by the admin permission
     * interceptor through {@link org.hashtagcms.common.web.AdminAction}).
     */
    @org.hashtagcms.common.web.AdminAction("download")
    @GetMapping("/download")
    public org.springframework.http.ResponseEntity<?> download() {
        if (listingInfo == null) {
            return org.springframework.http.ResponseEntity.badRequest()
                    .body(Map.of("error", true, "message", "This module has nothing to download."));
        }
        String csv = org.hashtagcms.admin.baseoperations.CsvExport.toCsv(listingOperations.exportRows(listingInfo),
                listingInfo.dataWith(), tableColumnOrder(listingInfo.dataSourceClass()));
        String file = moduleName + "-" + java.time.LocalDate.now() + ".csv";
        return org.springframework.http.ResponseEntity.ok()
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + file + "\"")
                .contentType(org.springframework.http.MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(csv); // no byte order mark: PHP sends none, and it ends up inside the first header name
    }

    /**
     * PHP {@code Site::clearConfigCache($siteId)}: clears the cached site config of {@code siteId},
     * or of the admin's active site when it is null. Never fails the write that called it.
     */
    /** Fires CmsDataChanged for this module; optional so mock-built tests keep working. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    protected org.hashtagcms.admin.events.CmsEvents cmsEvents;

    /** Fires a {@code sorted} CmsDataChanged for this module, with the posted order as {@code data.order}. */
    protected void fireSorted(Object order) {
        if (cmsEvents == null) return;
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        data.put("order", order);
        cmsEvents.admin(org.hashtagcms.core.event.CmsDataChanged.SORTED, moduleName, null, data, null, null);
    }

    protected void clearSiteConfigCache(Long siteId) {
        if (siteConfigCacheEvictor == null) return;
        Long id = siteId != null ? siteId : (viewRenderer != null ? viewRenderer.getActiveAdminSiteId() : null);
        siteConfigCacheEvictor.clearConfigCache(id);
    }

    /** After a site's own row changes: its config plus the cached site lookups and page data. */
    protected void clearSiteCaches(Long siteId) {
        if (siteConfigCacheEvictor != null) siteConfigCacheEvictor.clearSiteCaches(siteId);
    }

    /**
     * Whether this module offers {@code action} at all (PHP {@code HasCrudOperations::moduleAllows}),
     * checked before any permission: a module that does not list {@code delete} in its action
     * fields can't be deleted from by URL. {@code publish} is offered when the listing shows
     * {@code publish_status} or the module lists {@code publish}. A module that never declared
     * its action fields offers every action (publish only when it has no listing either); one that
     * declared an empty list, such as the read-only CMS log, offers none, as in PHP.
     */
    protected boolean moduleAllows(String action) {
        if ("publish".equals(action)) {
            if (dataFields != null && dataFields.stream().anyMatch(f -> String.valueOf(f).contains("publish_status"))) {
                return true;
            }
            if (!actionFieldsDeclared) {
                return dataFields == null || dataFields.isEmpty();
            }
            return actionFields.contains("publish");
        }
        if (!actionFieldsDeclared) {
            return true;
        }
        return actionFields.contains(action);
    }

    // ── Save & View rendering (mirrors PHP common.saveinfo) ─────────────────────


    /**
     * Renders the PHP-style saveinfo view (Success or Error) with module title,
     * countdown timer, and navigation buttons ("Add New" & "Back to Listing").
     */
    public String renderSaveInfo(Map<String, Object> requestData, Model model, String error) {
        Map<String, Object> viewData = new HashMap<>();
        // The module's name as the admin menu shows it ("Module Property"), like PHP; else the controller name.
        String modName = this.moduleName != null ? capitalize(this.moduleName) : "Module";
        if (this.moduleName != null && cmsModulesRepository != null) {
            try {
                var module = cmsModulesRepository.findByControllerName(this.moduleName);
                if (module != null && module.getName() != null && !module.getName().isBlank()) {
                    modName = module.getName();
                }
            } catch (Exception ignored) {
                // keep the controller name
            }
        }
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
            return formWithErrors(requestData, model, saveErrorMessage(e));
        }
    }

    /** A {@code datetime-local} value ({@code 2026-12-05T10:30}) or {@code yyyy-MM-dd HH:mm[:ss]} as a Date; blank is null. */
    protected static java.util.Date parseDateTime(Object value) {
        if (value == null || value.toString().isBlank()) return null;
        String text = value.toString().trim().replace(' ', 'T');
        if (text.length() == 10) text = text + "T00:00";
        try {
            return java.sql.Timestamp.valueOf(java.time.LocalDateTime.parse(text));
        } catch (java.time.format.DateTimeParseException e) {
            throw new IllegalArgumentException("Invalid date: " + value);
        }
    }

    /**
     * Every value submitted for a multi-select (e.g. {@code platform_id} on the add form), without blanks
     * and the "0" placeholder; falls back to the single value in {@code request}.
     */
    protected List<String> submittedValues(String key, Map<String, Object> request) {
        List<String> values = new ArrayList<>();
        try {
            org.springframework.web.context.request.RequestAttributes attrs =
                    org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
            if (attrs instanceof org.springframework.web.context.request.ServletRequestAttributes sAttrs) {
                String[] all = sAttrs.getRequest().getParameterValues(key);
                if (all != null) values.addAll(java.util.Arrays.asList(all));
            }
        } catch (Exception ignored) {
            // no request bound: use the map
        }
        if (values.isEmpty() && request != null && request.get(key) != null) values.add(request.get(key).toString());
        values.removeIf(v -> v == null || v.isBlank() || "0".equals(v.trim()));
        return values.stream().map(String::trim).distinct().toList();
    }

    /**
     * PHP's {@code toCamelCase} in the property controllers: "my-key_name" is "myKeyName", "My Key" is
     * "myKey", and a value already in camel case only gets a lower-case first letter.
     */
    protected static String toCamelCase(String value) {
        if (value == null || value.isBlank()) return value;
        if (value.matches(".*[A-Z].*") && value.matches(".*[a-z].*") && !value.matches(".*[\\s\\-_].*")) {
            return Character.toLowerCase(value.charAt(0)) + value.substring(1);
        }
        String[] words = value.trim().split("[\\s\\-_]+");
        StringBuilder sb = new StringBuilder(words[0].toLowerCase(java.util.Locale.ROOT));
        for (int i = 1; i < words.length; i++) {
            String w = words[i].toLowerCase(java.util.Locale.ROOT);
            if (!w.isEmpty()) sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return sb.toString();
    }

    /**
     * PHP's image fields: an uploaded file replaces the stored path, and a ticked {@code <field>_deleted}
     * box empties it. Returns the new value, or null to leave the column as it is. A file type that is not
     * allowed throws {@link IllegalArgumentException} with a message for the save page.
     */
    protected String imageFieldValue(String module, org.springframework.web.multipart.MultipartFile file,
                                     String field, Map<String, Object> request) {
        String uploaded = upload(module, file);
        if (uploaded != null) return uploaded;
        Object deleted = lastSubmittedValue(field + "_deleted", request.get(field + "_deleted"));
        return deleted != null && !deleted.toString().isBlank() && !"0".equals(deleted.toString()) ? "" : null;
    }

    /**
     * PHP {@code Str::kebab(strtolower(value))}: lower case; a run of white space before a letter becomes
     * "-", any other white space goes ("Header Menu" is "header-menu", "fe/modern" stays as it is).
     */
    protected static String kebabLower(Object value) {
        if (value == null) return null;
        String lower = value.toString().toLowerCase(java.util.Locale.ROOT);
        if (lower.matches("[a-z]+")) return lower;
        return lower.replaceFirst("^[ \\t\\r\\n\\f\\x0B]+", "")
                .replaceAll("[ \\t\\r\\n\\f\\x0B]+(?=[a-z])", "-")
                .replaceAll("[ \\t\\r\\n\\f\\x0B]+", "");
    }

    /** The message shown on the save page; never null, so a failed save never reads as a success. */
    protected static String saveErrorMessage(Exception e) {
        String message = e.getMessage();
        return message != null && !message.isBlank() ? message : "Could not save (" + e.getClass().getSimpleName() + ")";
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
        return org.hashtagcms.support.config.Constants.DEFAULT_LANG_ID;
    }

    /** Save with lang and render saveinfo view. */
    public String saveWithLang(Map<String, Object> requestData,
                               Map<String, Object> entityData,
                               Map<String, Object> langData,
                               Model model) {
        // Controllers often build langData with Map.of(); ensureLangId adds to it.
        langData = langData == null ? null : new HashMap<>(langData);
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
            return formWithErrors(requestData, model, saveErrorMessage(e));
        }
    }

    /** Helper for formatting validation errors into the saveinfo view. */
    public String validationError(org.hashtagcms.admin.util.HashtagCmsValidator.ValidationResult validation,
                                  Map<String, Object> requestData,
                                  Model model) {
        return formWithErrors(requestData, model, validation.getErrors());
    }

    /**
     * PHP parity (QA 2026-12-07, J5): a failed save goes back to the add/edit form with the errors listed and what
     * was typed kept, instead of a separate error page that loses the input. The layout shows {@code formErrors}
     * above the form and puts {@code oldInput} back into the fields by name.
     */
    @SuppressWarnings("unchecked")
    protected String formWithErrors(Map<String, Object> requestData, Model model, Map<String, String> errors) {
        Map<String, Object> old = new java.util.LinkedHashMap<>();
        if (requestData != null) {
            requestData.forEach((k, v) -> {
                String key = k == null ? "" : k.toLowerCase();
                if (key.isEmpty() || key.contains("password") || key.startsWith("_csrf") || key.equals("_token")) return;
                // A ticked checkbox posts its hidden "0" and then "1": keep every value, or it comes back unticked.
                String[] posted = submittedParameterValues(k);
                if (posted != null && posted.length > 1) {
                    old.put(k, java.util.List.of(posted));
                } else if (v == null || v instanceof String || v instanceof Number || v instanceof Boolean) {
                    old.put(k, v);
                } else if (v instanceof java.util.Collection<?> c) {
                    old.put(k, new java.util.ArrayList<>(c.stream().map(String::valueOf).toList()));
                } else if (v.getClass().isArray() && v instanceof Object[] arr) {
                    old.put(k, java.util.Arrays.stream(arr).map(String::valueOf).toList());
                }
            });
        }
        model.addAttribute("formErrors", new java.util.ArrayList<>(errors.values()));
        model.addAttribute("formErrorFields", new java.util.ArrayList<>(errors.keySet()));
        // PHP shape ($errors->messages()): field -> messages, for error-handler.js to show each one under its field.
        Map<String, java.util.List<String>> byField = new java.util.LinkedHashMap<>();
        errors.forEach((field, message) -> byField.put(field, java.util.List.of(String.valueOf(message))));
        model.addAttribute("formErrorMessages", byField);
        model.addAttribute("oldInput", old);
        ID id = null;
        try {
            id = isEdit(requestData) ? parseId(requestData) : null;
        } catch (Exception ignored) {
            // not a usable id: show the add form
        }
        try {
            return form(id, model);
        } catch (Exception e) {
            log.warn("Could not re-render the {} form with errors: {}", moduleName, e.getMessage());
            return renderSaveInfo(requestData, model, String.join("<br/>", errors.values()));
        }
    }

    /** Every value the current request posted for {@code key}, or null when there is no request. */
    private static String[] submittedParameterValues(String key) {
        try {
            org.springframework.web.context.request.RequestAttributes attrs =
                    org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
            if (attrs instanceof org.springframework.web.context.request.ServletRequestAttributes sAttrs) {
                return sAttrs.getRequest().getParameterValues(key);
            }
        } catch (Exception ignored) {
            // no request bound
        }
        return null;
    }

    protected String formWithErrors(Map<String, Object> requestData, Model model, String error) {
        return formWithErrors(requestData, model, Map.of("_save", error));
    }

    /** Save with lang (JSON response helper). */
    protected org.springframework.http.ResponseEntity<?> saveWithLang(Map<String, Object> requestData,
                                                                      Map<String, Object> entityData,
                                                                      Map<String, Object> langData) {
        langData = langData == null ? null : new HashMap<>(langData);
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

    /** Like {@link #saveDataWithLang} but returns the saved record's id (the new id on insert). */
    @SafeVarargs
    protected final ID saveDataWithLangReturningId(Map<String, Object> data, Map<String, Object> langData, ID... id) {
        return addEditOperations.saveDataAll(listingInfo, data, langData, null, null, id != null && id.length > 0 ? id[0] : null);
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
    protected Object lastSubmittedValue(String key, Object fallback) {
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

    /** The id of the record being edited, or null for a new one: what {@code Rule.unique(...).ignore(...)} takes. */
    protected ID editingId(Map<String, Object> data) {
        return isEdit(data) ? parseId(data) : null;
    }

    /** A submitted number as a Long, or null when it is missing or not a whole number (its own rule reports that). */
    protected static Long longOrNull(Object value) {
        if (value == null) return null;
        try {
            return Long.valueOf(value.toString().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    protected String capitalize(String s) {
        if (s == null || s.isEmpty()) return s;
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

}
