package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.util.validation.Rule;
import org.hashtagcms.admin.util.AdminMessages;
import tools.jackson.databind.ObjectMapper;
import org.hashtagcms.admin.util.HashtagCmsValidator;
import org.hashtagcms.support.exceptions.ResourceNotFoundException;
import org.hashtagcms.core.eloquent.scope.LangScope;
import org.hashtagcms.core.model.*;
import org.hashtagcms.core.model.Currency;
import org.hashtagcms.core.model.Module;
import org.hashtagcms.core.repo.jparepos.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.*;

import org.hashtagcms.common.web.HashtagAdminController;
import org.hashtagcms.admin.service.ViewRenderer;

import org.hashtagcms.admin.cmsmodel.SiteWrapper;

/**
 * Default {@code /site} admin controller. Registered as an overridable
 * default bean (see {@code AdminAutoConfiguration}) under the bean name
 * {@code siteController}: a consuming app that declares its own bean named
 * {@code siteController} (typically extending {@link BaseController}) replaces
 * this one entirely — the Laravel "publish &amp; override" behaviour.
 */
@HashtagAdminController
@RequestMapping("/site")
public class SiteController extends BaseController<Site, Long> {



    @Autowired private HashtagCmsValidator validator;
    @Autowired(required = false) private org.springframework.transaction.PlatformTransactionManager transactionManager;
    @Autowired private ObjectMapper mapper;
    @Autowired private SiteRepository siteRepository;
    @Autowired private LangRepository langRepository;
    @Autowired private CountryLangRepository countryLangRepository;
    @Autowired private PlatformRepository platformRepository;
    @Autowired private HookRepository hookRepository;
    @Autowired private CountryRepository countryRepository;
    @Autowired private ZoneRepository zoneRepository;
    @Autowired private CurrencyRepository currencyRepository;
    @Autowired private ModuleRepository moduleRepository;
    @Autowired private StaticModuleContentLangRepository staticModuleContentLangRepository;
    @Autowired private SitePropRepository sitePropRepository;
    @Autowired private ThemeRepository themeRepository;
    @Autowired private ModulePropsRepository modulePropsRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private org.hashtagcms.admin.baseoperations.UserOperations userOperations;
    @Autowired private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;
    @Autowired private org.hashtagcms.admin.service.SiteClonerService siteClonerService;
    @Autowired private org.hashtagcms.admin.jobs.BackgroundJobs backgroundJobs;
    @org.springframework.beans.factory.annotation.Value("${server.servlet.context-path:}") private String contextPath;
    @org.springframework.beans.factory.annotation.Value("${htcms.admin.prefix:/admin}") private String adminPrefix;

    private String getAdminPath() {
        return org.hashtagcms.support.web.ContextPaths.join(contextPath, adminPrefix != null ? adminPrefix : "/admin");
    }

    public SiteController() {
        super();
    }

    @Autowired
    public SiteController(SiteWrapper siteWrapper) {
        super(siteWrapper);
    }

    @Autowired(required = false) private org.hashtagcms.admin.service.SiteAccessGuard siteAccessGuard;

    /** Cloning reads one site and overwrites another, so the user must manage both. */
    /** PHP AdminAccess::canManageSite: a super-admin manages every site, others only the sites granted to them. */
    boolean canManageSite(Long siteId) {
        return siteAccessGuard == null || siteAccessGuard.canAccessSite(siteId);
    }

    /** PHP BaseAdminController::siteAccessDenied: the same 403 body. */
    static ResponseEntity<Map<String, Object>> siteAccessDenied() {
        return ResponseEntity.status(403).body(Map.of("error", true, "message", "You do not have access to this site."));
    }

    boolean canManageSites(Long sourceSiteId, Long targetSiteId) {
        return siteAccessGuard == null
                || (siteAccessGuard.canAccessSite(sourceSiteId) && siteAccessGuard.canAccessSite(targetSiteId));
    }

    @Override
    protected void configure() {
        dataFields("id", "lang.title as title", "name", "domain", "context");
        dataWith("lang");
        actionFields("edit", "delete");
        minResults(1L);
        bindData("languages", () -> langRepository.findAll());
        bindData("countries", () -> jdbcTemplate.queryForList(
                "SELECT c.id, COALESCE(cl.name, c.iso_code) as name FROM countries c LEFT JOIN country_langs cl ON c.id = cl.country_id AND cl.lang_id = ? WHERE c.deleted_at IS NULL ORDER BY name ASC",
                LangScope.currentLangId()));
        bindData("themes", () -> { Long sid = editedSiteId(); return sid == null ? List.of() : themeRepository.findThemeBySiteId(sid); });
        bindData("categories", () -> { Long sid = editedSiteId(); return sid == null ? List.of() : categoryRepository.findAllBySiteId(sid); });
        bindData("platforms", () -> platformRepository.findAll());
        bindData("currencies", () -> currencyRepository.findAll());
        moreActions(List.of(
                Map.of("label", "Site Settings", "icon_css", "fa fa-cogs",
                       "action", "settings", "action_append_field", "id")
        ));
        moreActionBarItems(List.of(
                Map.of("label", "Clone Site", "as", "icon",
                       "icon_css", "fa fa-copy", "action", "site/copysite")
        ));
    }

