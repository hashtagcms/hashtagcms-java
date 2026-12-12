package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.cmsmodel.CategoryWrapper;
import org.hashtagcms.admin.util.HashtagCmsValidator;
import org.hashtagcms.common.web.HashtagAdminController;
import org.hashtagcms.core.model.Category;
import org.hashtagcms.core.repo.jparepos.CategoryRepository;
import org.hashtagcms.core.repo.jparepos.ThemeRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Default {@code /category} admin controller.
 * Registered as an overridable default bean in {@code AdminAutoConfiguration}.
 */
@HashtagAdminController
@RequestMapping("/category")
public class CategoryController extends BaseController<Category, Long> {

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(CategoryController.class);



    @Autowired private CategoryRepository categoryRepository;
    @Autowired private ThemeRepository themeRepository;
    @Autowired private HashtagCmsValidator validator;

    public CategoryController(CategoryWrapper categoryWrapper) {
        super(categoryWrapper);
    }

    @Autowired private org.hashtagcms.core.repo.jparepos.SiteRepository siteRepository;
    @Autowired private org.hashtagcms.core.repo.jparepos.PlatformRepository platformRepository;
    @Autowired private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;
    @Autowired(required = false) private org.hashtagcms.admin.service.SiteAccessGuard siteAccessGuard;

    private boolean canManageSite(Object siteId) {
        return siteAccessGuard == null || siteAccessGuard.canAccessSite(siteId);
    }

    @Override
    protected void configure() {
        listView("category/listing");
        dataFields("id", "lang.name as name", "link_rewrite", "publish_status", "read_count", "updated_at");
        dataWith("lang");
        actionFields("edit", "delete");

        // Platforms drive the listing's "choose platform" popup (category-platform
        // component): clicking edit fires list-view-pre-edit, and the component either
        // opens the popup (multiple platforms) or navigates straight to
        // /category/edit/{id}/{platformId} (single platform). Without this the platform
        // list is empty and the edit click does nothing. Scoped to the active site via
        // the platform_site pivot, so only platforms enabled for this site are offered.
        extraData("platforms", () -> platformRepository.findAllBySiteId(viewRenderer.getActiveAdminSiteId()));

        bindData("categories", () -> categoryRepository.findAll());
        bindData("themes", () -> themeRepository.findAll());
        bindData("target_types", () -> List.of("_blank", "_self", "_parent", "_top"));
        bindData("relation_types", () -> List.of("alternate", "author", "bookmark", "external", "help", "license", "next", "nofollow", "noreferrer", "noopener", "prev", "search", "tag"));
        moreActionBarItems(List.of(
                Map.of(
                        "label", "Category Site Settings",
                        "as", "icon",
                        "icon_css", "fa fa-cogs",
                        "action", "category/settings"
                )
        ));
    }

    /**
     * Edit form reached from the listing's platform picker, which navigates to
     * {@code /category/edit/{id}/{platformId}}. The category's core fields are
     * platform-independent (per-platform settings live in the settings panel), so this
     * renders the same add/edit form as {@code /edit/{id}} with the platform kept as
     * context for the view/save.
     */
    @org.springframework.web.bind.annotation.GetMapping("/edit/{id}/{platformId}")
    public String editForPlatform(@org.springframework.web.bind.annotation.PathVariable Long id,
                                  @org.springframework.web.bind.annotation.PathVariable Long platformId,
                                  Model model) {
        model.addAttribute("platform_id", platformId);
        return form(id, model);
    }

