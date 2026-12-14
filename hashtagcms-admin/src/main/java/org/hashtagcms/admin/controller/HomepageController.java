package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.baseoperations.UserOperations;
import org.hashtagcms.admin.service.PermissionService;
import org.hashtagcms.admin.service.ViewRenderer;
import org.hashtagcms.common.web.HashtagAdminController;
import org.hashtagcms.core.eloquent.scope.LangScope;
import org.hashtagcms.core.model.Category;
import org.hashtagcms.core.model.Hook;
import org.hashtagcms.core.model.Site;
import org.hashtagcms.core.model.Theme;
import org.hashtagcms.core.repo.jparepos.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * Default {@code /homepage} admin controller.
 * Manages Page Manager: layout hooks, category module positioning, cloning, and flushing.
 */
@HashtagAdminController
@RequestMapping("/homepage")
public class HomepageController {

    private final SiteRepository siteRepository;
    private final CategoryRepository categoryRepository;
    private final ThemeRepository themeRepository;
    private final ModuleRepository moduleRepository;
    private final PlatformRepository platformRepository;
    private final HookRepository hookRepository;
    private final JdbcTemplate jdbcTemplate;
    private final ViewRenderer viewRenderer;
    private final UserOperations userOperations;

    private PermissionService permissionService;
    private org.hashtagcms.admin.service.SiteAccessGuard siteAccessGuard;

    @Autowired(required = false)
    public void setPermissionService(PermissionService permissionService) {
        this.permissionService = permissionService;
    }

    @Autowired(required = false)
    public void setSiteAccessGuard(org.hashtagcms.admin.service.SiteAccessGuard siteAccessGuard) {
        this.siteAccessGuard = siteAccessGuard;
    }

    /** False when the current user does not manage one of these sites (PHP {@code siteAccessDenied}). */
    private boolean canManageSites(Object... siteIds) {
        if (siteAccessGuard == null) return true;
        for (Object siteId : siteIds) {
            if (siteId == null || !siteAccessGuard.canAccessSite(siteId)) return false;
        }
        return true;
    }

    private static ResponseEntity<?> siteDenied(String flag) {
        return ResponseEntity.status(403).body(Map.of(flag, false, "message", "You do not have access to this site."));
    }

    /** The module_site columns a Page Manager request may filter on; anything else is dropped. */
    static final List<String> MODULE_SITE_FILTERS =
            List.of("site_id", "microsite_id", "platform_id", "category_id", "hook_id", "module_id");

    /**
     * The request's filter reduced to {@link #MODULE_SITE_FILTERS} with numeric values, or null when
     * site_id, category_id or (unless all platforms) platform_id is missing, so a delete never reaches
     * beyond one category of one site.
     */
    static LinkedHashMap<String, Object> moduleSiteWhere(Map<String, Object> where, boolean allPlatforms) {
        if (where == null) return null;
        LinkedHashMap<String, Object> clean = new LinkedHashMap<>();
        for (String column : MODULE_SITE_FILTERS) {
            if (allPlatforms && "platform_id".equals(column)) continue;
            Object v = where.get(column);
            if (v == null) continue;
            try {
                clean.put(column, Long.parseLong(v.toString().trim()));
            } catch (NumberFormatException e) {
                return null;
            }
        }
        for (String column : allPlatforms ? List.of("site_id", "category_id") : List.of("site_id", "platform_id", "category_id")) {
            if (!clean.containsKey(column)) return null;
        }
        return clean;
    }

    public HomepageController(SiteRepository siteRepository,
                              CategoryRepository categoryRepository,
                              ThemeRepository themeRepository,
                              ModuleRepository moduleRepository,
                              PlatformRepository platformRepository,
                              ViewRenderer viewRenderer) {
        this(siteRepository, categoryRepository, themeRepository, moduleRepository, platformRepository, null, null, viewRenderer, null);
    }