    @PostMapping("/save")
    public String store(@RequestParam Map<String, Object> request,
                        @RequestParam(value = "favicon", required = false) org.springframework.web.multipart.MultipartFile favicon,
                        Model model) {
        request = new java.util.HashMap<>(request);
        request.remove("favicon"); // only an uploaded file may set it

        // PHP: domain and context are unique among live sites.
        Map<String, Object> data = new java.util.HashMap<>(request);
        Map<String, String> messages = new java.util.HashMap<>();
        for (String column : List.of("domain", "context")) {
            String value = Objects.toString(request.get(column), "").trim();
            data.put(column, value);
            messages.put(column + ".unique", AdminMessages.get("admin.site_value_taken", column, value));
        }
        var validation = validator.validate(data, Map.of(
                "name",       "required|max:100",
                "domain",     List.of("required", "max:255", Rule.unique("sites").whereNull("deleted_at").ignore(editingId(request))),
                "context",    List.of("required", "max:40", Rule.unique("sites").whereNull("deleted_at").ignore(editingId(request))),
                "lang_title", "required|max:255"
        ), messages);
        if (validation.fails()) return validationError(validation, request, model); // each error under its field, like PHP

        Map<String, Object> saveData = pick(request,
                "name", "domain", "context", "id", "under_maintenance",
                "category_id", "theme_id", "lang_id", "platform_id", "country_id", "currency_id");

        saveData.putIfAbsent("under_maintenance", 0);
        saveData.putIfAbsent("category_id",       0);
        saveData.putIfAbsent("theme_id",           0);
        saveData.putIfAbsent("lang_id",            0);
        saveData.putIfAbsent("platform_id",        0);
        saveData.putIfAbsent("country_id",         0);
        saveData.putIfAbsent("currency_id",        0);

        Map<String, Object> langData = Map.of("title", request.get("lang_title"));

        // PHP: an uploaded favicon replaces the old one; the remove box empties it.
        try {
            String faviconPath = imageFieldValue("site", favicon, "favicon", request);
            if (faviconPath != null) saveData.put("favicon", faviconPath);
        } catch (IllegalArgumentException e) {
            return formWithErrors(request, model, Map.of("favicon", e.getMessage()));
        }

        Long userId = (viewRenderer != null && viewRenderer.getUser() != null) ? viewRenderer.getUser().getId() : 1L;
        boolean isCreate = !request.containsKey("id") || "0".equals(String.valueOf(request.get("id"))) || String.valueOf(request.get("id")).isBlank();
        if (isCreate) saveData.put("insert_by", userId);
        saveData.put("update_by", userId);

        String view = saveWithLang(request, saveData, langData, model);
        if (!isCreate) {
            try {
                clearSiteCaches(Long.valueOf(String.valueOf(request.get("id"))));
            } catch (NumberFormatException ignored) {
                // no id: nothing cached for this site yet
            }
        }
        return view;
    }

    // ── Settings panel ───────────────────────────────────────────────────────────

    @GetMapping({"/settings/{id}", "/settings/{id}/{tab}"})
    public String settings(@PathVariable Long id,
                          @PathVariable(required = false) String tab,
                          Model model) {

        Site site = siteRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("No site found with id: " + id));
        if (!canManageSite(id)) {
            throw new org.springframework.security.access.AccessDeniedException("You do not have access to this site.");
        }

        String selectedTab = (tab == null || tab.trim().isEmpty()) ? "platforms" : tab.trim();
        List<String> tabs = List.of(
                "Platforms", "Hooks", "Languages", "Zones", "Countries", "Currencies",
                "Modules", "Static Modules", "Module Properties", "Themes", "Categories", "Site Properties"
        );

        String activeTab = selectedTab.toLowerCase().replaceAll("\\s+", "");

        String adminPath = getAdminPath();
        List<Map<String, String>> tabData = new ArrayList<>();
        for (String t : tabs) {
            String cTab = t.toLowerCase().replaceAll("\\s+", "");
            tabData.add(Map.of(
                    "label", t,
                    "href", adminPath + "/site/settings/" + id + "/" + cTab
            ));
        }

        Object selectedData = null;
        Map<String, Object> allData = new HashMap<>();
        String viewName = "settings";


