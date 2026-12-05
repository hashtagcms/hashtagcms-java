package org.hashtagcms.frontend.controller;

import org.hashtagcms.core.model.Comment;
import org.hashtagcms.core.model.Contact;
import org.hashtagcms.core.model.Site;
import org.hashtagcms.core.model.Subscriber;
import org.hashtagcms.core.repo.jparepos.CommentRepository;
import org.hashtagcms.core.repo.jparepos.ContactRepository;
import org.hashtagcms.core.repo.jparepos.SiteRepository;
import org.hashtagcms.core.repo.jparepos.SubscriberRepository;
import org.hashtagcms.core.util.PublicFormRules;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.Map;

/**
 * Public (non-auth) frontend form submissions — contact, newsletter and blog
 * comments — mirroring the PHP HashtagCMS endpoints. AJAX submissions (the web-sdk
 * components) receive JSON; plain form posts are redirected back.
 */
@Slf4j
@Controller
@RequiredArgsConstructor
public class FrontendFormController {

    private final ContactRepository contactRepository;
    private final SubscriberRepository subscriberRepository;
    private final CommentRepository commentRepository;
    private final SiteRepository siteRepository;
    private final org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    @Value("${htcms.fe.site:}")
    private String siteContext;

    private volatile Long cachedSiteId;

    @PostMapping("/common/contact")
    @ResponseBody
    public ResponseEntity<?> contact(@RequestParam(required = false) String name,
                                     @RequestParam(required = false) String email,
                                     @RequestParam(required = false) String phone,
                                     @RequestParam(required = false) String comment) {
        name = trim(name); email = trim(email); phone = trim(phone);
        Map<String, java.util.List<String>> errors = PublicFormRules.validateContact(name, email, phone, comment);
        if (!errors.isEmpty()) return invalid(errors);
        Contact c = Contact.builder()
                .siteId(siteId()).name(name).email(email).phone(phone).comment(PublicFormRules.sanitize(comment))
                .build();
        contactRepository.save(c);
        return ResponseEntity.ok(Map.of("success", true, "isSaved", true, "status", 200,
                "message", "Thank you! Your message has been received."));
    }

    @PostMapping("/common/newsletter")
    @ResponseBody
    public ResponseEntity<?> newsletter(@RequestParam(required = false) String email) {
        email = trim(email);
        Map<String, java.util.List<String>> errors = PublicFormRules.validateSubscriber(email);
        if (!errors.isEmpty()) return invalid(errors);
        // PHP saveSubscriber: one subscription per (email, site).
        if (subscriberRepository.countByEmailAndSiteIdAndDeletedAtIsNull(email, siteId()) > 0) {
            return ResponseEntity.ok(Map.of("success", true, "isSaved", false, "status", 200,
                    "message", "You are already subscribed with us."));
        }
        Subscriber s = Subscriber.builder()
                .siteId(siteId()).email(email).subscribedFor("newsletter")
                .build();
        subscriberRepository.save(s);
        return ResponseEntity.ok(Map.of("success", true, "isSaved", true, "status", 200,
                "message", "You're subscribed. Thank you!"));
    }

    /** PHP-parity: {@code CommonController::newsletter} aliases (subscribe/configure). */
    @PostMapping({"/common/subscribe", "/common/configure"})
    @ResponseBody
    public ResponseEntity<?> subscribe(@RequestParam(required = false) String email) {
        return newsletter(email);
    }

    /** PHP-parity: {@code CommonController::test} — simple health/echo endpoint. */
    @org.springframework.web.bind.annotation.RequestMapping(value = "/common/test",
            method = {org.springframework.web.bind.annotation.RequestMethod.GET,
                      org.springframework.web.bind.annotation.RequestMethod.POST})
    @ResponseBody
    public ResponseEntity<?> test() {
        return ResponseEntity.ok(Map.of("status", 200, "message", "ok"));
    }

