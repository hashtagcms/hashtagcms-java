package org.hashtagcms.frontend.controller;

import org.hashtagcms.core.model.Site;
import org.hashtagcms.core.repo.jparepos.SiteRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.List;
import java.util.Map;

/**
 * Blog data — Java counterpart of the PHP {@code BlogController}. Provides the blog
 * listing and a single blog "story" as JSON (headless-friendly), scoped to the
 * configured frontend site.
 *
 * <p>The PHP {@code index} enriches the CMS-rendered blog-home page with a latest-posts
 * module; that themed HTML rendering flows through the CMS page pipeline (the {@code /blog}
 * category already renders via HomeController). This controller exposes the underlying
 * data so a template or SPA can render the list/detail.</p>
 */
// Named explicitly: the admin panel's default /admin/blog controller is the bean
// "blogController" (overridable by name), and a second bean of that name here made the
// admin one back off, so /admin/blog answered 404.
@Controller("frontendBlogController")
@RequiredArgsConstructor
public class BlogController {

    private final JdbcTemplate jdbcTemplate;
    private final SiteRepository siteRepository;

    @Value("${htcms.frontend.site:}")
    private String siteContext;

    private volatile Long cachedSiteId;

    /** Latest published blog posts (default category {@code blog}). */
    @GetMapping({"/blog/latest", "/blog/stories"})
    @ResponseBody
    public List<Map<String, Object>> latest(@RequestParam(required = false) String category,
                                            @RequestParam(required = false) Long lang,
                                            @RequestParam(defaultValue = "10") int limit) {
        String cat = (category != null && !category.isBlank()) ? category : "blog";
        int safe = Math.max(1, Math.min(limit, 100));
        return jdbcTemplate.queryForList(
                "SELECT p.id, p.link_rewrite, p.category_id, p.read_count, p.created_at, " +
                "c.link_rewrite AS category_link_rewrite, pl.name, pl.title, pl.description " +
                "FROM pages p JOIN page_langs pl ON pl.page_id = p.id AND pl.lang_id = ? " +
                "JOIN categories c ON c.id = p.category_id " +
                "WHERE p.site_id = ? AND p.content_type = 'blog' AND p.publish_status = 1 " +
                "AND p.deleted_at IS NULL AND c.link_rewrite = ? " +
                "AND (p.publish_at IS NULL OR p.publish_at <= NOW()) " +
                "ORDER BY p.created_at DESC, p.id DESC LIMIT " + safe,
                langId(lang), siteId(), cat);
    }

    /**
     * PHP-parity: {@code BlogController::story} — a single blog post. Accepts
     * {@code /blog/story/{slug}} or {@code /blog/story/{category}/{slug}}.
     */
    @GetMapping({"/blog/story/{slug}", "/blog/story/{category}/{slug}"})
    @ResponseBody
    public ResponseEntity<?> story(@PathVariable String slug,
                                   @PathVariable(required = false) String category,
                                   @RequestParam(required = false) Long lang) {
        String cat = (category != null && !category.isBlank()) ? category : "blog";
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT p.id, p.link_rewrite, p.category_id, p.read_count, p.created_at, " +
                "c.link_rewrite AS category_link_rewrite, pl.name, pl.title, pl.description, pl.page_content " +
                "FROM pages p JOIN page_langs pl ON pl.page_id = p.id AND pl.lang_id = ? " +
                "JOIN categories c ON c.id = p.category_id " +
                "WHERE p.site_id = ? AND p.content_type = 'blog' AND p.publish_status = 1 " +
                "AND p.deleted_at IS NULL AND c.link_rewrite = ? AND p.link_rewrite = ? LIMIT 1",
                langId(lang), siteId(), cat, slug);
        if (rows.isEmpty()) {
            return ResponseEntity.status(404).body(Map.of("message", "Blog post not found"));
        }
        return ResponseEntity.ok(rows.get(0));
    }

    private Long langId(Long lang) {
        return lang != null ? lang : org.hashtagcms.core.config.Constants.DEFAULT_LANG_ID;
    }

    private Long siteId() {
        Long id = cachedSiteId;
        if (id == null) {
            Site site = (siteContext == null || siteContext.isBlank()) ? null : siteRepository.findByContext(siteContext);
            id = site != null ? site.getId() : 1L;
            cachedSiteId = id;
        }
        return id;
    }
}