        switch (activeTab) {
            case "platforms" -> {
                allData.put("label", "Platforms");
                allData.put("data", platformRepository.findAll());
                selectedData = jdbcTemplate.queryForList(
                        "SELECT p.id, p.name FROM platforms p JOIN platform_site ps ON p.id = ps.platform_id WHERE ps.site_id = ? AND p.deleted_at IS NULL", id);
            }
            case "hooks" -> {
                allData.put("label", "Hooks");
                allData.put("data", hookRepository.findAll());
                selectedData = jdbcTemplate.queryForList(
                        "SELECT h.id, h.name FROM hooks h JOIN hook_site hs ON h.id = hs.hook_id WHERE hs.site_id = ? AND h.deleted_at IS NULL", id);
            }
            case "languages" -> {
                allData.put("label", "Languages");
                allData.put("data", langRepository.findAll());
                selectedData = jdbcTemplate.queryForList(
                        "SELECT l.id, l.name FROM langs l JOIN lang_site ls ON l.id = ls.lang_id WHERE ls.site_id = ? AND l.deleted_at IS NULL", id);
            }
            case "zones" -> {
                allData.put("label", "Zones");
                allData.put("data", zoneRepository.findAll());
                selectedData = jdbcTemplate.queryForList(
                        "SELECT z.id, z.name FROM zones z JOIN site_zone sz ON z.id = sz.zone_id WHERE sz.site_id = ? AND z.deleted_at IS NULL", id);
            }
            case "countries" -> {
                allData.put("label", "Countries");
                List<Map<String, Object>> countries = new ArrayList<>();
                for (Map<String, Object> r : jdbcTemplate.queryForList(
                        "SELECT c.id, c.iso_code, cl.name FROM countries c"
                                + " LEFT JOIN country_langs cl ON cl.country_id = c.id AND cl.lang_id = ?"
                                + " WHERE c.deleted_at IS NULL", LangScope.currentLangId())) {
                    Object name = r.get("name") != null ? r.get("name") : r.get("iso_code");
                    Map<String, Object> lang = new HashMap<>();
                    lang.put("country_id", r.get("id"));
                    lang.put("name", name);
                    Map<String, Object> row = new HashMap<>();
                    row.put("id", r.get("id"));
                    row.put("lang", lang);
                    countries.add(row);
                }
                countries.sort(Comparator.comparing(
                        m -> String.valueOf(((Map<?, ?>) m.get("lang")).get("name"))));
                allData.put("data", countries);
                selectedData = jdbcTemplate.queryForList(
                        "SELECT c.id, COALESCE(cl.name, c.iso_code) as name FROM countries c JOIN country_site cs ON c.id = cs.country_id LEFT JOIN country_langs cl ON c.id = cl.country_id AND (cl.lang_id = ? OR cl.lang_id IS NULL) WHERE cs.site_id = ? AND c.deleted_at IS NULL ORDER BY name ASC", LangScope.currentLangId(), id);
            }
            case "currencies" -> {
                allData.put("label", "Currency");
                allData.put("data", currencyRepository.findAll());
                selectedData = jdbcTemplate.queryForList(
                        "SELECT c.id, c.name FROM currencies c JOIN currency_site cs ON c.id = cs.currency_id WHERE cs.site_id = ? AND c.deleted_at IS NULL", id);
            }
            case "modules" -> {
                viewName = "copier";
                List<Module> mods = moduleRepository.findAllBySiteId(id);
                selectedData = mods;
                allData.put("label", "Modules");
                allData.put("data", Map.of("allSites", siteRepository.findAll()));
                allData.put("message", !mods.isEmpty()
                        ? "Below modules are already available in your site."
                        : "You can copy module from desired site. Choose site option, select and click on Add Selected.");
            }
            case "staticmodules" -> {
                viewName = "copier";
                List<StaticModuleContent> smc = staticModuleContentLangRepository.findAllBySiteIdAndLangId(id, LangScope.currentLangId());
                selectedData = smc;
                allData.put("label", "StaticModules");
                allData.put("data", Map.of("allSites", siteRepository.findAll()));
                allData.put("message", !smc.isEmpty()
                        ? "Below static modules are already available in your site."
                        : "You can copy static module from desired site. Choose site option, select and click on Add Selected.");
            }
            case "siteproperties" -> {
                viewName = "copier";
                List<SiteProp> sp = sitePropRepository.findBySiteId(id);
                selectedData = sp;
                allData.put("label", "SiteProperties");
                allData.put("data", Map.of("allSites", siteRepository.findAll()));
                allData.put("message", !sp.isEmpty()
                        ? "Below properties are already available in your site."
                        : "You can copy properties from desired site. Choose site option, select and click on Add Selected.");
            }
            case "moduleproperties" -> {
                viewName = "copier";
                List<Map<String, Object>> mp = jdbcTemplate.queryForList(
                        "SELECT mp.*, m.alias as module_alias FROM module_props mp JOIN modules m ON mp.module_id = m.id WHERE mp.site_id = ? AND mp.deleted_at IS NULL AND m.deleted_at IS NULL ORDER BY mp.module_id, mp.platform_id", id);
                selectedData = mp;
                allData.put("label", "ModuleProperties");
                allData.put("data", Map.of("allSites", siteRepository.findAll()));
                allData.put("message", !mp.isEmpty()
                        ? "Below properties are already available in your site."
                        : "You can copy properties from desired site. Choose site option, select and click on Add Selected.");
            }
            case "themes" -> {
                viewName = "copier";
                List<Theme> th = themeRepository.findThemeBySiteId(id);
                selectedData = th;
                allData.put("label", "Themes");
                allData.put("data", Map.of("allSites", siteRepository.findAll()));
                allData.put("message", !th.isEmpty()
                        ? "Below themes are already available in your site."
                        : "You can copy theme from desired site. Choose site option, select and click on Add Selected.");
            }
            case "categories" -> {
                viewName = "copier";
                List<Category> cats = categoryRepository.findAllBySiteIdAndLangId(id, LangScope.currentLangId());
                selectedData = categoriesWithLang(cats, LangScope.currentLangId());
                allData.put("label", "Categories");
                allData.put("data", Map.of("allSites", siteRepository.findAll()));
                allData.put("message", !cats.isEmpty()
                        ? "Below categories are already available in your site."
                        : "You can copy categories from desired site. Choose site option, select and click on Add Selected.");
            }
        }

        Map<String, Object> viewData = new HashMap<>();
        viewData.put("siteInfo", site);
        viewData.put("tabs", tabs);
        viewData.put("tabData", tabData);
        viewData.put("activeTab", activeTab);
        viewData.put("selectedData", selectedData);
        viewData.put("allData", allData);
        viewData.put("backURL", adminPath + "/site");
        viewData.put("title", "Sites - <small>Settings for <span class=\"ml-1 font-black text-green-600 tracking-widest underline\">" + site.getName() + "</span></small>");

