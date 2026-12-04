package org.hashtagcms.api.controller;

import org.hashtagcms.core.event.UserVisitEvent;
import org.hashtagcms.core.model.Contact;
import org.hashtagcms.core.model.Site;
import org.hashtagcms.core.model.Subscriber;
import org.hashtagcms.core.repo.jparepos.ContactRepository;
import org.hashtagcms.core.repo.jparepos.SiteRepository;
import org.hashtagcms.core.repo.jparepos.SubscriberRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Headless public common endpoints — contact form submission, newsletter/subscribe,
 * and KPI/analytics ingest. Mirrors PHP's {@code Api/CommonController} and
 * {@code Api/Kpi/AnalyticsController}.
 */
@Slf4j
@RestController
@RequiredArgsConstructor
public class ApiCommonController {

    private final ContactRepository contactRepository;
    private final SubscriberRepository subscriberRepository;
    private final SiteRepository siteRepository;
    private final ApplicationEventPublisher eventPublisher;

    @Value("${htcms.fe.site:}")
    private String defaultSiteContext;

    /**
     * Health check endpoint.
     * PHP: {@code GET api/hashtagcms/health-check}
     */
    @GetMapping({"/health-check", "/v1/health-check", "/public/health-check"})
    public ResponseEntity<Map<String, Object>> healthCheck() {
        return ResponseEntity.ok(Map.of("result", "okay"));
    }

    /**
     * PHP parity stub for load-module: {@code GET api/hashtagcms/public/service/v1/load-module}
     */
    @GetMapping({"/service/load-module", "/service/v1/load-module", "/public/service/v1/load-module"})
    public ResponseEntity<Map<String, Object>> loadModule() {
        return ResponseEntity.ok(Map.of("result", "will be available in later version"));
    }

    /**
     * PHP parity stub for load-hook: {@code GET api/hashtagcms/public/service/v1/load-hook}
     */
    @GetMapping({"/service/load-hook", "/service/v1/load-hook", "/public/service/v1/load-hook"})
    public ResponseEntity<Map<String, Object>> loadHook() {
        return ResponseEntity.ok(Map.of("result", "will be available in later version"));
    }

    /**
     * Submit Contact Form.
     * PHP: {@code POST api/hashtagcms/public/common/v1/contact}
     */
    @PostMapping({"/common/contact", "/public/common/v1/contact"})
    public ResponseEntity<?> contact(@RequestParam(required = false) String name,
                                     @RequestParam(required = false) String email,
                                     @RequestParam(required = false) String phone,
                                     @RequestParam(required = false) String comment,
                                     @RequestParam(name = "site_id", required = false) Long siteId,
                                     @RequestParam(name = "site", required = false) String siteContext,
                                     @RequestHeader(name = "x-site", required = false) String xSite,
                                     @RequestBody(required = false) Map<String, Object> body,
                                     HttpServletRequest request) {
        String n = resolve(name, "name", body, request);
        String e = resolve(email, "email", body, request);
        String p = resolve(phone, "phone", body, request);
        String c = resolve(comment, "comment", body, request);

        if (n == null || n.isBlank() || e == null || e.isBlank() || c == null || c.isBlank()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("success", false, "message", "Name, email and comment are required."));
        }

