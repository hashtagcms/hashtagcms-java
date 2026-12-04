package org.hashtagcms.admin.controller;

import org.hashtagcms.common.web.HashtagAdminController;
import org.hashtagcms.admin.cmsmodel.PageWrapper;
import org.hashtagcms.admin.util.HashtagCmsValidator;
import org.hashtagcms.core.config.DataWhere;
import org.hashtagcms.core.model.Category;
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
 * Default {@code /blog} admin controller.
 * Registered as an overridable default bean in {@code AdminAutoConfiguration}.
 */
@HashtagAdminController
@RequestMapping("/blog")
public class BlogController extends BaseController<Page, Long> {



    @Autowired private CategoryRepository categoryRepository;
    @Autowired private PlatformRepository platformRepository;
    @Autowired private HashtagCmsValidator validator;

    public BlogController(PageWrapper pageWrapper) {
        super(pageWrapper);
    }

    @Override
    protected void configure() {
        dataFields("id", "lang.name as name", "platform.name as platform", "category.link_rewrite as category", "link_rewrite", "read_count", "publish_status", "updated_at");
        dataWith("lang", "category", "platform");
        dataWhere(new DataWhere("content_type", "=", "blog"));
        actionFields("edit", "delete");
        editView("page/addedit");

        bindData("categories", () -> categoryRepository.findAll());
        bindData("contentCategories", () -> categoryRepository.findAll());
        bindData("platforms", () -> platformRepository.findAll());
        bindData("targetTypes", () -> List.of("_blank", "_self", "_parent", "_top"));
        bindData("relationTypes", () -> List.of("alternate", "author", "bookmark", "external", "help", "license", "next", "nofollow", "noreferrer", "noopener", "prev", "search", "tag"));
        bindData("menuPlacements", () -> List.of("header", "footer", "sidebar", "none"));
        bindData("defaultContentType", () -> "blog");
        bindData("defaultCategory", () -> categoryRepository.findAll().stream()
                .filter(c -> "blog".equalsIgnoreCase(c.getLinkRewrite()))
                .findFirst().map(Category::getId).orElse(0L));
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
                "publish_status", "enable_comments", "exclude_in_listing", "menu_placement", "site_id");
        saveData.put("content_type", "blog");

        Map<String, Object> langData = pick(request,
                "lang_name", "lang_title", "lang_description", "lang_page_content",
                "lang_target", "lang_link_relation", "lang_meta_title", "lang_meta_keywords",
                "lang_meta_description", "lang_meta_robots", "lang_meta_canonical");

        Map<String, Object> cleanLangData = new HashMap<>();
        for (var entry : langData.entrySet()) {
            String key = entry.getKey().startsWith("lang_") ? entry.getKey().substring(5) : entry.getKey();
            cleanLangData.put(key, entry.getValue());
        }

        return saveWithLang(request, saveData, cleanLangData, model);
    }
}
