package org.hashtagcms.frontend.controller;

import org.hashtagcms.api.gateway.ContentGateway;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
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
 *
 * <p>Rows have the keys of PHP's {@code PageResource}, as the API's {@code sites/v1/blog/latests} returns them.
 * {@code lang} is an ISO code; without one the configured {@code htcms.frontend.lang} is used.</p>
 */
// Named explicitly: the admin panel's default /admin/blog controller is the bean
// "blogController" (overridable by name), and a second bean of that name here made the
// admin one back off, so /admin/blog answered 404.
@Controller("frontendBlogController")
@org.hashtagcms.frontend.config.ConditionalOnFrontendPublicRoutes
@RequiredArgsConstructor
public class BlogController {

    private final ContentGateway contentGateway;
    private final org.hashtagcms.frontend.web.SiteResolver siteResolver;

    @Value("${htcms.frontend.lang:en}")
    private String defaultLang = "en";

    /** Latest published blog posts (default category {@code blog}). */
    @GetMapping({"/blog/latest", "/blog/stories"})
    @ResponseBody
    public List<Map<String, Object>> latest(@RequestParam(required = false) String category,
                                            @RequestParam(required = false) String lang,
                                            @RequestParam(defaultValue = "10") int limit,
                                            jakarta.servlet.http.HttpServletRequest request) {
        String cat = (category != null && !category.isBlank()) ? category : "blog";
        return contentGateway.latestBlogs(siteResolver.context(request), lang(lang), null, cat, Math.max(1, Math.min(limit, 100)), 1);
    }

    /**
     * PHP-parity: {@code BlogController::story} — a single blog post. Accepts
     * {@code /blog/story/{slug}} or {@code /blog/story/{category}/{slug}}.
     */
    @GetMapping({"/blog/story/{slug}", "/blog/story/{category}/{slug}"})
    @ResponseBody
    public ResponseEntity<?> story(@PathVariable String slug,
                                   @PathVariable(required = false) String category,
                                   @RequestParam(required = false) String lang,
                                   jakarta.servlet.http.HttpServletRequest request) {
        String cat = (category != null && !category.isBlank()) ? category : "blog";
        return contentGateway.blogStory(siteResolver.context(request), lang(lang), cat, slug)
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.status(404).body(Map.of("message", "Blog post not found")));
    }

    private String lang(String lang) {
        return lang != null && !lang.isBlank() ? lang.trim() : defaultLang;
    }
}
