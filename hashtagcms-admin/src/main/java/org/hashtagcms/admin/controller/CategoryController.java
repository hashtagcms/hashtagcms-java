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



    @Autowired private CategoryRepository categoryRepository;
    @Autowired private ThemeRepository themeRepository;
    @Autowired private HashtagCmsValidator validator;

    public CategoryController(CategoryWrapper categoryWrapper) {
        super(categoryWrapper);
    }

    @Autowired private org.hashtagcms.core.repo.jparepos.SiteRepository siteRepository;
    @Autowired private org.hashtagcms.core.repo.jparepos.PlatformRepository platformRepository;
    @Autowired private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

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
        Long siteId = siteIdParam != null ? siteIdParam : 1L;
        if (siteIdParam == null && siteRepository != null) {
            var allSites = siteRepository.findAll();
            if (!allSites.isEmpty()) {
                siteId = allSites.get(0).getId();
            }
        }

        Map<String, Object> viewData = new HashMap<>();
        viewData.put("currentUserSite", siteId);
        viewData.put("site_id", siteId);
        viewData.put("platform_id", platformId);
        viewData.put("microsite_id", micrositeId);

        List<?> sitePlatforms = platformRepository != null ? platformRepository.findAll() : List.of();
        viewData.put("sitePlatforms", sitePlatforms);

        List<?> siteThemes = themeRepository != null ? themeRepository.findAll() : List.of();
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
                    "WHERE c.deleted_at IS NULL " +
                    "ORDER BY c.id ASC",
                    langId
            );
        } catch (Exception e) {
            try {
                siteCategories = jdbcTemplate.queryForList("SELECT id, id as category_id, link_rewrite as name, link_rewrite as category_name FROM categories WHERE deleted_at IS NULL ORDER BY id ASC");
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
        return org.springframework.http.ResponseEntity.ok(Map.of("isSaved", true, "affected", count));
    }

    @PostMapping("/deleteCategory")
    @org.springframework.web.bind.annotation.ResponseBody
    public org.springframework.http.ResponseEntity<?> deleteCategory(@org.springframework.web.bind.annotation.RequestBody Map<String, Object> payload) {
        Map<?, ?> where = payload.get("where") instanceof Map<?, ?> ? (Map<?, ?>) payload.get("where") : payload;
        Object catId = where.get("category_id") != null ? where.get("category_id") : where.get("id");
        Object siteId = where.get("site_id");
        Object platformId = where.get("platform_id");

        int count = 0;
        if (catId != null && siteId != null) {
            if (platformId != null) {
                count = jdbcTemplate.update(
                        "DELETE FROM category_site WHERE category_id = ? AND site_id = ? AND platform_id = ?",
                        Long.valueOf(catId.toString()), Long.valueOf(siteId.toString()), Long.valueOf(platformId.toString())
                );
            } else {
                count = jdbcTemplate.update(
                        "DELETE FROM category_site WHERE category_id = ? AND site_id = ?",
                        Long.valueOf(catId.toString()), Long.valueOf(siteId.toString())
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

    @PostMapping("/save")
    public String store(@RequestParam Map<String, Object> request, Model model) {
        var validation = validator.validate(request, Map.of(
                "lang_name", "required|max:255",
                "link_rewrite", "required|max:255"
        ));
        if (validation.fails()) return validationError(validation, request, model);

        Map<String, Object> saveData = pick(request,
                "id", "parent_id", "site_id", "link_rewrite", "link_rewrite_pattern", "link_navigation",
                "controller_name", "special_module_alias", "wap_url",
                "is_root_category", "is_new", "has_wap", "has_some_special_module",
                "publish_status", "required_login");
        Map<String, Object> langData = pick(request,
                "lang_name", "lang_title", "lang_active_key", "lang_excerpt", "lang_content",
                "lang_target", "lang_link_relation", "lang_is_external", "lang_third_party_mapping_key",
                "lang_meta_title", "lang_meta_keywords", "lang_meta_description",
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
        if (cleanLangData.containsKey("target") && (cleanLangData.get("target") == null || cleanLangData.get("target").toString().isBlank())) {
            cleanLangData.put("target", null);
        }
        if (cleanLangData.containsKey("link_relation") && (cleanLangData.get("link_relation") == null || cleanLangData.get("link_relation").toString().isBlank())) {
            cleanLangData.put("link_relation", null);
        }
        Long userId = (viewRenderer != null && viewRenderer.getUser() != null)
                ? viewRenderer.getUser().getId() : 1L;
        boolean isCreate = !request.containsKey("id")
                || "0".equals(String.valueOf(request.get("id")))
                || String.valueOf(request.get("id")).isBlank();
        if (isCreate) {
            saveData.put("insert_by", userId);
        }
        saveData.put("update_by", userId);

        return saveWithLang(request, saveData, cleanLangData, model);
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