        return viewRenderer.render(viewRenderer.view("site/" + viewName), viewData, model);
    }

    /**
     * The site open in the add/edit form ({@code /site/edit/{id}}), or null on create. Its default theme and
     * category can only be one of that site's own themes and categories, whichever site the admin has selected.
     */
    private Long editedSiteId() {
        if (org.springframework.web.context.request.RequestContextHolder.getRequestAttributes()
                instanceof org.springframework.web.context.request.ServletRequestAttributes attrs
                && attrs.getRequest().getAttribute(org.springframework.web.servlet.HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE)
                        instanceof Map<?, ?> vars
                && vars.get("id") != null) {
            try {
                return Long.valueOf(String.valueOf(vars.get("id")).trim());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private List<Long> parseIds(Object idsObj) {
        List<Long> result = new ArrayList<>();
        if (idsObj == null) return result;
        if (idsObj instanceof List<?> list) {
            for (Object item : list) {
                if (item != null) {
                    try {
                        result.add(Long.valueOf(item.toString().trim()));
                    } catch (Exception ignored) {}
                }
            }
        } else if (idsObj instanceof Number num) {
            result.add(num.longValue());
        } else {
            String str = idsObj.toString().trim();
            str = str.replaceAll("^\\[|\\]$", "");
            for (String part : str.split(",")) {
                part = part.trim().replace("\"", "").replace("'", "");
                if (!part.isEmpty()) {
                    try {
                        result.add(Long.valueOf(part));
                    } catch (Exception ignored) {}
                }
            }
        }
        return result;
    }

    // ── Save settings (attach/detach pivot) ──────────────────────────────────────

    @PostMapping("/saveSettings")
    public ResponseEntity<?> saveSettings(
            @RequestParam(required = false) Map<String, Object> formParams,
            @RequestBody(required = false) Map<String, Object> bodyParams) {
        Map<String, Object> request = (bodyParams != null && !bodyParams.isEmpty()) ? bodyParams : (formParams != null ? formParams : Map.of());
        if (request.get("site_id") == null || request.get("key") == null) {
            return ResponseEntity.badRequest().body(Map.of("status", 400, "message", "site_id and key are required"));
        }
        String action  = (String) request.getOrDefault("action", "add");
        Long   siteId  = Long.valueOf(request.get("site_id").toString());
        if (!canManageSite(siteId)) {
            return siteAccessDenied();
        }
        String key     = (String) request.get("key");
        List<Long> ids = parseIds(request.get("ids"));

        boolean isAdd = "add".equalsIgnoreCase(action);
        String singular = key.toLowerCase().trim();
        if (singular.endsWith("ies")) {
            singular = singular.substring(0, singular.length() - 3) + "y";
        } else if (singular.endsWith("s")) {
            singular = singular.substring(0, singular.length() - 1);
        }
        if (singular.equals("languag")) singular = "language";

        for (Long id : ids) {
            switch (singular) {
                case "platform", "platforms" -> {
                    if (isAdd) {
                        jdbcTemplate.update(org.hashtagcms.core.db.SqlDialect.of(jdbcTemplate).insertIgnore("INSERT INTO platform_site (platform_id, site_id) VALUES (?, ?)"), id, siteId);
                    } else {
                        jdbcTemplate.update("DELETE FROM platform_site WHERE platform_id = ? AND site_id = ?", id, siteId);
                    }
                }
                case "hook", "hooks" -> {
                    if (isAdd) {
                        jdbcTemplate.update(org.hashtagcms.core.db.SqlDialect.of(jdbcTemplate).insertIgnore("INSERT INTO hook_site (hook_id, site_id) VALUES (?, ?)"), id, siteId);
                    } else {
                        jdbcTemplate.update("DELETE FROM hook_site WHERE hook_id = ? AND site_id = ?", id, siteId);
                    }
                }
                case "language", "languages", "lang", "langs" -> {
                    if (isAdd) {
                        jdbcTemplate.update(org.hashtagcms.core.db.SqlDialect.of(jdbcTemplate).insertIgnore("INSERT INTO lang_site (lang_id, site_id, position, created_at, updated_at) VALUES (?, ?, 1, NOW(), NOW())"), id, siteId);
                    } else {
                        jdbcTemplate.update("DELETE FROM lang_site WHERE lang_id = ? AND site_id = ?", id, siteId);
                    }
                    jdbcTemplate.update("UPDATE sites SET lang_count = (SELECT COUNT(*) FROM lang_site WHERE site_id = ?) WHERE id = ?", siteId, siteId);
                }
                case "zone", "zones" -> {
                    if (isAdd) {
                        jdbcTemplate.update(org.hashtagcms.core.db.SqlDialect.of(jdbcTemplate).insertIgnore("INSERT INTO site_zone (zone_id, site_id, created_at, updated_at) VALUES (?, ?, NOW(), NOW())"), id, siteId);
                    } else {
                        jdbcTemplate.update("DELETE FROM site_zone WHERE zone_id = ? AND site_id = ?", id, siteId);
                    }
                }
                case "country", "countries", "countrie" -> {
                    if (isAdd) {
                        jdbcTemplate.update(org.hashtagcms.core.db.SqlDialect.of(jdbcTemplate).insertIgnore("INSERT INTO country_site (country_id, site_id) VALUES (?, ?)"), id, siteId);
                    } else {
                        jdbcTemplate.update("DELETE FROM country_site WHERE country_id = ? AND site_id = ?", id, siteId);
                    }
                }
                case "currency", "currencies", "currencie" -> {
                    if (isAdd) {
                        jdbcTemplate.update(org.hashtagcms.core.db.SqlDialect.of(jdbcTemplate).insertIgnore("INSERT INTO currency_site (currency_id, site_id, conversion_rate, markup, markup_type) VALUES (?, ?, 1.0, 0, 'Fixed')"), id, siteId);
                    } else {
                        jdbcTemplate.update("DELETE FROM currency_site WHERE currency_id = ? AND site_id = ?", id, siteId);
                    }
                }
            }
        }

        clearSiteConfigCache(siteId);
        return ResponseEntity.ok(Map.of("isSaved", 1, "ids", ids));
    }

    // ── Remove settings ──────────────────────────────────────────────────────────

    @PostMapping("/removeSettings")
    public ResponseEntity<?> removeSettings(
            @RequestParam(required = false) Map<String, Object> formParams,
            @RequestBody(required = false) Map<String, Object> bodyParams) {
        Map<String, Object> request = (bodyParams != null && !bodyParams.isEmpty()) ? bodyParams : (formParams != null ? formParams : Map.of());
        Object rawSiteId = request.get("site_id") != null ? request.get("site_id") : request.get("siteId");
        Object rawType = request.get("type");
        List<Long> ids = parseIds(request.get("ids"));
        if (rawSiteId == null || rawType == null || rawType.toString().isBlank() || ids.isEmpty()) {
            return ResponseEntity.status(422).body(Map.of("status", 422, "message", "site_id, ids and type are required."));
        }
        Long siteId;
        try {
            siteId = Long.valueOf(rawSiteId.toString());
        } catch (NumberFormatException e) {
            return ResponseEntity.status(422).body(Map.of("status", 422, "message", "site_id must be a number."));
        }
        if (!canManageSite(siteId)) {
            return siteAccessDenied();
        }
        String removeWhat = rawType.toString().toLowerCase();
        String table = switch (removeWhat) {
            case "modules" -> "modules";
            case "staticmodules" -> "static_module_contents";
            case "siteproperties" -> "site_props";
            case "moduleproperties" -> "module_props";
            case "themes" -> "themes";
            case "categories" -> "categories";
            default -> null;
        };
        if (table == null) {
            return ResponseEntity.status(422).body(Map.of("status", 422, "message", "Unknown type: " + rawType));
        }

        // PHP parity (QA 2026-12-07, P2): only this site's own rows, and never what the site can't run without:
        // its default category and theme, and the system site property site_installed.
        Long defaultCategory = null;
        Long defaultTheme = null;
        try {
            Map<String, Object> site = jdbcTemplate.queryForMap("SELECT category_id, theme_id FROM sites WHERE id = ?", siteId);
            defaultCategory = site.get("category_id") instanceof Number n ? n.longValue() : null;
            defaultTheme = site.get("theme_id") instanceof Number n ? n.longValue() : null;
        } catch (org.springframework.dao.EmptyResultDataAccessException e) {
            return ResponseEntity.status(404).body(Map.of("status", 404, "message", "Site not found."));
        }

        List<Map<String, Object>> deleted = new java.util.ArrayList<>();
        List<Map<String, Object>> skipped = new java.util.ArrayList<>();
        final Long siteDefaultCategory = defaultCategory;
        final Long siteDefaultTheme = defaultTheme;
        // One transaction: a failure part way leaves nothing half removed (PHP removeSettings does the same).
        Runnable work = () -> removeRows(table, ids, siteId, siteDefaultCategory, siteDefaultTheme, deleted, skipped);
        try {
            if (transactionManager != null) {
                new org.springframework.transaction.support.TransactionTemplate(transactionManager).executeWithoutResult(t -> work.run());
            } else {
                work.run();
            }
        } catch (RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger(SiteController.class).warn("removeSettings failed for site {} ({}): {}", siteId, table, e.getMessage());
            return ResponseEntity.status(500).body(Map.of("status", 500, "message", "Nothing was removed: " + e.getMessage()));
        }

        clearSiteConfigCache(siteId);
        Object freshData = getBySiteData(siteId, removeWhat);
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("deleted", deleted);
        result.put("skipped", skipped);
        result.put("siteData", freshData);
        return ResponseEntity.ok(result);
    }

    /** removeSettings' deletes, with the rows that hang off each one (SQLite runs without FK cascades). */
    private void removeRows(String table, List<Long> ids, Long siteId, Long defaultCategory, Long defaultTheme,
                            List<Map<String, Object>> deleted, List<Map<String, Object>> skipped) {
        for (Long id : ids) {
            Integer own = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE id = ? AND site_id = ?",
                    Integer.class, id, siteId);
            if (own == null || own == 0) {
                continue;
            }
            String reason = null;
            if ("site_props".equals(table)) {
                String name = jdbcTemplate.queryForObject("SELECT name FROM site_props WHERE id = ?", String.class, id);
                if ("site_installed".equals(name)) reason = "Used by HashtagCMS itself.";
            } else if ("categories".equals(table) && id.equals(defaultCategory)) {
                reason = "It is the site's default category.";
            } else if ("themes".equals(table) && id.equals(defaultTheme)) {
                reason = "It is the site's default theme.";
            }
            if (reason == null && requiredRecords != null) {
                reason = requiredRecords.deleteDenied(table, id);
            }
            if (reason != null) {
                skipped.add(Map.of("id", id, "reason", reason));
                continue;
            }
            switch (table) {
                case "static_module_contents" -> jdbcTemplate.update("DELETE FROM static_module_content_langs WHERE static_module_content_id = ?", id);
                case "module_props" -> jdbcTemplate.update("DELETE FROM module_prop_langs WHERE module_prop_id = ?", id);
                case "categories" -> {
                    jdbcTemplate.update("DELETE FROM category_langs WHERE category_id = ?", id);
                    jdbcTemplate.update("DELETE FROM category_site WHERE category_id = ?", id);
                    jdbcTemplate.update("DELETE FROM category_gallery WHERE category_id = ?", id);
                    jdbcTemplate.update("DELETE FROM module_site WHERE category_id = ?", id);
                }
                case "modules" -> {
                    jdbcTemplate.update("DELETE FROM module_prop_langs WHERE module_prop_id IN (SELECT id FROM module_props WHERE module_id = ?)", id);
                    jdbcTemplate.update("DELETE FROM module_props WHERE module_id = ?", id);
                    jdbcTemplate.update("DELETE FROM module_site WHERE module_id = ?", id);
                }
                default -> { }
            }
            jdbcTemplate.update("DELETE FROM " + table + " WHERE id = ? AND site_id = ?", id, siteId);
            deleted.add(Map.of("id", id));
        }
    }

    // ── Copy settings ────────────────────────────────────────────────────────────

    @PostMapping("/copySettings")
    public ResponseEntity<?> copySettings(
            @RequestParam(required = false) Map<String, Object> formParams,
            @RequestBody(required = false) Map<String, Object> bodyParams) {
        Map<String, Object> request = (bodyParams != null && !bodyParams.isEmpty()) ? bodyParams : (formParams != null ? formParams : Map.of());
        Map<String, Object> fromSite = (Map<String, Object>) request.get("fromSite");
        Map<String, Object> toSite   = (Map<String, Object>) request.get("toSite");
        String copyWhat              = (String) request.get("type");

        if (fromSite == null || toSite == null || copyWhat == null) {
            return ResponseEntity.badRequest().body(Map.of("status", 400, "message", "fromSite, toSite, and type are required"));
        }
        Object fId = fromSite.get("site_id") != null ? fromSite.get("site_id") : fromSite.get("id");
        Object tId = toSite.get("site_id") != null ? toSite.get("site_id") : toSite.get("id");
        if (fId == null || tId == null) {
            return ResponseEntity.badRequest().body(Map.of("status", 400, "message", "source and target site IDs are required"));
        }
        Long fromSiteId;
        Long toSiteId;
        try {
            fromSiteId = Long.valueOf(fId.toString().trim());
            toSiteId   = Long.valueOf(tId.toString().trim());
        } catch (NumberFormatException e) {
            return ResponseEntity.badRequest().body(Map.of("status", 400, "message", "source and target site IDs must be numbers"));
        }
        if (!canManageSites(fromSiteId, toSiteId)) {
            return siteAccessDenied();
        }

        Map<String, Integer> counts = siteClonerService.copySettingsItem(copyWhat, fromSiteId, toSiteId);
        clearSiteConfigCache(toSiteId);
        Object freshData = getBySiteData(toSiteId, copyWhat);

        int copied  = counts.getOrDefault("copied", 0);
        int ignored = counts.getOrDefault("ignored", 0);

        List<Map<String, Object>> copiedList = new ArrayList<>();
        for (int i = 0; i < copied; i++) copiedList.add(Map.of("status", "copied"));
        List<Map<String, Object>> ignoredList = new ArrayList<>();
        for (int i = 0; i < ignored; i++) ignoredList.add(Map.of("status", "ignored"));

        return ResponseEntity.ok(Map.of(
                "inserted", copied > 0,
                "copied", copiedList,
                "ignored", ignoredList,
                "siteData", freshData,
                "message", ""
        ));
    }

    // ── Get data by site ─────────────────────────────────────────────────────────

    @GetMapping({"/getBySite", "/getBySite/{site_id}", "/getBySite/{site_id}/{key}"})
    public ResponseEntity<?> getBySite(
            @PathVariable(required = false) Long site_id,
            @PathVariable(required = false) String key,
            @RequestParam(value = "site_id", required = false) Long paramSiteId,
            @RequestParam(value = "key", required = false, defaultValue = "modules") String paramKey) {
        Long finalSiteId = site_id != null ? site_id : paramSiteId;
        String finalKey  = key != null ? key : paramKey;
        if (finalSiteId == null) {
            return ResponseEntity.ok(Map.of("error", true, "message", "Site id is not provided"));
        }
        if (!canManageSite(finalSiteId)) {
            return siteAccessDenied();
        }
        return ResponseEntity.ok(getBySiteData(finalSiteId, finalKey));
    }

    /**
     * Categories as the Site Settings copier shows them (PHP: {@code Category::with('lang')}): each row carries
     * {@code lang: {name, title}} in the given language. The entity's own lang is lazy and not loaded here, so the
     * copier listed the categories without names.
     */
    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> categoriesWithLang(List<Category> cats, Long langId) {
        Map<Long, Map<String, Object>> langs = new HashMap<>();
        if (cats != null && !cats.isEmpty()) {
            List<Object> args = new java.util.ArrayList<>();
            args.add(langId);
            cats.forEach(c -> args.add(c.getId()));
            String marks = String.join(",", java.util.Collections.nCopies(cats.size(), "?"));
            jdbcTemplate.queryForList("SELECT category_id, name, title FROM category_langs WHERE lang_id = ? AND category_id IN (" + marks + ")",
                    args.toArray()).forEach(row -> {
                Map<String, Object> lang = new java.util.LinkedHashMap<>();
                lang.put("name", row.get("name"));
                lang.put("title", row.get("title"));
                langs.put(((Number) row.get("category_id")).longValue(), lang);
            });
        }
        List<Map<String, Object>> rows = new java.util.ArrayList<>();
        if (cats == null) return rows;
        for (Category c : cats) {
            Map<String, Object> row = new java.util.LinkedHashMap<>(mapper.convertValue(c, Map.class));
            row.remove("langs");
            row.put("lang", langs.getOrDefault(c.getId(), Map.of()));
            rows.add(row);
        }
        return rows;
    }

    private Object getBySiteData(Long siteId, String key) {
        if (key == null) key = "modules";
        return switch (key.toLowerCase()) {
            case "modules" -> moduleRepository.findAllBySiteId(siteId);
            case "staticmodules" -> staticModuleContentLangRepository.findAllBySiteIdAndLangId(siteId, LangScope.currentLangId());
            case "siteproperties" -> sitePropRepository.findBySiteId(siteId);
            case "themes" -> themeRepository.findThemeBySiteId(siteId);
            case "categories" -> categoriesWithLang(categoryRepository.findAllBySiteIdAndLangId(siteId, LangScope.currentLangId()), LangScope.currentLangId());
            case "moduleproperties" -> jdbcTemplate.queryForList(
                    "SELECT mp.*, m.alias as module_alias FROM module_props mp JOIN modules m ON mp.module_id = m.id WHERE mp.site_id = ? AND mp.deleted_at IS NULL AND m.deleted_at IS NULL ORDER BY mp.module_id, mp.platform_id", siteId);
            default -> List.of();
        };
    }

    // ── All sites & User sites (mirrors PHP getSitesForUsers & getAllSite) ──────────
    @GetMapping("/getSitesForUsers")
    @ResponseBody
    public ResponseEntity<List<Map<String, Object>>> getSitesForUsers() {
        Long userId = userOperations != null ? userOperations.getUserId() : null;
        if (userId == null || (userOperations != null && userOperations.isSuperAdmin())) {
            return ResponseEntity.ok(siteRows(siteRepository.findAll()));
        }
        List<Site> sites = siteRepository.findSitesByUserId(userId);
        if (sites == null || sites.isEmpty()) {
            var optUser = userOperations.currentUser();
            if (optUser.isPresent() && optUser.get().getUser() != null && optUser.get().getUser().getSites() != null) {
                sites = optUser.get().getUser().getSites();
            }
        }
        // PHP Site::getSupportedSitesForUser: only the granted sites, so no grants means no sites.
        return ResponseEntity.ok(siteRows(sites != null ? sites : List.of()));
    }

    /**
     * The sites as the PHP edition answers them, which is what admin-ui-kit reads: the table's own snake_case columns
     * and nothing else (the entity's camelCase names and its lang/platform relations are Java's, not the kit's).
     */
    private static List<Map<String, Object>> siteRows(List<Site> sites) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Site site : sites) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", site.getId());
            row.put("name", site.getName());
            row.put("category_id", site.getCategoryId());
            row.put("theme_id", site.getThemeId());
            row.put("platform_id", site.getPlatformId());
            row.put("lang_id", site.getLangId());
            row.put("country_id", site.getCountryId());
            row.put("currency_id", site.getCurrencyId());
            row.put("under_maintenance", site.getUnderMaintenance());
            row.put("domain", site.getDomain());
            row.put("context", site.getContext());
            row.put("favicon", site.getFavicon());
            row.put("lang_count", site.getLangCount());
            row.put("created_at", site.getCreatedAt());
            row.put("updated_at", site.getUpdatedAt());
            row.put("deleted_at", site.getDeletedAt());
            rows.add(row);
        }
        return rows;
    }

    @GetMapping({"/getAllSite", "/allsites"})
    @ResponseBody
    public ResponseEntity<List<Map<String, Object>>> allSites() {
        // PHP now answers getAllSite with Site::getSupportedSitesForUser, so a site admin sees only their sites.
        return getSitesForUsers();
    }

    // ── Clone site view ───────────────────────────────────────────────────────────

    @GetMapping("/copysite")
    public String copysite(Model model) {
        Map<String, Object> viewData = new HashMap<>();
        viewData.put("siteInfo", siteRepository.findAll());
        viewData.put("backURL", getAdminPath() + "/site");
        viewData.put("moduleName", "Sites");
        viewData.put("title", "Sites Copier");
        return viewRenderer.render(viewRenderer.view("site/site-clone"), viewData, model);
    }

    // ── Clone site ────────────────────────────────────────────────────────────────

    /**
     * The Site Cloner screen calls this (PHP parity: SiteController::cloneSite goes through cloneSiteAsync).
     * The clone is the durable "site-clone" background job: with the sync job driver it has finished when this
     * answers and the results come back; otherwise one {success, message} row says it started, so a large
     * site never times out the request. Errors keep their status and message.
     */
    @PostMapping("/cloneSite")
    public ResponseEntity<?> cloneSite(
            @RequestParam(required = false) Map<String, Object> formParams,
            @RequestBody(required = false) Map<String, Object> bodyParams) {
        ResponseEntity<?> started = cloneSiteAsync(formParams, bodyParams);
        if (started.getStatusCode().value() != 202 || !(started.getBody() instanceof Map<?, ?> info)) {
            return started;
        }
        String jobId = String.valueOf(info.get("job_id"));
        Map<String, Object> status = backgroundJobs.status(jobId, org.hashtagcms.admin.jobs.SiteCloneJobHandler.TYPE).orElse(Map.of());
        Object state = status.get("status");
        if ("completed".equals(state) && status.get("results") instanceof List<?> results) {
            return ResponseEntity.ok(results);
        }
        if ("failed".equals(state)) {
            return ResponseEntity.internalServerError().body(Map.of("status", 500, "title", "Error",
                    "message", "Failed to clone site: " + status.getOrDefault("message", "unknown error")));
        }
        // The screen follows the job at polling_url and shows one bar per step.
        Map<String, Object> row = new java.util.LinkedHashMap<>();
        row.put("success", true);
        row.put("component", "queue");
        row.put("job_id", jobId);
        row.put("polling_url", info.get("polling_url"));
        row.put("stages", org.hashtagcms.admin.service.SiteClonerService.stages("queued", 0, null));
        row.put("message", "Copying in the background (job " + jobId + "). You can leave this page; the copy goes on.");
        return ResponseEntity.ok(List.of(row));
    }

    // ── Async clone site (PHP: AsyncSiteCloning trait) ──────────────────────────────
    // PHP dispatches a queue job (SmartJobDispatcher + CloneSiteJob) and reports progress
    // via SiteCloning{Started,Progress,Completed,Failed} events. Here the clone is a durable
    // "site-clone" background job (BackgroundJobs, on db-scheduler): it is stored in the
    // database, runs on whichever server claims it, survives restarts, and resumes from the
    // last finished step. SiteCloneJobHandler publishes the same four events, and
    // getCloneStatus reads the job's row, so any server can answer it. The current admin UI
    // uses the synchronous /cloneSite endpoint; these give API parity for async callers.

    /**
     * PHP-parity: {@code AsyncSiteCloning::cloneSiteAsync} — validates the source/target
     * sites, starts the clone in the background and returns {@code 202 Accepted} with a
     * {@code job_id} the caller polls via {@link #getCloneStatus}.
     */
    @PostMapping("/cloneSiteAsync")
    public ResponseEntity<?> cloneSiteAsync(
            @RequestParam(required = false) Map<String, Object> formParams,
            @RequestBody(required = false) Map<String, Object> bodyParams) {
        Map<String, Object> req = (bodyParams != null && !bodyParams.isEmpty()) ? bodyParams : (formParams != null ? formParams : Map.of());
        Object sId = req.get("sourceSiteId") != null ? req.get("sourceSiteId") : req.get("source_site_id");
        Object tId = req.get("tagetSiteId") != null ? req.get("tagetSiteId") : (req.get("targetSiteId") != null ? req.get("targetSiteId") : req.get("target_site_id"));
        if (sId == null || tId == null) {
            return ResponseEntity.badRequest().body(Map.of("status", 400, "title", "Validation Error", "message", "Source and target site IDs are required"));
        }
        Long sourceSiteId, targetSiteId;
        try {
            sourceSiteId = Long.valueOf(sId.toString());
            targetSiteId = Long.valueOf(tId.toString());
        } catch (NumberFormatException e) {
            return ResponseEntity.badRequest().body(Map.of("status", 400, "title", "Validation Error", "message", "Invalid site IDs"));
        }
        if (sourceSiteId.equals(targetSiteId)) {
            return ResponseEntity.badRequest().body(Map.of("status", 400, "title", "Validation Error", "message", "Source and target site cannot be the same"));
        }
        if (!canManageSites(sourceSiteId, targetSiteId)) {
            return ResponseEntity.status(403).body(Map.of("status", 403, "title", "Forbidden", "message", "You cannot clone between these sites"));
        }
        Site sourceSite = siteRepository.findById(sourceSiteId).orElse(null);
        Site targetSite = siteRepository.findById(targetSiteId).orElse(null);
        if (sourceSite == null || targetSite == null) {
            return ResponseEntity.status(404).body(Map.of("status", 404, "title", "Not Found", "message", "Source or target site not found"));
        }

        Long userId = userOperations != null ? userOperations.getUserId() : 1L;
        String jobId;
        try {
            jobId = backgroundJobs.enqueue(org.hashtagcms.admin.jobs.SiteCloneJobHandler.TYPE,
                    org.hashtagcms.admin.jobs.BackgroundJobs.newJobId("clone"),
                    org.hashtagcms.admin.jobs.SiteCloneJobHandler.payload(sourceSiteId, targetSiteId, userId), userId);
        } catch (Exception e) {
            return ResponseEntity.status(503).body(Map.of("status", 503, "title", "Error", "message", "Could not queue the clone: " + e.getMessage()));
        }

        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("status", 202);
        body.put("title", "Cloning Started");
        body.put("message", "Site cloning has started in the background.");
        body.put("job_id", jobId);
        body.put("dispatch_method", "background_job");
        body.put("source_site", Map.of("id", sourceSite.getId(), "name", sourceSite.getName()));
        body.put("target_site", Map.of("id", targetSite.getId(), "name", targetSite.getName()));
        body.put("polling_url", getAdminPath() + "/site/clone/status/" + jobId);
        return ResponseEntity.status(202).body(body);
    }

    /**
     * PHP-parity: {@code AsyncSiteCloning::getCloneStatus} — returns the tracked status
     * of a background clone job started by {@link #cloneSiteAsync}.
     */
    @GetMapping({"/getCloneStatus/{jobId}", "/clone/status/{jobId}"})
    public ResponseEntity<?> getCloneStatus(@PathVariable("jobId") String jobId) {
        return backgroundJobs.status(jobId, org.hashtagcms.admin.jobs.SiteCloneJobHandler.TYPE)
                .<ResponseEntity<?>>map(status -> ResponseEntity.ok(withStages(status)))
                .orElseGet(() -> ResponseEntity.status(404).body(Map.of("status", 404, "message", "Job not found or expired")));
    }

    /**
     * Adds what the Site Cloner screen draws (same keys as PHP): {@code state} (queued, running, completed or
     * failed), {@code done_steps}, {@code total_steps} and {@code stages}, one row per step.
     */
    static Map<String, Object> withStages(Map<String, Object> status) {
        Map<String, Object> out = new java.util.LinkedHashMap<>(status);
        String raw = String.valueOf(status.get("status"));
        String state = switch (raw) {
            case "completed" -> "completed";
            case "failed" -> "failed";
            case "queued" -> "queued";
            default -> "running";
        };
        int done = 0;
        if (status.get("progress") instanceof Map<?, ?> progress && progress.get("step_index") instanceof Number n) {
            done = n.intValue();
        }
        if ("queued".equals(state) && done > 0) state = "running";
        out.put("state", state);
        out.put("done_steps", "completed".equals(state) ? org.hashtagcms.admin.service.SiteClonerService.STAGES.size() : done);
        out.put("total_steps", org.hashtagcms.admin.service.SiteClonerService.STAGES.size());
        out.put("stages", org.hashtagcms.admin.service.SiteClonerService.stages(state, done,
                status.get("message") != null ? String.valueOf(status.get("message")) : null,
                status.get("results") instanceof List<?> rows ? rows : List.of()));
        return out;
    }
}