    @Autowired
    public HomepageController(SiteRepository siteRepository,
                              CategoryRepository categoryRepository,
                              ThemeRepository themeRepository,
                              ModuleRepository moduleRepository,
                              PlatformRepository platformRepository,
                              HookRepository hookRepository,
                              JdbcTemplate jdbcTemplate,
                              ViewRenderer viewRenderer,
                              UserOperations userOperations) {
        this.siteRepository = siteRepository;
        this.categoryRepository = categoryRepository;
        this.themeRepository = themeRepository;
        this.moduleRepository = moduleRepository;
        this.platformRepository = platformRepository;
        this.hookRepository = hookRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.viewRenderer = viewRenderer;
        this.userOperations = userOperations;
    }

    public String index(Model model) {
        return index(null, null, null, null, model);
    }

    @GetMapping({"", "/"})
    public String index(@RequestParam(value = "site_id", required = false) Long siteId,
                        @RequestParam(value = "category_id", required = false) Long categoryId,
                        @RequestParam(value = "platform_id", required = false) Long platformId,
                        @RequestParam(value = "microsite_id", required = false) Long micrositeId,
                        Model model) {
        return renderUi(siteId, categoryId, platformId, micrositeId, model);
    }

    @GetMapping("/ui")
    public String ui(@RequestParam(value = "site_id", required = false) Long siteId,
                     @RequestParam(value = "category_id", required = false) Long categoryId,
                     @RequestParam(value = "platform_id", required = false) Long platformId,
                     @RequestParam(value = "microsite_id", required = false) Long micrositeId,
                     Model model) {
        return renderUi(siteId, categoryId, platformId, micrositeId, model);
    }

