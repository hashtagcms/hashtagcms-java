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
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.hashtagcms.core.security.CustomUserDetails;
import org.hashtagcms.frontend.render.PageRenderer;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Map;

/**
 * Public (non-auth) frontend form submissions — contact, newsletter and blog
 * comments — mirroring the PHP HashtagCMS endpoints. AJAX / JSON submissions (the web-sdk
 * components) receive JSON; plain form posts are redirected back with flash attributes
 * ({@code success}, {@code errors}, {@code old}, {@code results}).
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

    @Value("${htcms.frontend.site:}")
    private String siteContext;

    private volatile Long cachedSiteId;

    /** PHP {@code CommonController::contact}. */
    @PostMapping("/common/contact")
    public Object contact(@RequestParam(required = false) String name,
                          @RequestParam(required = false) String email,
                          @RequestParam(required = false) String phone,
                          @RequestParam(required = false) String comment,
                          HttpServletRequest request, RedirectAttributes ra) {
        return respond(request, ra, contactResult(name, email, phone, comment), old(request, "name", "email", "phone", "comment"));
    }

    /** The JSON answer of {@link #contact}. */
    public ResponseEntity<?> contact(String name, String email, String phone, String comment) {
        return json(contactResult(name, email, phone, comment));
    }

    private Map<String, Object> contactResult(String name, String email, String phone, String comment) {
        name = trim(name); email = trim(email); phone = trim(phone);
        Map<String, java.util.List<String>> errors = PublicFormRules.validateContact(name, email, phone, comment);
        if (!errors.isEmpty()) return result(false, errors, 422);
        try {
            contactRepository.save(Contact.builder()
                    .siteId(siteId()).name(name).email(email).phone(phone).comment(PublicFormRules.sanitize(comment))
                    .build());
        } catch (RuntimeException e) {
            log.error("Contact form could not be saved: {}", e.getMessage());
            return result(false, e.getMessage(), 500);
        }
        return result(true, CONTACT_SAVED, 200);
    }

    /** PHP {@code CommonController::newsletter}. */
    @PostMapping({"/common/newsletter", "/common/subscribe", "/common/configure"})
    public Object newsletter(@RequestParam(required = false) String email, HttpServletRequest request, RedirectAttributes ra) {
        return respond(request, ra, newsletterResult(email), old(request, "email"));
    }

    /** The JSON answer of {@link #newsletter}. */
    public ResponseEntity<?> newsletter(String email) {
        return json(newsletterResult(email));
    }

    /** PHP-parity alias of {@link #newsletter(String)}. */
    public ResponseEntity<?> subscribe(String email) {
        return newsletter(email);
    }

    /**
     * PHP {@code saveSubscriber}: one subscription per (email, site). A repeat sign-up gets the same thank-you as a new
     * one (PHP overwrites the "already subscribed" text), so the form does not tell who is subscribed.
     */
    private Map<String, Object> newsletterResult(String email) {
        email = trim(email);
        Map<String, java.util.List<String>> errors = PublicFormRules.validateSubscriber(email);
        if (!errors.isEmpty()) return result(false, errors, 422);
        try {
            if (subscriberRepository.countByEmailAndSiteIdAndDeletedAtIsNull(email, siteId()) == 0) {
                subscriberRepository.save(Subscriber.builder()
                        .siteId(siteId()).email(email).subscribedFor("newsletter")
                        .build());
            }
        } catch (RuntimeException e) {
            log.error("Newsletter sign-up could not be saved: {}", e.getMessage());
            return result(false, e.getMessage(), 500);
        }
        return result(true, SUBSCRIBED, 200);
    }

    /**
     * PHP {@code CommonController::test}: back to the home page with a flash message ({@code ?message=}), shown in the
     * page's message banner; {@code ?error=1} shows it as an error.
     */
    @org.springframework.web.bind.annotation.RequestMapping(value = "/common/test",
            method = {org.springframework.web.bind.annotation.RequestMethod.GET,
                      org.springframework.web.bind.annotation.RequestMethod.POST})
    public String test(@RequestParam(required = false) String error,
                       @RequestParam(required = false) String message,
                       RedirectAttributes ra) {
        boolean isError = error != null && !error.isBlank() && !"0".equals(error) && !"false".equalsIgnoreCase(error);
        if (isError) {
            ra.addFlashAttribute(PageRenderer.CMS_MESSAGE_ERROR, message != null ? message : "This is error message coming from common/test");
        } else {
            ra.addFlashAttribute(PageRenderer.CMS_MESSAGE, message != null ? message : "This is success message coming from common/test");
        }
        return "redirect:/";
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

    /**
     * PHP {@code CommentController::saveComment}: name, email and comment are required. AJAX gets JSON (400 with
     * {@code errors} when invalid; otherwise {@code success}, {@code message}, {@code data}, {@code count}); a plain
     * form post goes back to the page with the errors or the result flashed.
     */
    @PostMapping("/comment/saveComment")
    public Object saveComment(@RequestParam(required = false) String name,
                              @RequestParam(required = false) String email,
                              @RequestParam(required = false) String comment,
                              @RequestParam(name = "category_id", required = false) Long categoryId,
                              @RequestParam(name = "page_id", required = false) Long pageId,
                              @RequestParam(name = "parent_id", required = false) Long parentId,
                              HttpServletRequest request, RedirectAttributes ra) {
        name = trim(name); email = trim(email);
        boolean ajax = wantsJson(request);
        Map<String, java.util.List<String>> errors = commentErrors(name, email, comment);
        if (!errors.isEmpty()) {
            if (ajax) return ResponseEntity.status(400).body(Map.of("success", false, "errors", errors));
            ra.addFlashAttribute("errors", errors);
            ra.addFlashAttribute("old", old(request, "name", "email", "comment"));
            return redirectBack(request);
        }
        Long userId = currentUserId();
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        data.put("name", name);
        data.put("email", email);
        data.put("comment", comment);
        data.put("category_id", categoryId);
        data.put("page_id", pageId);
        if (parentId != null) data.put("parent_id", parentId);
        data.put("site_id", siteId());
        if (userId != null) data.put("user_id", userId);

        String message = "Comment has been posted.";
        boolean success = true;
        try {
            commentRepository.save(Comment.builder()
                    .siteId(siteId()).name(name).email(email).comment(PublicFormRules.sanitize(comment))
                    .categoryId(categoryId).pageId(pageId).parentId(parentId).userId(userId)
                    .build());
        } catch (RuntimeException e) {
            log.error("Comment could not be saved: {}", e.getMessage());
            message = e.getMessage();
            success = false;
        }
        Map<String, Object> results = new java.util.LinkedHashMap<>();
        results.put("success", success);
        results.put("message", message);
        results.put("data", data);
        results.put("count", commentRepository.count());
        if (ajax) return ResponseEntity.ok(results);
        ra.addFlashAttribute("results", results);
        return redirectBack(request);
    }

    /** PHP comment rules: name required|max:255, email required|max:255|email, comment required. */
    static Map<String, java.util.List<String>> commentErrors(String name, String email, String comment) {
        return PublicFormRules.validateContact(name, email, null, comment);
    }

    private static final String CONTACT_SAVED = "Information have been saved successfully.";
    private static final String SUBSCRIBED = "Thank you! You have been subscribed to our newsletter.";

    /** PHP's result array: {@code success}, {@code message} (text or field errors) and {@code status}. */
    private static Map<String, Object> result(boolean success, Object message, int status) {
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("success", success);
        m.put("message", message);
        m.put("status", status);
        return m;
    }

    private static ResponseEntity<?> json(Map<String, Object> result) {
        return ResponseEntity.status((Integer) result.get("status")).body(result);
    }

    /**
     * PHP {@code actionResponse}: JSON for AJAX / JSON requests; otherwise back to the page, with {@code success}
     * flashed, or {@code errors} (field errors, or {@code {error: [message]}}) and the submitted values as {@code old}.
     */
    @SuppressWarnings("unchecked")
    private Object respond(HttpServletRequest request, RedirectAttributes ra, Map<String, Object> result, Map<String, String> old) {
        if (wantsJson(request)) return json(result);
        if (Boolean.TRUE.equals(result.get("success"))) {
            ra.addFlashAttribute("success", result.get("message"));
        } else {
            Object message = result.get("message");
            ra.addFlashAttribute("errors", message instanceof Map<?, ?> map ? map
                    : Map.of("error", java.util.List.of(String.valueOf(message))));
            ra.addFlashAttribute("old", old);
        }
        return redirectBack(request);
    }

    /** Laravel {@code ajax() || expectsJson() || wantsJson()}: an XHR, or JSON as the first accepted type. */
    static boolean wantsJson(HttpServletRequest request) {
        if ("XMLHttpRequest".equalsIgnoreCase(request.getHeader("X-Requested-With"))) return true;
        String accept = request.getHeader("Accept");
        if (accept == null || accept.isBlank()) return false;
        String first = accept.split(",")[0].trim().toLowerCase();
        return first.contains("/json") || first.contains("+json");
    }

    private static Map<String, String> old(HttpServletRequest request, String... fields) {
        Map<String, String> m = new java.util.LinkedHashMap<>();
        for (String f : fields) {
            String v = request.getParameter(f);
            if (v != null) m.put(f, v);
        }
        return m;
    }

    /**
     * Back to the page the form was on. The Referer is used only when it is same-origin: the header is
     * attacker-controlled (a cross-site form POST carries the attacker's page), so trusting it unchecked would be an
     * open redirect. The fallback "/" is context-relative, so Spring adds the context path once.
     */
    static String redirectBack(HttpServletRequest request) {
        String ref = sameOriginOrNull(request, request.getHeader("referer"));
        return "redirect:" + (ref != null ? ref : "/");
    }

    private static Long currentUserId() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        if (a == null || !a.isAuthenticated() || a instanceof AnonymousAuthenticationToken) return null;
        return a.getPrincipal() instanceof CustomUserDetails cud && cud.getUser() != null ? cud.getUser().getId() : null;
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