    @org.springframework.web.bind.annotation.GetMapping("/settings")
    public String settings(@RequestParam(value = "site_id", required = false) Long siteIdParam,
                           @RequestParam(value = "platform_id", defaultValue = "1") Long platformId,
                           @RequestParam(value = "microsite_id", defaultValue = "0") Long micrositeId,
                           Model model) {
        // PHP: $request['site_id'] ?? htcms_get_siteId_for_admin(), the site picked in the admin.
        Long siteId = siteIdParam != null ? siteIdParam
                : (viewRenderer != null ? viewRenderer.getActiveAdminSiteId() : 1L);

        Map<String, Object> viewData = new HashMap<>();
        viewData.put("currentUserSite", siteId);
        viewData.put("site_id", siteId);
        viewData.put("platform_id", platformId);
        viewData.put("microsite_id", micrositeId);
        //List<?> sitePlatforms = platformRepository != null ? platformRepository.findAll() : List.of();
        List<?> sitePlatforms = jdbcTemplate.queryForList(
                "SELECT p.id, p.name, p.link_rewrite FROM platforms p JOIN platform_site ps ON ps.platform_id = p.id "
                        + "WHERE ps.site_id = ? AND p.deleted_at IS NULL ORDER BY p.id", siteId);
        viewData.put("sitePlatforms", sitePlatforms);

        List<?> siteThemes = jdbcTemplate.queryForList(
                "SELECT id, site_id, name FROM themes WHERE site_id = ? AND deleted_at IS NULL ORDER BY id", siteId);
        viewData.put("siteThemes", siteThemes);

        List<Map<String, Object>> microsites = List.of();
        try {
            microsites = jdbcTemplate.queryForList("SELECT id, name FROM microsites WHERE site_id = ? AND deleted_at IS NULL", siteId);
        } catch (Exception ignored) {}
        viewData.put("siteMicrosites", microsites);

        Long langId = 1L;
        try {
            org.springframework.web.context.request.RequestAttributes attrs = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
            if (attrs instanceof org.springframework.web.context.request.ServletRequestAttributes sAttrs) {
                jakarta.servlet.http.HttpSession session = sAttrs.getRequest().getSession(false);
                if (session != null) {
                    Object sessionLang = session.getAttribute("lang_id");
                    if (sessionLang == null) {
                        sessionLang = session.getAttribute("admin_language_id");
                    }
                    if (sessionLang instanceof Number n) {
                        langId = n.longValue();
                    } else if (sessionLang != null) {
                        langId = Long.valueOf(sessionLang.toString());
                    }
                }
            }
        } catch (Exception ignored) {}

        List<Map<String, Object>> siteCategories = List.of();
        try {
            siteCategories = jdbcTemplate.queryForList(
                    "SELECT c.id as id, c.id as category_id, COALESCE(cl.name, c.link_rewrite) as name, COALESCE(cl.name, c.link_rewrite) as category_name " +
                    "FROM categories c " +
                    "LEFT JOIN category_langs cl ON c.id = cl.category_id AND cl.lang_id = ? " +
                    // PHP: the site's own categories only ($site->category).
                    "WHERE c.site_id = ? AND c.deleted_at IS NULL " +
                    "ORDER BY c.id ASC",
                    langId, siteId
            );
        } catch (Exception e) {
            try {
                siteCategories = jdbcTemplate.queryForList("SELECT id, id as category_id, link_rewrite as name, link_rewrite as category_name FROM categories WHERE site_id = ? AND deleted_at IS NULL ORDER BY id ASC", siteId);
            } catch (Exception ignored) {}
        }
        viewData.put("siteCategories", siteCategories);

        List<Map<String, Object>> categories = List.of();
        try {
            categories = jdbcTemplate.queryForList(
                    "SELECT cs.category_id, cs.site_id, cs.platform_id, cs.theme_id, cs.icon, cs.icon_css, " +
                    "cs.header_content, cs.footer_content, cs.exclude_in_listing, cs.position, cs.cache_category, " +
                    "COALESCE(cl.name, c.link_rewrite) as name, COALESCE(cl.name, c.link_rewrite) as category_name " +
                    "FROM category_site cs " +
                    "JOIN categories c ON cs.category_id = c.id " +
                    "LEFT JOIN category_langs cl ON c.id = cl.category_id AND cl.lang_id = ? " +
                    "WHERE cs.site_id = ? AND cs.platform_id = ? AND cs.deleted_at IS NULL " +
                    "ORDER BY cs.position ASC",
                    langId, siteId, platformId
            );
        } catch (Exception e) {
            try {
                categories = jdbcTemplate.queryForList(
                        "SELECT cs.*, c.link_rewrite as name, c.link_rewrite as category_name FROM category_site cs JOIN categories c ON cs.category_id = c.id WHERE cs.site_id = ? AND cs.platform_id = ? ORDER BY cs.position ASC",
                        siteId, platformId
                );
            } catch (Exception ignored) {}
        }
        // PHP sends CategorySite::with('lang'): each row carries lang.name, which the settings screen reads.
        List<Map<String, Object>> withLang = new java.util.ArrayList<>();
        for (Map<String, Object> row : categories) {
            Map<String, Object> copy = new java.util.LinkedHashMap<>(row);
            Object name = row.get("category_name") != null ? row.get("category_name") : row.get("name");
            Map<String, Object> lang = new java.util.LinkedHashMap<>();
            lang.put("category_id", row.get("category_id"));
            lang.put("name", name);
            copy.put("lang", lang);
            withLang.add(copy);
        }
        categories = withLang;
        viewData.put("categories", categories);

        java.util.Set<String> userRights = viewRenderer.currentUserRights();
        if (userRights == null || userRights.isEmpty()) {
            userRights = java.util.Set.of("read", "edit", "delete", "approve", "publish");
        }
        viewData.put("userRights", userRights);
        viewData.put("user_rights", userRights);

        return viewRenderer.render(viewRenderer.view("category/settings"), viewData, model);
    }