    private String renderUi(Long siteIdParam, Long categoryIdParam, Long platformIdParam, Long micrositeIdParam, Model model) {
        Long activeSiteId = viewRenderer != null ? viewRenderer.getActiveAdminSiteId() : 1L;
        Long siteId = (siteIdParam != null && siteIdParam > 0) ? siteIdParam : activeSiteId;
        if (siteId != null && !canManageSites(siteId)) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.FORBIDDEN, "You do not have access to this site.");
        }
        Site site = (siteRepository != null && siteId != null) ? siteRepository.findById(siteId).orElse(null) : null;

        Long platformId = (platformIdParam != null && platformIdParam > 0)
                ? platformIdParam
                : (site != null && site.getPlatformId() != null ? site.getPlatformId() : 1L);

        Long categoryId = (categoryIdParam != null && categoryIdParam > 0)
                ? categoryIdParam
                : (site != null && site.getCategoryId() != null ? site.getCategoryId() : 1L);

        Long micrositeId = (micrositeIdParam != null) ? micrositeIdParam : 0L;

        Map<String, Object> viewData = new HashMap<>();
        viewData.put("siteId", siteId);
        viewData.put("site_id", siteId);
        viewData.put("micrositeId", micrositeId);
        viewData.put("microsite_id", micrositeId);
        viewData.put("platformId", platformId);
        viewData.put("platform_id", platformId);
        viewData.put("categoryId", categoryId);
        viewData.put("category_id", categoryId);
        viewData.put("siteInfo", site);

        if (site != null) {
            if (categoryRepository != null && categoryId != null) {
                categoryRepository.findById(categoryId).ifPresent(cat -> viewData.put("categoryInfo", cat));
            }

            Theme theme = null;
            if (jdbcTemplate != null) {
                try {
                    List<Long> themeIds = jdbcTemplate.query(
                            "SELECT theme_id FROM category_site WHERE site_id = ? AND category_id = ? AND platform_id = ? AND theme_id IS NOT NULL AND theme_id > 0 LIMIT 1",
                            (rs, rowNum) -> rs.getLong("theme_id"),
                            siteId, categoryId, platformId
                    );
                    if (!themeIds.isEmpty() && themeRepository != null) {
                        theme = themeRepository.findById(themeIds.get(0)).orElse(null);
                    }
                } catch (Exception ignored) {}
            }

            if (theme == null && site.getThemeId() != null && themeRepository != null) {
                theme = themeRepository.findById(site.getThemeId()).orElse(null);
            }
            if (theme != null) {
                viewData.put("themeInfo", theme);
            }
        }

        // Category modules for page-manager
        List<Map<String, Object>> categoryModules = Collections.emptyList();
        if (jdbcTemplate != null) {
            try {
                categoryModules = jdbcTemplate.queryForList(
                        "SELECT site_id, platform_id, category_id, hook_id, module_id, position, publish_status FROM module_site WHERE site_id = ? AND category_id = ? AND platform_id = ? AND deleted_at IS NULL ORDER BY position ASC",
                        siteId, categoryId, platformId
                );
            } catch (Exception ignored) {}
        }
        viewData.put("categoryModules", categoryModules);

        // Hooks for page-manager
        List<Hook> hooks = Collections.emptyList();
        if (hookRepository != null && siteId != null) {
            hooks = hookRepository.findAllBySiteId(siteId);
            if (hooks == null || hooks.isEmpty()) {
                hooks = hookRepository.findAll();
            }
        }
        viewData.put("hookInfo", hooks);

        // Categories dropdown for site
        List<Map<String, Object>> categories = Collections.emptyList();
        if (jdbcTemplate != null && siteId != null) {
            try {
                categories = jdbcTemplate.queryForList(
                        "SELECT c.id, c.id as category_id, COALESCE(cl.name, c.link_rewrite) as name, c.link_rewrite FROM categories c LEFT JOIN category_langs cl ON c.id = cl.category_id AND cl.lang_id = ? WHERE c.site_id = ? AND c.deleted_at IS NULL ORDER BY c.id ASC",
                        LangScope.currentLangId(), siteId
                );
            } catch (Exception ignored) {}
        }
        viewData.put("categories", categories);

        // Platforms/modules are site-scoped (PHP: $siteInfo->platform via platform_site
        // pivot, and Module::where('site_id', $site_id)), not the full tables.
        List<?> sitePlatforms = (platformRepository != null && siteId != null)
                ? platformRepository.findAllBySiteId(siteId) : Collections.emptyList();
        List<?> siteModules = (moduleRepository != null && siteId != null)
                ? moduleRepository.findAllBySiteId(siteId) : Collections.emptyList();
        viewData.put("platforms", sitePlatforms);
        viewData.put("microsites", Collections.emptyList());
        viewData.put("allModules", siteModules);
        viewData.put("allPlatforms", sitePlatforms);
        viewData.put("allSites", siteRepository != null ? siteRepository.findAll() : Collections.emptyList());
        boolean isSuperAdmin = userOperations != null && userOperations.isSuperAdmin();
        Set<String> rights = isSuperAdmin
                ? Set.of("read", "edit", "delete", "publish", "add")
                : (userOperations != null ? userOperations.getUserRights() : Set.of("read"));
        viewData.put("userRights", rights);
        // PHP: $isAdmin ? false : CmsPermission::isReadyOnly(module_id, user_id)
        Long currentUserId = userOperations != null ? userOperations.getUserId() : null;
        viewData.put("isModuleReadonly", permissionService != null && permissionService.isReadOnly(currentUserId, "homepage"));
        viewData.put("controllerName", "homepage");
        viewData.put("activeController", "homepage");
        viewData.put("moduleName", "Page Manager");

        return viewRenderer.render(viewRenderer.view("homepage/index"), viewData, model);
    }

    @PostMapping("/saveSettings")
    @ResponseBody
    public ResponseEntity<?> saveSettings(@RequestBody Map<String, Object> payload) {
        if (jdbcTemplate == null) return ResponseEntity.ok(Map.of("isSaved", true));
        try {
            Map<String, Object> where = (Map<String, Object>) payload.get("where");
            List<Map<String, Object>> data = (List<Map<String, Object>>) payload.get("data");

            if (where == null || !canManageSites(where.get("site_id"))) return siteDenied("isSaved");
            long siteId = Long.parseLong(where.get("site_id").toString());
            long platformId = Long.parseLong(where.get("platform_id").toString());
            long categoryId = Long.parseLong(where.get("category_id").toString());
            long micrositeId = where.get("microsite_id") != null ? Long.parseLong(where.get("microsite_id").toString()) : 0L;
            Long userId = userOperations != null ? userOperations.getUserId() : 1L;

            // Delete old settings for this context
            jdbcTemplate.update(
                    "DELETE FROM module_site WHERE site_id = ? AND platform_id = ? AND category_id = ? AND (microsite_id = ? OR microsite_id IS NULL OR ? = 0)",
                    siteId, platformId, categoryId, micrositeId, micrositeId
            );

            // Insert new module positioning
            if (data != null) {
                for (Map<String, Object> hookGroup : data) {
                    Object hookIdObj = hookGroup.get("hook_id");
                    if (hookIdObj == null) continue;
                    long hookId = Long.parseLong(hookIdObj.toString());
                    List<Map<String, Object>> modules = (List<Map<String, Object>>) hookGroup.get("modules");
                    if (modules != null) {
                        for (Map<String, Object> m : modules) {
                            Object modIdObj = m.get("module_id");
                            if (modIdObj == null) modIdObj = m.get("id");
                            if (modIdObj == null) continue;
                            long moduleId = Long.parseLong(modIdObj.toString());
                            int position = m.get("position") != null ? Integer.parseInt(m.get("position").toString()) : 1;

                            jdbcTemplate.update(
                                    "INSERT INTO module_site (site_id, platform_id, category_id, hook_id, module_id, position, publish_status, insert_by, update_by, approved_by, microsite_id, created_at, updated_at) " +
                                    "VALUES (?, ?, ?, ?, ?, ?, 1, ?, ?, ?, ?, NOW(), NOW())",
                                    siteId, platformId, categoryId, hookId, moduleId, position, userId, userId, userId, micrositeId
                            );
                        }
                    }
                }
            }
            return ResponseEntity.ok(Map.of("isSaved", true));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("isSaved", false, "error", e.getMessage()));
        }
    }

    @PostMapping("/removeModules")
    @ResponseBody
    @org.hashtagcms.common.web.AdminAction("delete")
    @SuppressWarnings("unchecked")
    public ResponseEntity<?> removeModules(@RequestBody Map<String, Object> payload) {
        if (jdbcTemplate == null) return ResponseEntity.ok(Map.of("isSaved", true));
        try {
            Map<String, Object> raw = (Map<String, Object>) payload.get("where");
            if (raw == null) return ResponseEntity.ok(Map.of("isSaved", true));
            if (!canManageSites(raw.get("site_id"))) return siteDenied("isSaved");
            boolean applicableForAllPlatforms = Boolean.TRUE.equals(payload.get("applicableForAllPlatforms"))
                    || "true".equals(String.valueOf(payload.get("applicableForAllPlatforms")))
                    || "1".equals(String.valueOf(payload.get("applicableForAllPlatforms")));
            Map<String, Object> where = moduleSiteWhere(raw, applicableForAllPlatforms);
            if (where == null) {
                return ResponseEntity.unprocessableEntity().body(Map.of("isSaved", false,
                        "error", "site_id, platform_id and category_id are required."));
            }
            // Column names come only from MODULE_SITE_FILTERS, never from the request.
            StringBuilder sql = new StringBuilder("DELETE FROM module_site WHERE 1=1");
            List<Object> params = new ArrayList<>();
            for (Map.Entry<String, Object> entry : where.entrySet()) {
                sql.append(" AND ").append(entry.getKey()).append(" = ?");
                params.add(entry.getValue());
            }
            jdbcTemplate.update(sql.toString(), params.toArray());
            return ResponseEntity.ok(Map.of("isSaved", true));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("isSaved", false, "error", String.valueOf(e.getMessage())));
        }
    }

    /**
     * PHP-parity: {@code HomepageController::copyData}. A source {@code platform_id} of
     * {@code 0} means "all platforms": the copy is repeated for every platform of the
     * target site, with the same platform id on both sides.
     */
    @PostMapping("/copyData")
    @ResponseBody
    @SuppressWarnings("unchecked")
    public ResponseEntity<?> copyData(@RequestBody Map<String, Object> payload) {
        if (jdbcTemplate == null) return ResponseEntity.ok(Map.of("success", true));
        Long userId = userOperations != null ? userOperations.getUserId() : 1L;
        if (permissionService != null && userOperations != null && userId != null && !permissionService.canWrite(userId, "homepage")) {
            return ResponseEntity.status(403).body(Map.of("success", false, "message", "You don't have write access to this module."));
        }
        try {
            Map<String, Object> fromData = (Map<String, Object>) payload.get("fromData");
            Map<String, Object> toData = (Map<String, Object>) payload.get("toData");
            if (fromData == null || toData == null || !canManageSites(fromData.get("site_id"), toData.get("site_id"))) {
                return siteDenied("success");
            }

            long fromSiteId = Long.parseLong(fromData.get("site_id").toString());
            long fromPlatformId = Long.parseLong(fromData.get("platform_id").toString());
            long fromCategoryId = Long.parseLong(fromData.get("category_id").toString());

            long toSiteId = Long.parseLong(toData.get("site_id").toString());
            long toPlatformId = Long.parseLong(toData.get("platform_id").toString());
            long toCategoryId = Long.parseLong(toData.get("category_id").toString());

            if (fromPlatformId == 0) {
                List<Long> platformIds = jdbcTemplate.queryForList(
                        "SELECT platform_id FROM platform_site WHERE site_id = ?", Long.class, toSiteId);
                for (Long platformId : platformIds) {
                    copyModules(fromSiteId, platformId, fromCategoryId, toSiteId, platformId, toCategoryId, userId);
                }
            } else {
                copyModules(fromSiteId, fromPlatformId, fromCategoryId, toSiteId, toPlatformId, toCategoryId, userId);
            }

            return ResponseEntity.ok(Map.of("success", true));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", String.valueOf(e.getMessage())));
        }
    }

    /** Replaces the target category/platform's module layout with the source's. */
    private void copyModules(long fromSiteId, long fromPlatformId, long fromCategoryId,
                             long toSiteId, long toPlatformId, long toCategoryId, Long userId) {
        List<Map<String, Object>> sourceModules = jdbcTemplate.queryForList(
                "SELECT * FROM module_site WHERE site_id = ? AND platform_id = ? AND category_id = ? AND deleted_at IS NULL",
                fromSiteId, fromPlatformId, fromCategoryId
        );

        jdbcTemplate.update(
                "DELETE FROM module_site WHERE site_id = ? AND platform_id = ? AND category_id = ?",
                toSiteId, toPlatformId, toCategoryId
        );

        for (Map<String, Object> row : sourceModules) {
            jdbcTemplate.update(
                    "INSERT INTO module_site (site_id, platform_id, category_id, hook_id, module_id, position, publish_status, insert_by, update_by, approved_by, microsite_id, created_at, updated_at) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW(), NOW())",
                    toSiteId, toPlatformId, toCategoryId, row.get("hook_id"), row.get("module_id"),
                    row.get("position"), row.get("publish_status"), userId, userId, userId, row.get("microsite_id")
            );
        }
    }

    /** Nothing to add or edit here: back to the module (PHP parity). */
    @GetMapping({"/create", "/add", "/edit", "/edit/{id}"})
    public String noForm(jakarta.servlet.http.HttpServletRequest request) {
        return MenuModule.redirectToIndex(request, "homepage");
    }
}
