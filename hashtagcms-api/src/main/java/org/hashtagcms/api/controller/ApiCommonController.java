package org.hashtagcms.api.controller;

import org.hashtagcms.core.event.UserVisitEvent;
import org.hashtagcms.core.model.Contact;
import org.hashtagcms.core.model.Site;
import org.hashtagcms.core.model.Subscriber;
import org.hashtagcms.core.repo.jparepos.ContactRepository;
import org.hashtagcms.core.repo.jparepos.SiteRepository;
import org.hashtagcms.core.repo.jparepos.SubscriberRepository;
import org.hashtagcms.support.util.PublicFormRules;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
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

    /**
     * Health check endpoint.
     * PHP: {@code GET api/hashtagcms/health-check}
     */
    @GetMapping("/health-check")
    public ResponseEntity<Map<String, Object>> healthCheck() {
        return ResponseEntity.ok(Map.of("result", "okay"));
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private LoadDataController loadDataController;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private tools.jackson.databind.ObjectMapper objectMapper;

    /** The frontend's module renderer, for {@code format=html}; absent on a server without the frontend. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.hashtagcms.api.spi.ModuleHtmlRenderer moduleHtmlRenderer;

    /**
     * PHP {@code ServiceController::loadModule}: {@code GET api/hashtagcms/public/service/v1/load-module?name=ALIAS}
     * plus the load-data-mobile parameters. Answers {@code {meta, module}} for the module with that alias on the
     * category's theme (its own modules or a hook's), 400 without a name, 404 for an unknown alias. With
     * {@code format=html} the answer also has {@code html}: the module rendered through its theme view, as the
     * website renders it. Without {@code format} (or with any other value) the answer is the JSON alone.
     */
    @GetMapping("/public/service/v1/load-module")
    public ResponseEntity<?> loadModule(HttpServletRequest httpRequest,
                                        org.hashtagcms.api.dto.LoadDataRequest loadDataRequest,
                                        @RequestParam(value = "name", required = false) String name,
                                        @RequestParam(value = "format", required = false) String format,
                                        @RequestHeader(value = "client_type", required = false) String clientType) throws Exception {
        if (name == null || name.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("message", "Module alias is missing", "status", 400));
        }
        boolean wantsHtml = wantsHtml(format);
        if (wantsHtml && moduleHtmlRenderer == null) {
            return htmlNotAvailable();
        }
        org.hashtagcms.api.dto.ContentResponse page = mobilePage(httpRequest, loadDataRequest, clientType);
        Map<String, Object> meta = asMap(toMap(page).get("meta"));
        Map<String, Object> theme = asMap(meta.get("theme"));
        List<Object> modules = new java.util.ArrayList<>(asList(theme.get("modules")));
        for (Object hook : asList(theme.get("hooks"))) {
            modules.addAll(asList(asMap(hook).get("modules")));
        }
        for (Object module : modules) {
            if (name.equals(asMap(module).get("alias"))) {
                Map<String, Object> answer = new java.util.LinkedHashMap<>();
                answer.put("meta", metaWithoutTheme(meta));
                answer.put("module", module);
                if (wantsHtml) {
                    answer.put("html", moduleHtmlRenderer.renderModules(page, typedModules(page, name)));
                }
                return ResponseEntity.ok(answer);
            }
        }
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", "Could not find the module alias", "status", 404));
    }

    /**
     * PHP {@code ServiceController::loadHook}: {@code GET api/hashtagcms/public/service/v1/load-hook?name=ALIAS},
     * answering {@code {meta, hook}}. With {@code format=html} the answer also has {@code html}: the hook's modules
     * rendered in their order, as the website renders them.
     */
    @GetMapping("/public/service/v1/load-hook")
    public ResponseEntity<?> loadHook(HttpServletRequest httpRequest,
                                      org.hashtagcms.api.dto.LoadDataRequest loadDataRequest,
                                      @RequestParam(value = "name", required = false) String name,
                                      @RequestParam(value = "format", required = false) String format,
                                      @RequestHeader(value = "client_type", required = false) String clientType) throws Exception {
        if (name == null || name.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("message", "Hook alias is missing", "status", 400));
        }
        boolean wantsHtml = wantsHtml(format);
        if (wantsHtml && moduleHtmlRenderer == null) {
            return htmlNotAvailable();
        }
        org.hashtagcms.api.dto.ContentResponse page = mobilePage(httpRequest, loadDataRequest, clientType);
        Map<String, Object> meta = asMap(toMap(page).get("meta"));
        for (Object hook : asList(asMap(meta.get("theme")).get("hooks"))) {
            if (name.equals(asMap(hook).get("alias"))) {
                Map<String, Object> answer = new java.util.LinkedHashMap<>();
                answer.put("meta", metaWithoutTheme(meta));
                answer.put("hook", hook);
                if (wantsHtml) {
                    answer.put("html", moduleHtmlRenderer.renderModules(page, typedHookModules(page, name)));
                }
                return ResponseEntity.ok(answer);
            }
        }
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", "Could not find the hook alias", "status", 404));
    }

    /** {@code format=html} (any case) asks for the rendered HTML; anything else keeps the JSON alone. */
    private static boolean wantsHtml(String format) {
        return format != null && "html".equalsIgnoreCase(format.trim());
    }

    /** {@code format=html} on a server that runs the API without the frontend (no theme templates to render with). */
    private static ResponseEntity<?> htmlNotAvailable() {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).body(Map.of(
                "message", "HTML is not available on this server: it runs the API without the frontend", "status", 501));
    }

    private org.hashtagcms.api.dto.ContentResponse mobilePage(HttpServletRequest httpRequest,
                                                              org.hashtagcms.api.dto.LoadDataRequest loadDataRequest,
                                                              String clientType) throws Exception {
        return loadDataController.loadDataMobile(httpRequest, loadDataRequest, clientType).getBody();
    }

    private Map<String, Object> toMap(org.hashtagcms.api.dto.ContentResponse page) {
        // The same JSON names as the load-data-mobile response.
        return page == null ? Map.of() : objectMapper.convertValue(page, new tools.jackson.core.type.TypeReference<Map<String, Object>>() {});
    }

    /** The module with this alias on the page (the theme's own first, then each hook's), as the renderer takes it. */
    private static List<org.hashtagcms.api.dto.ModuleData> typedModules(org.hashtagcms.api.dto.ContentResponse page, String alias) {
        org.hashtagcms.api.dto.ThemeData theme = page.getMetaData() != null ? page.getMetaData().getTheme() : null;
        if (theme == null) {
            return List.of();
        }
        List<org.hashtagcms.api.dto.ModuleData> all = new java.util.ArrayList<>();
        if (theme.getModules() != null) {
            all.addAll(theme.getModules());
        }
        if (theme.getHooks() != null) {
            theme.getHooks().forEach(h -> {
                if (h.getModules() != null) {
                    all.addAll(h.getModules());
                }
            });
        }
        return all.stream().filter(m -> m != null && alias.equals(m.getAlias())).limit(1).toList();
    }

    /** The hook's modules in their position order, as the website renders a hook. */
    private static List<org.hashtagcms.api.dto.ModuleData> typedHookModules(org.hashtagcms.api.dto.ContentResponse page, String alias) {
        org.hashtagcms.api.dto.ThemeData theme = page.getMetaData() != null ? page.getMetaData().getTheme() : null;
        if (theme == null || theme.getHooks() == null) {
            return List.of();
        }
        return theme.getHooks().stream()
                .filter(h -> alias.equals(h.getAlias()) && h.getModules() != null)
                .findFirst()
                .map(h -> h.getModules().stream()
                        .sorted(java.util.Comparator.comparingInt(org.hashtagcms.api.dto.ModuleData::getPosition))
                        .toList())
                .orElse(List.of());
    }

    private static Map<String, Object> metaWithoutTheme(Map<String, Object> meta) {
        Map<String, Object> copy = new java.util.LinkedHashMap<>(meta);
        if (copy.get("theme") instanceof Map<?, ?> theme) {
            Map<String, Object> t = new java.util.LinkedHashMap<>(asMap(theme));
            t.remove("hooks");
            t.remove("modules");
            copy.put("theme", t);
        }
        return copy;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object value) {
        return value instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
    }

    @SuppressWarnings("unchecked")
    private static List<Object> asList(Object value) {
        return value instanceof List<?> l ? (List<Object>) l : List.of();
    }

    /**
     * Submit Contact Form.
     * PHP: {@code POST api/hashtagcms/public/common/v1/contact}
     */
    @PostMapping("/public/common/v1/contact")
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

        Map<String, List<String>> errors = PublicFormRules.validateContact(n, e, p, c);
        if (!errors.isEmpty()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("success", false, "message", errors));
        }

        Long resolvedSiteId = resolveSiteId(siteId, siteContext, xSite, request, body);
        if (resolvedSiteId == null) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("success", false, "message", "Site ID or Context is required."));
        }

        Contact contact = Contact.builder()
                .name(PublicFormRules.plainText(n))
                .email(PublicFormRules.plainText(e))
                .phone(PublicFormRules.plainText(p))
                .comment(PublicFormRules.plainText(c))
                .siteId(resolvedSiteId)
                .build();
        contactRepository.save(contact);

        return ResponseEntity.ok(Map.of("success", true, "message", "Information have been saved successfully."));
    }

    /**
     * Submit Newsletter Subscription.
     * PHP: {@code POST api/hashtagcms/public/common/v1/newsletter}, {@code .../subscribe}, {@code .../configure}
     */
    @PostMapping({"/public/common/v1/newsletter",
                  "/public/common/v1/subscribe", "/public/common/v1/configure"})
    public ResponseEntity<?> subscribe(@RequestParam(required = false) String email,
                                       @RequestParam(name = "site_id", required = false) Long siteId,
                                       @RequestParam(name = "site", required = false) String siteContext,
                                       @RequestHeader(name = "x-site", required = false) String xSite,
                                       @RequestBody(required = false) Map<String, Object> body,
                                       HttpServletRequest request) {
        String e = resolve(email, "email", body, request);

        Map<String, List<String>> errors = PublicFormRules.validateSubscriber(e);
        if (!errors.isEmpty()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("success", false, "message", errors));
        }

        Long resolvedSiteId = resolveSiteId(siteId, siteContext, xSite, request, body);
        if (resolvedSiteId == null) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("success", false, "message", "Site ID or Context is required."));
        }

        long existing = subscriberRepository.countByEmailAndSiteIdAndDeletedAtIsNull(e, resolvedSiteId);
        if (existing > 0) {
            // Same answer as a new subscription, so the API does not tell anyone which emails are on the list (PHP parity).
            return ResponseEntity.ok(Map.of("success", true, "message", "Thank you."));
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
    @PostMapping("/public/kpi/v1/publish")
    public ResponseEntity<?> publishAnalytics(@RequestParam(name = "categoryId", required = false) String categoryId,
                                              @RequestParam(name = "pageId", required = false) String pageId,
                                              @RequestBody(required = false) Map<String, Object> body) {
        // PHP: 'categoryId' => 'nullable|integer', 'pageId' => 'nullable|integer'; anything else is 422.
        Object rawCategory = categoryId != null ? categoryId : body != null ? body.get("categoryId") : null;
        Object rawPage = pageId != null ? pageId : body != null ? body.get("pageId") : null;
        Long cId;
        Long pId;
        try {
            cId = optionalInteger(rawCategory);
            pId = optionalInteger(rawPage);
        } catch (NumberFormatException ex) {
            return ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT)
                    .body(Map.of("success", false, "message", "Invalid data format"));
        }

        if (cId != null && cId > 0) {
            eventPublisher.publishEvent(new UserVisitEvent("category", cId));
        }
        if (pId != null && pId > 0) {
            eventPublisher.publishEvent(new UserVisitEvent("page", pId));
        }

        return ResponseEntity.ok(Map.of("success", true, "message", "Analytics published"));
    }

    /** Null for a missing or empty value, the number for an integer, else {@link NumberFormatException}. */
    static Long optionalInteger(Object value) {
        if (value == null) return null;
        if (value instanceof Integer || value instanceof Long || value instanceof Short) return ((Number) value).longValue();
        String text = String.valueOf(value).trim();
        if (text.isEmpty()) return null;
        return Long.valueOf(text);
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
        // PHP: no site_id and no known context is a 400. Never fall back to a default or the first site, which
        // would file a submission for one site under another.
        if (siteContext != null && !siteContext.isBlank()) {
            Site site = siteRepository.findByContext(siteContext.trim());
            if (site != null) return site.getId();
        }
        return null;
    }
}