        Long resolvedSiteId = resolveSiteId(siteId, siteContext, xSite, request, body);
        if (resolvedSiteId == null) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("success", false, "message", "Site ID or Context is required."));
        }

        Contact contact = Contact.builder()
                .name(n)
                .email(e)
                .phone(p)
                .comment(c)
                .siteId(resolvedSiteId)
                .build();
        contactRepository.save(contact);

        return ResponseEntity.ok(Map.of("success", true, "message", "Information have been saved successfully."));
    }

    /**
     * Submit Newsletter Subscription.
     * PHP: {@code POST api/hashtagcms/public/common/v1/newsletter}, {@code .../subscribe}, {@code .../configure}
     */
    @PostMapping({"/common/newsletter", "/public/common/v1/newsletter",
                  "/public/common/v1/subscribe", "/public/common/v1/configure"})
    public ResponseEntity<?> subscribe(@RequestParam(required = false) String email,
                                       @RequestParam(name = "site_id", required = false) Long siteId,
                                       @RequestParam(name = "site", required = false) String siteContext,
                                       @RequestHeader(name = "x-site", required = false) String xSite,
                                       @RequestBody(required = false) Map<String, Object> body,
                                       HttpServletRequest request) {
        String e = resolve(email, "email", body, request);

        if (e == null || e.isBlank() || !e.contains("@")) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("success", false, "message", "Valid email is required."));
        }

        Long resolvedSiteId = resolveSiteId(siteId, siteContext, xSite, request, body);
        if (resolvedSiteId == null) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("success", false, "message", "Site ID or Context is required."));
        }

        long existing = subscriberRepository.countByEmailAndSiteIdAndDeletedAtIsNull(e, resolvedSiteId);
        if (existing > 0) {
            return ResponseEntity.ok(Map.of("success", true, "message", "You are already subscribed with us."));
        }

        Subscriber subscriber = Subscriber.builder()
                .email(e)
                .siteId(resolvedSiteId)
                .build();
        subscriberRepository.save(subscriber);

        return ResponseEntity.ok(Map.of("success", true, "message", "Thank you."));
    }

    /**
     * Ingest KPI / Analytics page visit events.
     * PHP: {@code POST api/hashtagcms/public/kpi/v1/publish}
     */
    @PostMapping({"/kpi/publish", "/public/kpi/v1/publish", "/analytics/publish"})
    public ResponseEntity<?> publishAnalytics(@RequestParam(name = "categoryId", required = false) Long categoryId,
                                              @RequestParam(name = "pageId", required = false) Long pageId,
                                              @RequestBody(required = false) Map<String, Object> body) {
        Long cId = categoryId;
        Long pId = pageId;
        if (cId == null && body != null && body.get("categoryId") != null) {
            try { cId = Long.valueOf(String.valueOf(body.get("categoryId"))); } catch (Exception ignored) {}
        }
        if (pId == null && body != null && body.get("pageId") != null) {
            try { pId = Long.valueOf(String.valueOf(body.get("pageId"))); } catch (Exception ignored) {}
        }

        if (cId != null && cId > 0) {
            eventPublisher.publishEvent(new UserVisitEvent("category", cId));
        }
        if (pId != null && pId > 0) {
            eventPublisher.publishEvent(new UserVisitEvent("page", pId));
        }

        return ResponseEntity.ok(Map.of("success", true, "message", "Analytics published"));
    }

    private String resolve(String direct, String key, Map<String, Object> body, HttpServletRequest request) {
        if (direct != null && !direct.isBlank()) return direct.trim();
        if (request != null) {
            String p = request.getParameter(key);
            if (p != null && !p.isBlank()) return p.trim();
        }
        if (body != null && body.containsKey(key) && body.get(key) != null) {
            String v = String.valueOf(body.get(key)).trim();
            if (!v.isBlank()) return v;
        }
        return null;
    }

    private Long resolveSiteId(Long directSiteId, String siteParam, String xSiteHeader,
                               HttpServletRequest request, Map<String, Object> body) {
        if (directSiteId != null && directSiteId > 0) return directSiteId;
        String siteContext = siteParam;
        if (siteContext == null || siteContext.isBlank()) siteContext = xSiteHeader;
        if ((siteContext == null || siteContext.isBlank()) && request != null) {
            siteContext = request.getHeader("x-site");
            if (siteContext == null || siteContext.isBlank()) siteContext = request.getParameter("site");
        }
        if ((siteContext == null || siteContext.isBlank()) && body != null && body.get("site") != null) {
            siteContext = String.valueOf(body.get("site")).trim();
        }
        if (siteContext != null && !siteContext.isBlank()) {
            Site site = siteRepository.findByContext(siteContext);
            if (site != null) return site.getId();
        }
        if (defaultSiteContext != null && !defaultSiteContext.isBlank()) {
            Site site = siteRepository.findByContext(defaultSiteContext);
            if (site != null) return site.getId();
        }
        List<Site> all = siteRepository.findAll();
        return all.isEmpty() ? null : all.get(0).getId();
    }
}
