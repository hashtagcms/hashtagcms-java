package org.hashtagcms.api.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.hashtagcms.api.gateway.DatabaseInteractionGateway;
import org.hashtagcms.api.gateway.InteractionGateway;
import org.hashtagcms.api.service.ApiTokenService;
import org.hashtagcms.core.model.Site;
import org.hashtagcms.core.repo.jparepos.CommentRepository;
import org.hashtagcms.core.repo.jparepos.ContactRepository;
import org.hashtagcms.core.repo.jparepos.SiteRepository;
import org.hashtagcms.core.repo.jparepos.SubscriberRepository;
import org.hashtagcms.support.security.InternalKey;
import org.hashtagcms.support.util.PublicFormRules;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Comments on a category or page: list them and post one. The frontend's comment form uses these in {@code api}
 * mode; in {@code database} mode it calls the same code ({@link DatabaseInteractionGateway}) in process. PHP has the
 * same two endpoints.
 *
 * <ul>
 *   <li>{@code GET .../public/common/v1/comments?site=&category_id=&page_id=&order=desc}: the site's comments, by id,
 *       newest first unless {@code order=asc}; an empty list without a category or page.</li>
 *   <li>{@code POST .../public/common/v1/comment}: {@code name}, {@code email} and {@code comment} are required
 *       (400 with the field errors otherwise); {@code category_id}, {@code page_id}, {@code parent_id} are optional.
 *       The comment belongs to the user of the bearer token, if any. A caller that sends the internal key (the
 *       frontend) may name the user with {@code user_id} instead, since it signs visitors in itself.</li>
 * </ul>
 *
 * <p>Both need a known site ({@code site} or {@code x-site}); without one they answer 400, as contact and
 * newsletter do.</p>
 */
@RestController
@org.hashtagcms.api.config.ConditionalOnApiRoutes
public class ApiCommentController {

    private final SiteRepository siteRepository;
    private final ApiTokenService tokenService;
    private final InteractionGateway comments;

    @Value("${htcms.api.internal-key:${HTCMS_API_INTERNAL_KEY:}}")
    private String internalKey = "";

    public ApiCommentController(ContactRepository contactRepository, SubscriberRepository subscriberRepository,
                                CommentRepository commentRepository, SiteRepository siteRepository,
                                JdbcTemplate jdbcTemplate, ApplicationEventPublisher eventPublisher,
                                ApiTokenService tokenService) {
        this.siteRepository = siteRepository;
        this.tokenService = tokenService;
        // The same queries as a bundled frontend's comments; not the InteractionGateway bean, which in api mode is
        // the frontend's HTTP gateway.
        this.comments = new DatabaseInteractionGateway(contactRepository, subscriberRepository, commentRepository,
                siteRepository, jdbcTemplate, eventPublisher);
    }

    void setInternalKey(String internalKey) {
        this.internalKey = internalKey;
    }

    @GetMapping("/public/common/v1/comments")
    public ResponseEntity<?> list(@RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        String site = knownSite(param("site", body, request), request);
        if (site == null) return siteRequired();
        Long categoryId;
        Long pageId;
        try {
            categoryId = ApiCommonController.optionalInteger(param("category_id", body, request));
            pageId = ApiCommonController.optionalInteger(param("page_id", body, request));
        } catch (NumberFormatException e) {
            return ResponseEntity.status(422).body(Map.of("success", false, "message", "Invalid data format"));
        }
        boolean newestFirst = !"asc".equalsIgnoreCase(param("order", body, request));
        return ResponseEntity.ok(comments.comments(site, categoryId, pageId, newestFirst));
    }

    @PostMapping("/public/common/v1/comment")
    public ResponseEntity<?> save(@RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        String name = param("name", body, request);
        String email = param("email", body, request);
        String comment = param("comment", body, request);
        Map<String, List<String>> errors = new LinkedHashMap<>(PublicFormRules.validateContact(name, email, null, comment));
        // PHP parity (QA 2026-12-07): a comment belongs to a category; say so instead of "could not be posted".
        String rawCategory = param("category_id", body, request);
        if (rawCategory == null) {
            errors.put("category_id", List.of("category_id is required: a comment belongs to a category (and optionally a page in it)."));
        } else if (!rawCategory.matches("-?\\d+")) {
            errors.put("category_id", List.of("category_id must be a number."));
        }
        // PHP parity: page_id and parent_id are "nullable|integer" rules there, so a bad one is a 400 like the rest.
        for (String field : List.of("page_id", "parent_id")) {
            String raw = param(field, body, request);
            if (raw != null && !raw.isBlank() && !raw.matches("-?\\d+")) {
                errors.put(field, List.of(field + " must be a number."));
            }
        }
        if (!errors.isEmpty()) {
            return ResponseEntity.status(400).body(Map.of("success", false, "message", errors));
        }
        String site = knownSite(param("site", body, request), request);
        if (site == null) return siteRequired();
        Long categoryId;
        Long pageId;
        Long parentId;
        Long userId;
        try {
            categoryId = ApiCommonController.optionalInteger(param("category_id", body, request));
            pageId = ApiCommonController.optionalInteger(param("page_id", body, request));
            parentId = ApiCommonController.optionalInteger(param("parent_id", body, request));
            userId = tokenService.resolveUserId(request.getHeader("Authorization"));
            if (userId == null && InternalKey.matches(request, internalKey)) {
                userId = ApiCommonController.optionalInteger(param("user_id", body, request));
            }
        } catch (NumberFormatException e) {
            return ResponseEntity.status(422).body(Map.of("success", false, "message", "Invalid data format"));
        }
        InteractionGateway.CommentResult result = comments.saveComment(site, new InteractionGateway.CommentInput(
                PublicFormRules.plainText(name), PublicFormRules.plainText(email), PublicFormRules.plainText(comment),
                categoryId, pageId, parentId), userId);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("success", result.saved());
        out.put("message", result.saved() ? "Comment has been posted." : result.error());
        out.put("site_id", result.siteId());
        out.put("count", result.count());
        return ResponseEntity.ok(out);
    }

    /** The context when it names a site, else null. */
    private String knownSite(String site, HttpServletRequest request) {
        String context = site != null ? site : request.getHeader("x-site");
        if (context == null || context.isBlank()) return null;
        Site found = siteRepository.findByContext(context.trim());
        return found != null ? found.getContext() : null;
    }

    private static ResponseEntity<?> siteRequired() {
        return ResponseEntity.status(400).body(Map.of("success", false, "message", "Site ID or Context is required."));
    }

    /** A form or query parameter, else the JSON body's value; trimmed, null when blank. */
    private static String param(String key, Map<String, Object> body, HttpServletRequest request) {
        String v = request.getParameter(key);
        if ((v == null || v.isBlank()) && body != null && body.get(key) != null) {
            v = String.valueOf(body.get(key));
        }
        return v == null || v.isBlank() ? null : v.trim();
    }
}
