package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.cmsmodel.PageWrapper;
import org.hashtagcms.admin.service.ViewRenderer;
import org.hashtagcms.admin.util.HashtagCmsValidator;
import org.hashtagcms.common.web.HashtagAdminController;
import org.hashtagcms.core.config.DataWhere;
import org.hashtagcms.core.model.Page;
import org.hashtagcms.core.repo.jparepos.CategoryRepository;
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
 * Default {@code /page} admin controller.
 * Registered as an overridable default bean in {@code AdminAutoConfiguration}.
 */
@HashtagAdminController
@RequestMapping("/page")
public class PageController extends BaseController<Page, Long> {



    @Autowired private CategoryRepository categoryRepository;
    @Autowired private PlatformRepository platformRepository;
    @Autowired private HashtagCmsValidator validator;
    @Autowired private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    public PageController(PageWrapper pageWrapper) {
        super(pageWrapper);
    }

    /**
     * PHP-parity: {@code PageController::getParentCategory} — pages of a given
     * {@code content_type} within a category (for the active site), each with its
     * language row, used to populate the "parent page" picker. Accepts GET or POST.
     */
    @org.springframework.web.bind.annotation.RequestMapping(
            value = "/getParentCategory",
            method = {org.springframework.web.bind.annotation.RequestMethod.GET,
                      org.springframework.web.bind.annotation.RequestMethod.POST})
    @org.springframework.web.bind.annotation.ResponseBody
    public List<Map<String, Object>> getParentCategory(
            @RequestParam(value = "content_type", required = false, defaultValue = "page") String contentType,
            @RequestParam(value = "category_id", required = false) Long categoryId,
            @RequestParam(value = "lang_id", required = false) Long langId) {
        if (categoryId == null) return java.util.Collections.emptyList();
        Long siteId = (viewRenderer != null) ? viewRenderer.getActiveAdminSiteId() : 1L;
        Long lang = (langId != null) ? langId : org.hashtagcms.core.config.Constants.DEFAULT_LANG_ID;
        return jdbcTemplate.queryForList(
                "SELECT p.id, p.link_rewrite, p.category_id, p.content_type, " +
                "COALESCE(pl.name, p.link_rewrite) AS name, pl.title AS title " +
                "FROM pages p LEFT JOIN page_langs pl ON pl.page_id = p.id AND pl.lang_id = ? " +
                "WHERE p.content_type = ? AND p.category_id = ? AND p.site_id = ? AND p.deleted_at IS NULL " +
                "ORDER BY p.id ASC",
                lang, contentType, categoryId, siteId);
    }

    
    protected void configure() {
        dataFields("id", "lang.name as name", "category.link_rewrite as category", "platform.name as platform", "link_rewrite", "read_count", "publish_status", "updated_at");
        dataWith("lang", "category", "platform");
        actionFields("edit", "delete");
        dataWhere(new DataWhere("content_type", "=", "page"));

        bindData("categories", () -> categoryRepository.findAll());
        bindData("contentCategories", () -> categoryRepository.findAll());
        bindData("platforms", () -> platformRepository.findAll());
        bindData("targetTypes", () -> List.of("_blank", "_self", "_parent", "_top"));
        bindData("relationTypes", () -> List.of("alternate", "author", "bookmark", "external", "help", "license", "next", "nofollow", "noreferrer", "noopener", "prev", "search", "tag"));
        bindData("menuPlacements", () -> List.of("header", "footer", "sidebar", "none"));
        bindData("defaultContentType", () -> "page");
    }

    @PostMapping("/save")
    public String store(@RequestParam Map<String, Object> request, Model model) {
        var validation = validator.validate(request, Map.of(
                "lang_name", "required|max:255",
                "link_rewrite", "required|max:255",
                "category_id", "required"
        ));
        if (validation.fails()) return validationError(validation, request, model);

        Map<String, Object> saveData = pick(request,
                "id", "category_id", "platform_id", "link_rewrite", "content_type",
                "publish_status", "enable_comments", "exclude_in_listing", "menu_placement", "site_id",
                "alias", "required_login", "parent_id", "header_content", "footer_content");
        saveData.putIfAbsent("content_type", "page");
        if (!saveData.containsKey("alias") || saveData.get("alias") == null || saveData.get("alias").toString().isBlank()) {
            saveData.put("alias", saveData.get("link_rewrite"));
        }
        saveData.putIfAbsent("site_id", 1L);

        Map<String, Object> langData = pick(request,
                "lang_name", "lang_title", "lang_description", "lang_page_content",
                "lang_target", "lang_link_relation", "lang_meta_title", "lang_meta_keywords",
                "lang_meta_description", "lang_meta_robots", "lang_meta_canonical", "lang_active_key");

        Map<String, Object> cleanLangData = new HashMap<>();
        for (var entry : langData.entrySet()) {
            String key = entry.getKey().startsWith("lang_") ? entry.getKey().substring(5) : entry.getKey();
            cleanLangData.put(key, entry.getValue());
        }

        if (cleanLangData.get("title") == null || cleanLangData.get("title").toString().isBlank()) {
            cleanLangData.put("title", cleanLangData.get("name"));
        }
        if (cleanLangData.containsKey("target") && (cleanLangData.get("target") == null || cleanLangData.get("target").toString().isBlank())) {
            cleanLangData.put("target", null);
        }
        if (cleanLangData.containsKey("link_relation") && (cleanLangData.get("link_relation") == null || cleanLangData.get("link_relation").toString().isBlank())) {
            cleanLangData.put("link_relation", null);
        }
        cleanLangData.putIfAbsent("page_content", "");

        Long userId = (viewRenderer != null && viewRenderer.getUser() != null) ? viewRenderer.getUser().getId() : 1L;
        boolean isCreate = !request.containsKey("id") || "0".equals(String.valueOf(request.get("id"))) || String.valueOf(request.get("id")).isBlank();
        if (isCreate) saveData.put("insert_by", userId);
        saveData.put("update_by", userId);

        return saveWithLang(request, saveData, cleanLangData, model);
    }
}