    /**
     * PHP-parity: {@code CommentController::getComments} — comments for a category and/or
     * page (site-scoped), newest first by default. Returns [] unless a category or page
     * is given.
     */
    @org.springframework.web.bind.annotation.RequestMapping(value = "/comment/getComments",
            method = {org.springframework.web.bind.annotation.RequestMethod.GET,
                      org.springframework.web.bind.annotation.RequestMethod.POST})
    @ResponseBody
    public java.util.List<Map<String, Object>> getComments(
            @RequestParam(name = "category_id", required = false, defaultValue = "0") Long categoryId,
            @RequestParam(name = "page_id", required = false, defaultValue = "0") Long pageId,
            @RequestParam(name = "order", required = false, defaultValue = "desc") String order) {
        if ((categoryId == null || categoryId <= 0) && (pageId == null || pageId <= 0)) {
            return java.util.Collections.emptyList();
        }
        String dir = "asc".equalsIgnoreCase(order) ? "ASC" : "DESC";
        StringBuilder sql = new StringBuilder(
                "SELECT id, parent_id, name, comment, category_id, page_id, user_id, created_at " +
                "FROM comments WHERE site_id = ? AND deleted_at IS NULL");
        java.util.List<Object> args = new java.util.ArrayList<>();
        args.add(siteId());
        if (categoryId != null && categoryId > 0) { sql.append(" AND category_id = ?"); args.add(categoryId); }
        if (pageId != null && pageId > 0) { sql.append(" AND page_id = ?"); args.add(pageId); }
        sql.append(" ORDER BY id ").append(dir);
        return jdbcTemplate.queryForList(sql.toString(), args.toArray());
    }

    @PostMapping("/comment/saveComment")
    public String saveComment(@RequestParam String name,
                              @RequestParam String email,
                              @RequestParam String comment,
                              @RequestParam(name = "category_id", required = false) Long categoryId,
                              @RequestParam(name = "page_id", required = false) Long pageId,
                              HttpServletRequest request) {
        Comment c = Comment.builder()
                .siteId(siteId()).name(name).email(email).comment(PublicFormRules.sanitize(comment))
                .categoryId(categoryId).pageId(pageId)
                .build();
        commentRepository.save(c);
        // Referer is an absolute URL (no context re-prepend); the fallback "/" is
        // context-relative so Spring adds the context path once. Only trust it when
        // it's same-origin: the header is attacker-controlled (a cross-site form POST
        // to this endpoint carries the attacker's own page as Referer), so redirecting
        // to it unchecked is an open redirect — e.g. a phishing page right after a
        // legitimate-looking "comment saved" action.
        String ref = sameOriginOrNull(request, request.getHeader("referer"));
        return "redirect:" + (ref != null ? ref : "/");
    }

    /** PHP processAction: a failed validation answers 422 with the field errors. */
    private static ResponseEntity<?> invalid(Map<String, java.util.List<String>> errors) {
        return ResponseEntity.status(422).body(Map.of("success", false, "isSaved", false, "status", 422, "message", errors));
    }

    private static String trim(String value) {
        return value == null ? null : value.trim();
    }

    /** Null unless {@code url} is absolute and shares the request's scheme+host+port. */
    private static String sameOriginOrNull(HttpServletRequest request, String url) {
        if (url == null || url.isBlank()) {
            return null;
        }
        try {
            java.net.URI uri = java.net.URI.create(url);
            if (uri.getHost() == null) {
                return null; // not absolute — refuse rather than guess at intent
            }
            int port = uri.getPort() != -1 ? uri.getPort() : defaultPortFor(uri.getScheme());
            int requestPort = request.getServerPort();
            boolean sameOrigin = uri.getScheme() != null && uri.getScheme().equalsIgnoreCase(request.getScheme())
                    && uri.getHost().equalsIgnoreCase(request.getServerName())
                    && port == requestPort;
            return sameOrigin ? url : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static int defaultPortFor(String scheme) {
        return "https".equalsIgnoreCase(scheme) ? 443 : 80;
    }

    /** Numeric site id resolved once from the configured site context. */
    private Long siteId() {
        Long id = cachedSiteId;
        if (id == null) {
            Site site = siteContext == null || siteContext.isBlank() ? null : siteRepository.findByContext(siteContext);
            id = site != null ? site.getId() : 1L;
            cachedSiteId = id;
        }
        return id;
    }
}
