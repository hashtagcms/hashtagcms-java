package org.hashtagcms.admin.controller;

import org.hashtagcms.common.web.HashtagAdminController;
import org.hashtagcms.admin.cmsmodel.PageWrapper;
import org.hashtagcms.admin.util.HashtagCmsValidator;
import org.hashtagcms.support.config.DataWhere;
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

        bindData("categories", () -> categoryRepository.findAllBySiteId(org.hashtagcms.core.eloquent.scope.SiteScope.currentSiteId()));
        bindData("contentCategories", () -> PageSaveSupport.dynamicCategories(categoryRepository.findAllBySiteId(org.hashtagcms.core.eloquent.scope.SiteScope.currentSiteId()),
                viewRenderer != null ? viewRenderer.getActiveAdminSiteId() : null));
        bindData("platforms", () -> platformRepository.findAll());
        bindData("targetTypes", () -> List.of("_blank", "_self", "_parent", "_top"));
        bindData("relationTypes", () -> List.of("alternate", "author", "bookmark", "external", "help", "license", "next", "nofollow", "noreferrer", "noopener", "prev", "search", "tag"));
        bindData("menuPlacements", () -> List.of("header", "footer", "sidebar", "none"));
        bindData("defaultContentType", () -> "blog");
        bindData("defaultCategory", () -> PageSaveSupport.dynamicCategories(categoryRepository.findAllBySiteId(org.hashtagcms.core.eloquent.scope.SiteScope.currentSiteId()),
                        viewRenderer != null ? viewRenderer.getActiveAdminSiteId() : null).stream()
                .filter(c -> "blog".equalsIgnoreCase(c.getLinkRewrite()))
                .findFirst().map(Category::getId).orElse(0L));
    }

    @PostMapping("/save")
    public String store(@RequestParam Map<String, Object> request,
                        @RequestParam(value = "img", required = false) org.springframework.web.multipart.MultipartFile img,
                        @RequestParam(value = "attachment", required = false) org.springframework.web.multipart.MultipartFile attachment,
                        Model model) {
        var validation = validator.validate(request, Map.of(
                "lang_name", "required|max:255",
                "link_rewrite", "required|max:255",
                "category_id", "required",
                // PHP BlogPageCommon: lang_page_content is required (QA 2026-12-07, J12).
                "lang_page_content", "required"
        ));
        if (validation.fails()) return validationError(validation, request, model);

        // Same rows as a page (author, alias, title fallback), stored as a blog post.
        Long userId = (viewRenderer != null && viewRenderer.getUser() != null) ? viewRenderer.getUser().getId() : 1L;
        PageSaveSupport.PageRows rows;
        try {
            rows = PageSaveSupport.fromRequest(this::pick, request, "blog", false, userId);
            // PHP BlogPageCommon: uploads go under the module's own folder ("blog").
            PageSaveSupport.putMedia(rows.page(), this::pick, request, file -> upload("blog", file), img, attachment);
        } catch (IllegalArgumentException e) {
            return formWithErrors(request, model, e.getMessage());
        }
        return saveWithLang(request, rows.page(), rows.lang(), model);
    }
}