    @PostMapping("/updateIndex")
    @org.springframework.web.bind.annotation.ResponseBody
    public org.springframework.http.ResponseEntity<?> updateIndex(@org.springframework.web.bind.annotation.RequestBody Map<String, Object> payload) {
        Object rawData = payload.get("data");
        Long siteId = 1L;
        if (payload.get("site_id") != null) {
            try { siteId = Long.valueOf(payload.get("site_id").toString()); } catch (Exception ignored) {}
        }
        int count = 0;
        if (rawData instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof Map<?, ?> m) {
                    Long categoryId = null;
                    Integer position = null;
                    Long itemSiteId = siteId;

                    if (m.containsKey("where") && m.get("where") instanceof Map<?, ?> whereMap) {
                        Object cid = whereMap.get("category_id") != null ? whereMap.get("category_id") : whereMap.get("id");
                        if (cid != null) categoryId = Long.valueOf(cid.toString());
                        if (whereMap.get("site_id") != null) itemSiteId = Long.valueOf(whereMap.get("site_id").toString());
                    } else if (m.get("category_id") != null || m.get("id") != null) {
                        Object cid = m.get("category_id") != null ? m.get("category_id") : m.get("id");
                        categoryId = Long.valueOf(cid.toString());
                    }

                    if (m.containsKey("data") && m.get("data") instanceof Map<?, ?> dataMap) {
                        if (dataMap.get("position") != null) position = Integer.valueOf(dataMap.get("position").toString());
                    } else if (m.get("position") != null) {
                        position = Integer.valueOf(m.get("position").toString());
                    }

                    if (categoryId != null && position != null) {
                        count += jdbcTemplate.update(
                                "UPDATE category_site SET position = ? WHERE category_id = ? AND site_id = ?",
                                position, categoryId, itemSiteId
                        );
                    }
                }
            }
        }
        clearSiteConfigCache(siteId);
        fireSorted(rawData);
        return org.springframework.http.ResponseEntity.ok(Map.of("isSaved", true, "affected", count));
    }

    @PostMapping("/deleteCategory")
    @org.springframework.web.bind.annotation.ResponseBody
    public org.springframework.http.ResponseEntity<?> deleteCategory(@org.springframework.web.bind.annotation.RequestBody Map<String, Object> payload) {
        Map<?, ?> where = payload.get("where") instanceof Map<?, ?> ? (Map<?, ?>) payload.get("where") : payload;
        Object catId = where.get("category_id") != null ? where.get("category_id") : where.get("id");
        Object siteId = where.get("site_id");
        Object platformId = where.get("platform_id");
        if ((catId != null && !catId.toString().trim().matches("\\d+"))
                || (siteId != null && !siteId.toString().trim().matches("\\d+"))
                || (platformId != null && !platformId.toString().trim().matches("\\d+"))) {
            return org.springframework.http.ResponseEntity.status(422)
                    .body(Map.of("error", true, "message", "category_id, site_id and platform_id must be numbers"));
        }
        if (catId != null && siteId == null) {
            // The admin kit sends only category_id (and maybe platform_id); like PHP, the category's own site is used.
            siteId = jdbcTemplate.query("SELECT site_id FROM categories WHERE id = ?",
                    rs -> rs.next() ? rs.getObject(1) : null, Long.valueOf(catId.toString().trim()));
        }
        if (catId == null || siteId == null) {
            return org.springframework.http.ResponseEntity.status(422)
                    .body(Map.of("error", true, "message", "category_id and site_id are required"));
        }
        if (!canManageSite(siteId)) {
            return SiteController.siteAccessDenied();
        }

        int count = 0;
        {
            if (platformId != null) {
                count = jdbcTemplate.update(
                        "DELETE FROM category_site WHERE category_id = ? AND site_id = ? AND platform_id = ?",
                        Long.valueOf(catId.toString().trim()), Long.valueOf(siteId.toString().trim()), Long.valueOf(platformId.toString().trim())
                );
            } else {
                count = jdbcTemplate.update(
                        "DELETE FROM category_site WHERE category_id = ? AND site_id = ?",
                        Long.valueOf(catId.toString().trim()), Long.valueOf(siteId.toString().trim())
                );
            }
        }
        return org.springframework.http.ResponseEntity.ok(Map.of("isSaved", true, "affected", count));
    }

    @PostMapping("/insertCategory")
    @org.springframework.web.bind.annotation.ResponseBody
    public org.springframework.http.ResponseEntity<?> insertCategory(@org.springframework.web.bind.annotation.RequestBody Map<String, Object> payload) {
        Map<?, ?> data = payload.get("data") instanceof Map<?, ?> ? (Map<?, ?>) payload.get("data") : payload;
        boolean allPlatforms = Boolean.parseBoolean(String.valueOf(payload.get("applicableForAllPlatforms")));

        Object catId = data.get("category_id");
        Object siteId = data.get("site_id");
        Object platformId = data.get("platform_id");
        Object themeId = data.get("theme_id");
        if (catId == null || siteId == null) {
            return org.springframework.http.ResponseEntity.status(422)
                    .body(Map.of("error", true, "message", "category_id and site_id are required"));
        }
        if (!canManageSite(siteId)) {
            return SiteController.siteAccessDenied();
        }

        List<Map<String, Object>> result = new java.util.ArrayList<>();
        if (allPlatforms) {
            List<Map<String, Object>> platforms = jdbcTemplate.queryForList("SELECT platform_id FROM platform_site WHERE site_id = ?", siteId);
            if (platforms.isEmpty()) {
                platforms = jdbcTemplate.queryForList("SELECT id as platform_id FROM platforms WHERE deleted_at IS NULL");
            }
            for (var p : platforms) {
                Long pid = Long.valueOf(p.get("platform_id").toString());
                try {
                    jdbcTemplate.update(
                            categorySiteUpsert(),
                            catId, siteId, pid, themeId
                    );
                    result.add(Map.of("isSaved", true, "platform_id", pid));
                } catch (Exception e) {
                    result.add(Map.of("isSaved", false, "platform_id", pid, "error", e.getMessage()));
                }
            }
        } else {
            try {
                jdbcTemplate.update(
                        categorySiteUpsert(),
                        catId, siteId, platformId, themeId
                );
                result.add(Map.of("isSaved", true, "platform_id", platformId));
            } catch (Exception e) {
                result.add(Map.of("isSaved", false, "platform_id", platformId, "error", e.getMessage()));
            }
        }
        return org.springframework.http.ResponseEntity.ok(result);
    }

    /**
     * The {@code category_site} columns the category settings screen may change. Column names
     * come from the request, so only these are ever written; anything else is ignored.
     */
    static final java.util.Set<String> CATEGORY_SITE_COLUMNS = java.util.Set.of(
            "theme_id", "icon", "icon_css", "header_content", "footer_content",
            "exclude_in_listing", "position", "cache_category");

    /** PHP {@code updateThemeAndEtc}: the site is always the admin's active site, never the request's. */
    @PostMapping("/updateThemeAndEtc")
    @org.springframework.web.bind.annotation.ResponseBody
    public org.springframework.http.ResponseEntity<?> updateThemeAndEtc(@org.springframework.web.bind.annotation.RequestBody Map<String, Object> payload) {
        Map<?, ?> data = payload.get("data") instanceof Map<?, ?> ? (Map<?, ?>) payload.get("data") : Map.of();
        Map<?, ?> where = payload.get("where") instanceof Map<?, ?> ? (Map<?, ?>) payload.get("where") : Map.of();

        Object catId = where.get("category_id");
        Object platformId = where.get("platform_id");
        Long siteId = viewRenderer.getActiveAdminSiteId();

        StringBuilder sql = new StringBuilder("UPDATE category_site SET updated_at = NOW()");
        List<Object> params = new java.util.ArrayList<>();
        for (var entry : data.entrySet()) {
            String column = String.valueOf(entry.getKey());
            if (!CATEGORY_SITE_COLUMNS.contains(column)) {
                continue; // never put an unknown name into the SQL
            }
            sql.append(", ").append(column).append(" = ?");
            params.add(entry.getValue());
        }
        if (catId == null || params.isEmpty()) {
            return org.springframework.http.ResponseEntity.ok(Map.of("isSaved", false));
        }
        sql.append(" WHERE category_id = ? AND site_id = ?");
        params.add(catId);
        params.add(siteId);
        if (platformId != null) {
            sql.append(" AND platform_id = ?");
            params.add(platformId);
        }
        int updated = jdbcTemplate.update(sql.toString(), params.toArray());
        clearSiteConfigCache(siteId);
        return org.springframework.http.ResponseEntity.ok(Map.of("isSaved", updated > 0));
    }

    @PostMapping("/updateThemeForAllCategories")
    @org.springframework.web.bind.annotation.ResponseBody
    public org.springframework.http.ResponseEntity<?> updateThemeForAllCategories(@org.springframework.web.bind.annotation.RequestBody Map<String, Object> payload) {
        Map<?, ?> data = payload.get("data") instanceof Map<?, ?> ? (Map<?, ?>) payload.get("data") : Map.of();
        Object themeId = data.get("theme_id");
        Long siteId = viewRenderer.getActiveAdminSiteId();
        if (themeId != null) {
            jdbcTemplate.update("UPDATE category_site SET theme_id = ?, updated_at = NOW() WHERE site_id = ?", themeId, siteId);
            clearSiteConfigCache(siteId);
        }
        return org.springframework.http.ResponseEntity.ok(Map.of("isSaved", themeId != null));
    }

    /**
     * The add/edit form, with the category's per-platform settings ({@code category_site}: theme, icon, header and
     * footer content, cache key, listing visibility) for the active site, as PHP's form shows them.
     */
    @Override
    @org.springframework.web.bind.annotation.GetMapping(value = {"/create", "/add", "/edit/{id}"})
    public String form(@org.springframework.web.bind.annotation.PathVariable(required = false) Long id, Model model) {
        Long siteId = viewRenderer.getActiveAdminSiteId();
        Object platformAttr = model.getAttribute("platform_id");
        Long platformId = platformAttr != null ? Long.valueOf(platformAttr.toString()) : firstPlatformId(siteId);
        Map<String, Object> categorySite = id != null ? categorySiteRow(id, siteId, platformId) : null;
        if (categorySite == null) {
            categorySite = new HashMap<>();
            categorySite.put("theme_id", siteThemeId(siteId));
        }
        categorySite.putIfAbsent("platform_id", platformId);
        model.addAttribute("categorySite", categorySite);
        model.addAttribute("platform_id", categorySite.get("platform_id"));
        return super.form(id, model);
    }

    /**
     * PHP {@code CategoryController::store}: saves the category and its language row, then its {@code category_site}
     * rows (every platform of the site on create, the chosen platform on edit), the icon upload or removal, the single
     * root category per site and the site's home category. {@code link_rewrite} must be unique within the site.
     */
    @PostMapping("/save")
    public String store(@RequestParam Map<String, Object> request,
                        @RequestParam(value = "icon", required = false) org.springframework.web.multipart.MultipartFile icon,
                        Model model) {
        request = new HashMap<>(request);
        request.remove("icon");
        Long siteId = viewRenderer.getActiveAdminSiteId();
        request.put("site_id", siteId);

        var validation = validator.validate(request, Map.of(
                "lang_name", "required|max:255",
                "link_rewrite", "required|max:255"
        ));
        if (validation.fails()) return validationError(validation, request, model);

        boolean isEdit = isEdit(request);
        Long ownId = isEdit ? parseId(request) : 0L;
        String linkRewrite = String.valueOf(lastSubmittedValue("link_rewrite", request.get("link_rewrite"))).trim();
        if (linkRewriteTaken(siteId, linkRewrite, ownId)) {
            return formWithErrors(request, model, "The link rewrite \"" + linkRewrite + "\" is already used by another category of this site.");
        }

        Map<String, Object> saveData = pick(request,
                "parent_id", "link_rewrite", "link_rewrite_pattern", "link_navigation",
                "controller_name", "special_module_alias", "wap_url",
                "is_root_category", "is_new", "has_wap", "has_some_special_module",
                "publish_status", "required_login", "is_site_default");
        saveData.put("site_id", siteId);
        saveData.put("link_rewrite", linkRewrite);
        saveData.put("publish_at", parseDateTime(request.get("publish_at")));
        saveData.put("expire_at", parseDateTime(request.get("expire_at")));
        Map<String, Object> langData = pick(request,
                "lang_id", "lang_name", "lang_title", "lang_active_key", "lang_excerpt", "lang_content",
                "lang_target", "lang_link_relation", "lang_is_external", "lang_third_party_mapping_key",
                "lang_b2b_mapping", "lang_meta_title", "lang_meta_keywords", "lang_meta_description",
                "lang_meta_robots", "lang_meta_canonical");
        Map<String, Object> cleanLangData = new HashMap<>();
        for (var entry : langData.entrySet()) {
            String key = entry.getKey().startsWith("lang_") ? entry.getKey().substring(5) : entry.getKey();
            cleanLangData.put(key, entry.getValue());
        }

        // Required NOT NULL columns: title falls back to name; author id set from the
        // current user (insert_by only on create, update_by always).
        Object title = cleanLangData.get("title");
        if (title == null || title.toString().isBlank()) {
            cleanLangData.put("title", cleanLangData.get("name"));
        }
        for (String nullable : List.of("target", "link_relation")) {
            Object v = cleanLangData.get(nullable);
            if (cleanLangData.containsKey(nullable) && (v == null || v.toString().isBlank())) cleanLangData.put(nullable, null);
        }
        Long userId = (viewRenderer != null && viewRenderer.getUser() != null)
                ? viewRenderer.getUser().getId() : 1L;
        if (!isEdit) {
            saveData.put("insert_by", userId);
        }
        saveData.put("update_by", userId);

        try {
            ensureLangId(request, cleanLangData);
            sanitizeData(saveData);
            sanitizeData(cleanLangData);
            Long categoryId = isEdit ? saveDataWithLangReturningId(saveData, cleanLangData, ownId)
                                     : saveDataWithLangReturningId(saveData, cleanLangData);

            saveCategorySite(request, categoryId, siteId, isEdit, upload("category", icon));

            boolean isRoot = "1".equals(String.valueOf(saveData.get("is_root_category")));
            if (isRoot) {
                // PHP: only one root category per site.
                jdbcTemplate.update("UPDATE categories SET is_root_category = 0 WHERE site_id = ? AND id <> ?", siteId, categoryId);
            }
            Integer siteCount = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM categories WHERE site_id = ? AND deleted_at IS NULL", Integer.class, siteId);
            if (isRoot || (siteCount != null && siteCount == 1)) {
                jdbcTemplate.update("UPDATE sites SET category_id = ? WHERE id = ?", categoryId, siteId);
            }
            clearSiteConfigCache(siteId);
            return renderSaveInfo(request, model, null);
        } catch (Exception e) {
            LOG.error("Error saving category: {}", e.getMessage(), e);
            return formWithErrors(request, model, saveErrorMessage(e));
        }
    }

    /** Writes the category's {@code category_site} rows: all platforms of the site on create, one platform on edit. */
    private void saveCategorySite(Map<String, Object> request, Long categoryId, Long siteId, boolean isEdit, String iconPath) {
        Map<String, Object> row = new java.util.LinkedHashMap<>();
        Object themeId = blankToNull(request.get("theme_id"));
        row.put("theme_id", themeId != null ? Long.valueOf(themeId.toString()) : siteThemeId(siteId));
        row.put("icon_css", blankToNull(request.get("icon_css")));
        row.put("header_content", blankToNull(request.get("header_content")));
        row.put("footer_content", blankToNull(request.get("footer_content")));
        row.put("cache_category", blankToNull(request.get("cache_category")));
        row.put("exclude_in_listing", "1".equals(String.valueOf(lastSubmittedValue("exclude_in_listing", request.get("exclude_in_listing")))) ? 1 : 0);
        if (iconPath != null) {
            row.put("icon", iconPath);
        } else if (isTicked(lastSubmittedValue("icon_deleted", request.get("icon_deleted")))) {
            row.put("icon", ""); // PHP: the delete button empties the icon
        }

        if (isEdit) {
            Object pid = blankToNull(request.get("platform_id"));
            Long platformId = pid != null ? Long.valueOf(pid.toString()) : firstPlatformId(siteId);
            upsertCategorySite(categoryId, siteId, platformId, row, null);
        } else {
            Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM categories", Integer.class);
            int position = (count != null ? count : 0) + 1; // PHP: Category::count() + 1
            for (Long platformId : platformIds(siteId)) {
                upsertCategorySite(categoryId, siteId, platformId, row, position);
            }
        }
    }

    /** Updates the (category, site, platform) row, or inserts it when it does not exist yet. */
    private void upsertCategorySite(Long categoryId, Long siteId, Long platformId, Map<String, Object> row, Integer position) {
        List<Object> args = new java.util.ArrayList<>();
        StringBuilder set = new StringBuilder();
        for (var e : row.entrySet()) {
            set.append(e.getKey()).append(" = ?, ");
            args.add(e.getValue());
        }
        args.add(categoryId); args.add(siteId); args.add(platformId);
        int updated = jdbcTemplate.update("UPDATE category_site SET " + set + "updated_at = NOW() "
                + "WHERE category_id = ? AND site_id = ? AND platform_id = ?", args.toArray());
        if (updated > 0) return;
        Map<String, Object> insert = new java.util.LinkedHashMap<>(row);
        insert.putIfAbsent("icon", null);
        insert.put("position", position != null ? position : 0);
        StringBuilder cols = new StringBuilder("category_id, site_id, platform_id");
        StringBuilder marks = new StringBuilder("?, ?, ?");
        List<Object> insertArgs = new java.util.ArrayList<>(List.of(categoryId, siteId, platformId));
        for (var e : insert.entrySet()) {
            cols.append(", ").append(e.getKey());
            marks.append(", ?");
            insertArgs.add(e.getValue());
        }
        jdbcTemplate.update("INSERT INTO category_site (" + cols + ", created_at, updated_at) VALUES (" + marks
                + ", NOW(), NOW())", insertArgs.toArray());
    }

    /** True when another live category of the site already uses {@code linkRewrite}. */
    boolean linkRewriteTaken(Long siteId, String linkRewrite, Long ownId) {
        Integer n = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM categories WHERE site_id = ? AND link_rewrite = ? AND deleted_at IS NULL AND id <> ?",
                Integer.class, siteId, linkRewrite, ownId != null ? ownId : 0L);
        return n != null && n > 0;
    }

    private Map<String, Object> categorySiteRow(Long categoryId, Long siteId, Long platformId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT * FROM category_site WHERE category_id = ? AND site_id = ? ORDER BY CASE WHEN platform_id = ? THEN 0 ELSE 1 END, platform_id",
                categoryId, siteId, platformId);
        return rows.isEmpty() ? null : new HashMap<>(rows.get(0));
    }

    /** The platforms enabled for the site (platform_site), or platform 1 when none are linked. */
    private List<Long> platformIds(Long siteId) {
        List<Long> ids = jdbcTemplate.queryForList(
                "SELECT platform_id FROM platform_site WHERE site_id = ? ORDER BY platform_id", Long.class, siteId);
        return ids.isEmpty() ? List.of(1L) : ids;
    }

    private Long firstPlatformId(Long siteId) {
        return platformIds(siteId).get(0);
    }

    private Long siteThemeId(Long siteId) {
        List<Long> ids = jdbcTemplate.queryForList("SELECT theme_id FROM sites WHERE id = ?", Long.class, siteId);
        return ids.isEmpty() ? null : ids.get(0);
    }

    /** A ticked box or PHP's non-zero "icon_deleted" value. */
    private static boolean isTicked(Object value) {
        return value != null && !value.toString().isBlank() && !"0".equals(value.toString());
    }

    private static Object blankToNull(Object value) {
        return value == null || value.toString().isBlank() ? null : value;
    }


    /** Links a category to a site/platform, or updates the theme when the link exists. */
    private String categorySiteUpsert() {
        return org.hashtagcms.core.db.SqlDialect.of(jdbcTemplate).upsert(
                "INSERT INTO category_site (category_id, site_id, platform_id, theme_id, position, created_at, updated_at) "
                        + "VALUES (?, ?, ?, ?, 0, NOW(), NOW())",
                java.util.List.of("category_id", "platform_id", "site_id"),
                java.util.List.of("theme_id", "updated_at"));
    }
}
