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
@org.hashtagcms.api.config.ConditionalOnApiRoutes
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
     * plus the load-data-mobile parameters. Answers {@code {module}} (id, name, alias, viewName, dataType, data, moduleProps) for the module with that alias on the
     * category's theme (its own modules or a hook's), 400 without a name, 404 for an unknown alias. With
     * {@code format=html} the answer is the module's HTML alone ({@code text/html}), rendered through its theme view as
     * the website renders it. Without {@code format} (or with any other value) the answer is the JSON. Errors are JSON.
     */
    @GetMapping("/public/service/v1/load-module")
    public ResponseEntity<?> loadModule(HttpServletRequest httpRequest,
                                        org.hashtagcms.api.dto.LoadDataRequest loadDataRequest,
                                        @RequestParam(value = "name", required = false) String name,
                                        @RequestParam(value = "format", required = false) String format,
                                        @RequestParam(value = "withCss", required = false) String withCss,
                                        @RequestParam(value = "withJs", required = false) String withJs,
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
                if (wantsHtml) {
                    return htmlResponse(withAssets(meta, moduleHtmlRenderer.renderModules(page, typedModules(page, name)), withCss, withJs));
                }
                return ResponseEntity.ok(withAssetNodes(meta, new java.util.LinkedHashMap<>(Map.of("module", publicModule(module))), withCss, withJs));
            }
        }
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", "Could not find the module alias", "status", 404));
    }

    /**
     * PHP {@code ServiceController::loadHook}: {@code GET api/hashtagcms/public/service/v1/load-hook?name=ALIAS},
     * answering {@code {hook}} (id, name, alias, direction, modules). With {@code format=html} the answer is the HTML alone
     * ({@code text/html}): the hook's modules rendered in their order, as the website renders them.
     */
    @GetMapping("/public/service/v1/load-hook")
    public ResponseEntity<?> loadHook(HttpServletRequest httpRequest,
                                      org.hashtagcms.api.dto.LoadDataRequest loadDataRequest,
                                      @RequestParam(value = "name", required = false) String name,
                                      @RequestParam(value = "format", required = false) String format,
                                      @RequestParam(value = "withCss", required = false) String withCss,
                                      @RequestParam(value = "withJs", required = false) String withJs,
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
                if (wantsHtml) {
                    return htmlResponse(withAssets(meta, moduleHtmlRenderer.renderModules(page, typedHookModules(page, name)), withCss, withJs));
                }
                return ResponseEntity.ok(withAssetNodes(meta, new java.util.LinkedHashMap<>(Map.of("hook", publicHook(hook))), withCss, withJs));
            }
        }
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", "Could not find the hook alias", "status", 404));
    }

    private static final java.util.regex.Pattern CSS_TAG = java.util.regex.Pattern.compile(
            "<link\\b[^>]*\\brel\\s*=\\s*[\"']?stylesheet\\b[^>]*>|<style\\b[^>]*>.*?</style\\s*>",
            java.util.regex.Pattern.CASE_INSENSITIVE | java.util.regex.Pattern.DOTALL);
    private static final java.util.regex.Pattern JS_TAG = java.util.regex.Pattern.compile(
            "<script\\b[^>]*>.*?</script\\s*>", java.util.regex.Pattern.CASE_INSENSITIVE | java.util.regex.Pattern.DOTALL);

    /**
     * {@code withCss} and {@code withJs} (with {@code format=html}): the stylesheets and scripts of the theme's and the
     * category's header and footer content go around the module HTML, CSS before it and JS after it, so the HTML can be
     * shown on its own. Only {@code <link rel="stylesheet">}, {@code <style>} and {@code <script>} tags are taken. PHP the same.
     */
    static String withAssets(Map<String, Object> meta, String html, String withCss, String withJs) {
        Map<String, List<String>> tags = assetTags(meta, withCss, withJs);
        StringBuilder out = new StringBuilder();
        tags.get("css").forEach(tag -> out.append(tag).append('\n'));
        out.append(html == null ? "" : html);
        tags.get("js").forEach(tag -> out.append('\n').append(tag));
        return out.toString();
    }

    /**
     * {@code withCss} and {@code withJs} without {@code format=html}: the same stylesheets and scripts as {@code css}
     * and {@code js} lists beside the module or hook. A stylesheet is {@code {"href": ...}}, a script {@code {"src": ...}},
     * an inline one {@code {"inline": ...}}; each also carries the tag's other attributes (media, integrity, type,
     * defer, ...), a bare attribute as {@code true}. PHP the same.
     */
    static Map<String, Object> withAssetNodes(Map<String, Object> meta, Map<String, Object> answer, String withCss, String withJs) {
        Map<String, List<String>> tags = assetTags(meta, withCss, withJs);
        if (flag(withCss)) {
            answer.put("css", tags.get("css").stream().map(t -> assetNode(t, "href")).toList());
        }
        if (flag(withJs)) {
            answer.put("js", tags.get("js").stream().map(t -> assetNode(t, "src")).toList());
        }
        return answer;
    }

    /** The stylesheet ({@code withCss}) and script ({@code withJs}) tags of the theme's, then the category's, header and footer content. */
    private static Map<String, List<String>> assetTags(Map<String, Object> meta, String withCss, String withJs) {
        List<String> css = new java.util.ArrayList<>();
        List<String> js = new java.util.ArrayList<>();
        for (String owner : List.of("theme", "category")) {
            for (String part : List.of("headerContent", "footerContent")) {
                Object value = asMap(meta.get(owner)).get(part);
                String content = value == null ? "" : value.toString();
                if (flag(withCss)) {
                    CSS_TAG.matcher(content).results().forEach(r -> css.add(r.group()));
                }
                if (flag(withJs)) {
                    JS_TAG.matcher(content).results().forEach(r -> js.add(r.group()));
                }
            }
        }
        return Map.of("css", css, "js", js);
    }

    private static final java.util.regex.Pattern TAG_PARTS = java.util.regex.Pattern.compile(
            "^<([a-z]+)\\b([^>]*?)/?>(.*?)(?:</\\1\\s*>)?$", java.util.regex.Pattern.CASE_INSENSITIVE | java.util.regex.Pattern.DOTALL);
    private static final java.util.regex.Pattern ATTRIBUTE = java.util.regex.Pattern.compile(
            "([a-zA-Z_:][-a-zA-Z0-9_:.]*)(?:\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s\"'>]+)))?");

    /** One tag as a node: its attributes ({@code rel} left out), and {@code inline} for a style or a script without {@code urlAttribute}. */
    static Map<String, Object> assetNode(String tag, String urlAttribute) {
        java.util.regex.Matcher parts = TAG_PARTS.matcher(tag.trim());
        String attributes = parts.find() ? parts.group(2) : "";
        String body = parts.hasMatch() && parts.group(3) != null ? parts.group(3).trim() : "";
        Map<String, Object> attrs = new java.util.LinkedHashMap<>();
        java.util.regex.Matcher a = ATTRIBUTE.matcher(attributes);
        while (a.find()) {
            String name = a.group(1).toLowerCase(java.util.Locale.ROOT);
            if ("rel".equals(name)) {
                continue;
            }
            Object value = !a.group().contains("=") ? Boolean.TRUE
                    : a.group(2) != null ? a.group(2) : a.group(3) != null ? a.group(3) : nullToEmpty(a.group(4));
            attrs.put(name, value);
        }
        Map<String, Object> node = new java.util.LinkedHashMap<>();
        if (attrs.containsKey(urlAttribute)) {
            node.put(urlAttribute, attrs.remove(urlAttribute));
        } else {
            node.put("inline", body);
        }
        node.putAll(attrs);
        return node;
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }

    /** The {@code format=html} answer: the HTML alone. */
    private static ResponseEntity<String> htmlResponse(String html) {
        return ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.parseMediaType("text/html;charset=UTF-8"))
                .body(html);
    }

    /** A flag parameter is on when given with no value or any value but false, 0, no or off. */
    private static boolean flag(String value) {
        return value != null && !List.of("false", "0", "no", "off").contains(value.trim().toLowerCase(java.util.Locale.ROOT));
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

    /** The module fields load-module and load-hook answer with (PHP the same); its query, cache and admin settings stay inside. */
    private static final List<String> PUBLIC_MODULE_FIELDS = List.of("id", "name", "alias", "viewName", "dataType", "data", "moduleProps");

    /** The hook fields load-hook answers with, its modules trimmed like load-module's. */
    private static final List<String> PUBLIC_HOOK_FIELDS = List.of("id", "name", "alias", "direction", "modules");

    private static Map<String, Object> publicModule(Object module) {
        Map<String, Object> source = asMap(module);
        Map<String, Object> answer = new java.util.LinkedHashMap<>();
        for (String field : PUBLIC_MODULE_FIELDS) {
            Object value = source.get(field);
            answer.put(field, value == null && "moduleProps".equals(field) ? List.of() : value);
        }
        return answer;
    }

    private static Map<String, Object> publicHook(Object hook) {
        Map<String, Object> source = asMap(hook);
        Map<String, Object> answer = new java.util.LinkedHashMap<>();
        for (String field : PUBLIC_HOOK_FIELDS) {
            answer.put(field, source.get(field));
        }
        answer.put("modules", asList(source.get("modules")).stream().map(ApiCommonController::publicModule).toList());
        return answer;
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
