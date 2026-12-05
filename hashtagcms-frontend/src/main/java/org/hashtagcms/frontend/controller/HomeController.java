package org.hashtagcms.frontend.controller;

import org.hashtagcms.api.dto.CategoryData;
import org.hashtagcms.api.dto.ContentResponse;
import org.hashtagcms.api.dto.LoadDataRequest;
import org.hashtagcms.api.spi.LoadDataProvider;
import org.hashtagcms.core.model.Site;
import org.hashtagcms.core.repo.jparepos.SiteRepository;
import org.hashtagcms.core.web.LangPlatformRedirects;
import org.hashtagcms.frontend.render.PageRenderer;
import org.hashtagcms.frontend.web.LangPlatformResolveFilter;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.http.Header;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * Frontend renderer. Resolves the page for a given category through the injected
 * {@link LoadDataProvider} (local in-process or remote HTTP), then composes the
 * full HTML via {@link PageRenderer} (theme skeleton + hooks + module views).
 */
@Slf4j
@org.springframework.stereotype.Controller
@RequiredArgsConstructor
public class HomeController {

    /** HTML with its charset named, so the browser never guesses (a guess turns an em dash into "â€”"). */
    private static final MediaType HTML_UTF8 = new MediaType(MediaType.TEXT_HTML, java.nio.charset.StandardCharsets.UTF_8);

    private final LoadDataProvider loadDataProvider;
    private final PageRenderer pageRenderer;
    private final SiteRepository siteRepository;
    private final org.hashtagcms.core.repo.jparepos.LangRepository langRepository;
    private final org.hashtagcms.core.repo.jparepos.PlatformRepository platformRepository;

    @Value("${htcms.frontend.site:}")
    private String defaultSite;
    @Value("${htcms.frontend.platform:web}")
    private String defaultPlatform;
    @Value("${htcms.frontend.lang:en}")
    private String defaultLang;
    @Value("${htcms.frontend.store-id:1}")
    private String defaultStoreId;
    /**
     * PHP {@code LayoutManager::setMandatoryCheck}: when true (default), a page whose mandatory
     * module returned nothing ({@code isContentFound = false}) answers 404.
     */
    @Value("${htcms.frontend.mandatory-module-check:true}")
    private boolean mandatoryModuleCheck = true;

    /** Posts on the blog home (PHP: blog_per_page). */
    @Value("${htcms.frontend.blog-per-page:10}")
    private int blogPerPage = 10;

    /** Body of the 503 page while a site is under maintenance; plain text is wrapped in a page. */
    @org.springframework.beans.factory.annotation.Value("${htcms.frontend.maintenance-html:Site is under maintenance}")
    private String maintenanceHtml = "Site is under maintenance";

    /** The site's theme (for its 404 page); absent in setups with no local database. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.hashtagcms.core.repo.jparepos.ThemeRepository themeRepository;

    /**
     * Fixed host to site-context pairs, checked before the sites' domains (PHP {@code hashtagcms.domains}), as
     * {@code host=context} separated by commas: {@code dev.example.com=htcms,www.example.com=htcms}.
     */
    @Value("${htcms.frontend.domains:}")
    private String domainsSpec = "";

    /** Extra categories whose posts the blog home lists too (PHP {@code more_categories_on_blog_listing}). */
    @Value("${htcms.frontend.more-categories-on-blog-listing:}")
    private List<String> moreBlogCategories = List.of();

    /** The application's page controllers by bean name (PHP per-category controllers). */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private Map<String, CmsPageController> pageControllers;

    /** Set while a {@link CmsPageController} handles a request, so its own {@code renderCategory} call renders the page. */
    static final String ATTR_DISPATCHED = "htcms.pageControllerDispatched";

    /** Reads the latest posts for the blog home; absent in setups with no local database. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    /** Home page (category "/"). */
    @org.springframework.web.bind.annotation.RequestMapping(value = "/", method = {RequestMethod.GET, RequestMethod.POST, RequestMethod.DELETE})
    @ResponseBody
    public ResponseEntity<String> home(@RequestParam(name = "error_message", required = false) String errorMessage,
                                       HttpServletRequest httpRequest) {
        return renderSegments(List.of(), errorMessage, httpRequest, Map.of());
    }

    /**
     * CMS pages with the Laravel-style URL grammar {@code /[lang]/[platform]/<category...>}
     * where a leading language (matched by ISO code) and platform (matched by
     * link-rewrite) are optional, and the category may itself span any number of
     * segments (deep params). So {@code /example}, {@code /web/example},
     * {@code /en/example}, {@code /en/web/example} resolve to the same page,
     * {@code /hi/web/example} renders it in Hindi, and
     * {@code /en/web/blog/2026/01/my-post} keeps the full {@code blog/2026/01/my-post}
     * as the category path.
     *
     * <p>The first segment is regex-constrained to exclude the static-resource roots
     * ({@code assets}, {@code webjars}) so those requests fall through to the resource
     * handler; admin ({@code /admin/**}) and API ({@code /api/**}) already own their more
     * specific prefixes. {@code {*rest}} captures the remaining segments at any depth.</p>
     */
    @org.springframework.web.bind.annotation.RequestMapping(
            value = {"/{p1:(?!assets$|webjars$|uploads$|media$|storage$).+}", "/{p1:(?!assets$|webjars$|uploads$|media$|storage$).+}/{*rest}"},
            method = {RequestMethod.GET, RequestMethod.POST, RequestMethod.DELETE})
    @ResponseBody
    public ResponseEntity<String> path(@PathVariable String p1,
                                       @PathVariable(name = "rest", required = false) String rest,
                                       @RequestParam(name = "error_message", required = false) String errorMessage,
                                       HttpServletRequest httpRequest) {
        List<String> segs = new java.util.ArrayList<>();
        segs.add(p1);
        if (rest != null && !rest.isBlank()) {
            for (String s : rest.split("/")) {
                if (!s.isBlank()) segs.add(s);
            }
        }
        return renderSegments(segs, errorMessage, httpRequest, Map.of());
    }

    /**
     * Renders the CMS category {@code category} (its modules, theme and layout) with {@code model} added to every module template, as a controller
     * of a consuming application does for a page whose URL is its own (the Java counterpart of the PHP {@code bindDataForView()} + {@code index()}).
     * The same rules as a CMS URL apply: language and platform from the request, 404 for an unknown category, the theme's own 404 page.
     */
    public ResponseEntity<String> renderCategory(String category, Map<String, Object> model, HttpServletRequest httpRequest) {
        List<String> segs = new java.util.ArrayList<>();
        for (String s : category.split("/")) {
            if (!s.isBlank()) segs.add(s);
        }
        return renderSegments(segs, null, httpRequest, model);
    }

    /**
     * Resolve an optional leading lang + platform from the path (PHP's LanguageResolver /
     * PlatformResolver), leaving the remainder as the category, then load + render.
     */
    private ResponseEntity<String> renderSegments(List<String> rawSegments, String errorMessage, HttpServletRequest httpRequest, Map<String, Object> model) {
        List<String> segments = new java.util.ArrayList<>(rawSegments);

        // The LangPlatformResolveFilter normally strips a leading /[lang]/[platform] prefix
        // before routing and exposes what it found as request attributes. Prefer those;
        // fall back to peeling here so the controller still works if the filter was bypassed
        // (e.g. in unit tests that invoke it directly).
        String attrLang = (String) httpRequest.getAttribute(LangPlatformResolveFilter.ATTR_LANG);
        String attrPlatform = (String) httpRequest.getAttribute(LangPlatformResolveFilter.ATTR_PLATFORM);
        boolean foundLangAttr = Boolean.TRUE.equals(httpRequest.getAttribute(LangPlatformResolveFilter.ATTR_FOUND_LANG));
        boolean foundPlatformAttr = Boolean.TRUE.equals(httpRequest.getAttribute(LangPlatformResolveFilter.ATTR_FOUND_PLATFORM));

        // Peel an optional leading language (by ISO code), then platform (by link-rewrite).
        String urlLang = null, urlPlatform = null;
        if (!segments.isEmpty() && isKnownLang(segments.get(0))) {
            urlLang = segments.remove(0);
        }
        if (!segments.isEmpty() && isKnownPlatform(segments.get(0))) {
            urlPlatform = segments.remove(0);
        }
        String urlCategory = segments.isEmpty() ? null : String.join("/", segments);

        // Whether the request URL carried a language or platform segment — drives
        // htcms_get_path link prefixing so navigation stays in the same language/platform.
        boolean langOrPlatformInUrl = foundLangAttr || foundPlatformAttr || urlLang != null || urlPlatform != null;

        // Precedence: explicit query param > URL segment > configured default.
        String category = firstNonBlank(httpRequest.getParameter("category"), urlCategory, "/");

        // Guest-only pages: an authenticated user is redirected home (Laravel 'guest' middleware),
        // keeping the request's lang/platform prefix.
        if (("login".equals(category) || "register".equals(category)) && isAuthenticated()) {
            String home = httpRequest.getContextPath() + LangPlatformRedirects.apply(httpRequest, "/");
            return ResponseEntity.status(302).header("Location", home).build();
        }
        String siteParam = httpRequest.getParameter("site");
        String site = (siteParam != null && !siteParam.isBlank()) ? siteParam : resolveSiteContext(httpRequest);
        // PHP LanguageResolver / PlatformResolver: a known x-lang / x-platform header picks the language and platform.
        String headerLang = httpRequest.getHeader("x-lang");
        headerLang = headerLang != null && !headerLang.isBlank() && isKnownLang(headerLang.trim()) ? headerLang.trim() : null;
        String headerPlatform = httpRequest.getHeader("x-platform");
        headerPlatform = headerPlatform != null && !headerPlatform.isBlank() && isKnownPlatform(headerPlatform.trim()) ? headerPlatform.trim() : null;
        String platform = firstNonBlank(httpRequest.getParameter("platform"), headerPlatform, attrPlatform, urlPlatform, defaultPlatform);
        String lang = firstNonBlank(httpRequest.getParameter("lang"), headerLang, attrLang, urlLang, defaultLang);
        String storeId = firstNonBlank(httpRequest.getParameter("storeId"), defaultStoreId);

        LoadDataRequest request = LoadDataRequest.builder()
                .site(site)
                .platform(platform)
                .lang(lang)
                .category(category)
                .storeId(storeId)
                .build();
        try {
            List<Header> headers = new java.util.ArrayList<>();
            Map<String, Object> queryParams = new java.util.HashMap<>();
            ContentResponse data = loadDataProvider.loadData(request, headers, queryParams, false);

            // Maintenance mode (PHP SiteConfigResolver): a site flagged under_maintenance answers
            // every frontend page with 503 and Retry-After, so search engines come back later.
            if (data != null && data.getMetaData() != null && data.getMetaData().getSite() != null
                    && data.getMetaData().getSite().getUnderMaintenance() == 1) {
                return maintenance();
            }

            // The application's controller for this category, if it has one (PHP per-category controllers).
            CategoryData resolved = data != null && data.getMetaData() != null ? data.getMetaData().getCategory() : null;
            ResponseEntity<String> handled = dispatch(segments, category, resolved != null ? resolved.getControllerName() : null,
                    true, httpRequest);
            if (handled != null) {
                return handled;
            }

            // Blog home (PHP BlogController::index): /blog with no post in the URL lists the
            // latest posts in place of the single-post module, so it has no mandatory content.
            List<Map<String, Object>> blogPosts = blogHomePosts(data, category);

            // Mandatory-module guard (PHP FrontendBaseController): a mandatory module that
            // returned nothing means there is no content for this URL → 404.
            if (mandatoryModuleCheck && blogPosts == null && data != null && Boolean.FALSE.equals(data.getIsContentFound())) {
                log.debug("[frontend] mandatory module returned no content for '{}'", category);
                return notFound(category, site);
            }

            // Required-login guard (Laravel: guests hitting a protected category, or a page
            // whose SEO module row has required_login=1, are bounced to /login?redirect=<intended>,
            // then returned after login).
            CategoryData cat = data != null && data.getMetaData() != null ? data.getMetaData().getCategory() : null;
            boolean loginRequired = (cat != null && cat.getRequiredLogin() == 1)
                    || (data != null && Boolean.TRUE.equals(data.getIsLoginRequired()));
            // Never from the login page itself: that would send the guest to itself in a loop.
            if (loginRequired && !isAuthenticated() && !"login".equals(category)) {
                // Bounce to the (lang/platform-prefixed) login page, and remember the ORIGINAL
                // localized URL so the visitor returns to it in the same language after signing in.
                String ctx = httpRequest.getContextPath();
                String originalPath = (String) httpRequest.getAttribute(LangPlatformRedirects.ATTR_ORIGINAL_SERVLET_PATH);
                String intendedPath = (originalPath != null && !originalPath.isBlank())
                        ? ctx + originalPath : httpRequest.getRequestURI();
                String qs = httpRequest.getQueryString();
                String intended = (qs != null && !qs.isBlank()) ? intendedPath + "?" + qs : intendedPath;
                String loginUrl = ctx + LangPlatformRedirects.apply(httpRequest, "/login")
                        + "?redirect=" + URLEncoder.encode(intended, StandardCharsets.UTF_8);
                return ResponseEntity.status(302).header("Location", loginUrl).build();
            }

            Map<String, Object> extras = new java.util.HashMap<>(model);
            // Flash attributes from a redirect (form results, common/test's message banner) reach the page and its
            // module templates, as Laravel's session flash does.
            Map<String, ?> flash = org.springframework.web.servlet.support.RequestContextUtils.getInputFlashMap(httpRequest);
            if (flash != null) flash.forEach(extras::putIfAbsent);
            if (errorMessage != null && !errorMessage.isBlank()) {
                extras.put("errorMessage", errorMessage);
            }
            String redirect = httpRequest.getParameter("redirect");
            if (redirect != null && !redirect.isBlank()) {
                extras.put("redirect", redirect);
            }
            // %{cms.module.<alias>}% inside a module's view loads that module for this page (PHP getParsedViewData).
            extras.put(PageRenderer.MODULE_LOADER, (java.util.function.Function<List<String>, List<org.hashtagcms.api.dto.ModuleData>>) aliases -> {
                try {
                    return loadDataProvider.loadModules(request, headers, new java.util.HashMap<>(), aliases);
                } catch (Exception e) {
                    throw new IllegalStateException(e.getMessage(), e);
                }
            });
            // Festivals showing today come with the site config, as in PHP (Site::festival via the config resource).
            try {
                var config = loadDataProvider.getSiteConfig(request, false);
                if (config != null) {
                    extras.put(PageRenderer.CONFIG_DATA, config); // h.configData(...)
                }
                if (config != null && config.getFestivals() != null) {
                    extras.put(PageRenderer.FESTIVALS, config.getFestivals());
                }
            } catch (Exception festivalError) {
                log.debug("[frontend] festivals not loaded for '{}': {}", category, festivalError.getMessage());
            }
            if (blogPosts != null) {
                extras.put(PageRenderer.VIEW_OVERRIDES, Map.of("story",
                        new PageRenderer.ViewOverride("stories", Map.of("results", blogPosts))));
                extras.put("isBlogHome", true);
            }
            return ResponseEntity.ok()
                    .contentType(HTML_UTF8)
                    .body(pageRenderer.render(data, extras, langOrPlatformInUrl));
        } catch (org.hashtagcms.core.exceptions.ResourceNotFoundException nf) {
            // Unknown category/page → 404 (not a server error).
            log.debug("[frontend] no such page '{}': {}", category, nf.getMessage());
            try {
                ResponseEntity<String> handled = dispatch(segments, category, null, false, httpRequest);
                if (handled != null) {
                    return handled;
                }
            } catch (Exception handlerError) {
                log.warn("[frontend] page controller failed for '{}'", category, handlerError);
                return ResponseEntity.status(500).contentType(HTML_UTF8).body("<!doctype html><html><body><h1>Server Error</h1></body></html>");
            }
            return notFound(category, site);
        } catch (Exception ex) {
            log.warn("[frontend] could not render category '{}'", category, ex);
            return ResponseEntity.status(502)
                    .contentType(HTML_UTF8)
                    .body("<!doctype html><html><body style='font-family:sans-serif;padding:2rem'>"
                            + "<h1>Page temporarily unavailable</h1><p>Could not load content for <code>"
                            + escapeHtml(category) + "</code>.</p></body></html>");
        }
    }

    /**
     * Hands the page to the application's {@link CmsPageController} whose name matches the category's controller
     * name or, without one, the first segment in title case plus {@code Controller} (PHP {@code RouteResolver}).
     * Returns null when there is no such controller, when it returns null, or while it is already handling this request.
     */
    ResponseEntity<String> dispatch(List<String> segments, String category, String controllerName, boolean found,
                                    HttpServletRequest httpRequest) throws Exception {
        if (pageControllers == null || pageControllers.isEmpty() || httpRequest.getAttribute(ATTR_DISPATCHED) != null) {
            return null;
        }
        String first = segments.isEmpty() ? "home" : segments.get(0);
        String wanted = controllerName != null && !controllerName.isBlank() ? controllerName.trim() : controllerClassName(first);
        CmsPageController handler = findPageController(pageControllers, wanted);
        if (handler == null) {
            return null;
        }
        String method = segments.size() > 1 ? segments.get(1) : "index";
        List<String> params = segments.size() > 2 ? List.copyOf(segments.subList(2, segments.size())) : List.of();
        httpRequest.setAttribute(ATTR_DISPATCHED, Boolean.TRUE);
        try {
            return handler.handle(new CmsPageController.Page(category, method, params, found), httpRequest);
        } finally {
            httpRequest.removeAttribute(ATTR_DISPATCHED);
        }
    }

    /** PHP {@code str_replace('-', '', Str::title($segment)) . 'Controller'}: {@code my-shop} gives {@code MyShopController}. */
    static String controllerClassName(String segment) {
        StringBuilder name = new StringBuilder();
        boolean upper = true;
        for (char ch : segment.toCharArray()) {
            if (ch == '-') {
                upper = true;
                continue;
            }
            name.append(upper ? Character.toUpperCase(ch) : Character.toLowerCase(ch));
            upper = !Character.isLetterOrDigit(ch);
        }
        return name + "Controller";
    }

    /** The controller whose bean name or class name is {@code wanted}, ignoring case and a package prefix. */
    static CmsPageController findPageController(Map<String, CmsPageController> controllers, String wanted) {
        String simple = wanted.contains("\\") ? wanted.substring(wanted.lastIndexOf('\\') + 1) : wanted;
        simple = simple.contains(".") ? simple.substring(simple.lastIndexOf('.') + 1) : simple;
        for (Map.Entry<String, CmsPageController> e : controllers.entrySet()) {
            Class<?> type = org.springframework.util.ClassUtils.getUserClass(e.getValue());
            if (e.getKey().equalsIgnoreCase(simple) || type.getSimpleName().equalsIgnoreCase(simple)) {
                return e.getValue();
            }
        }
        return null;
    }

    /** The site context fixed for {@code host} in {@code spec} ({@code host=context,...}), or null. */
    static String domainContext(String spec, String host) {
        if (spec == null || spec.isBlank() || host == null || host.isBlank()) {
            return null;
        }
        for (String pair : spec.split(",")) {
            int eq = pair.indexOf('=');
            if (eq > 0 && pair.substring(0, eq).trim().equalsIgnoreCase(host.trim())) {
                String context = pair.substring(eq + 1).trim();
                return context.isEmpty() ? null : context;
            }
        }
        return null;
    }

    /** The 503 page of a site under maintenance (PHP {@code hashtagcms.message.maintenance.html}). */
    private ResponseEntity<String> maintenance() {
        String content = maintenanceHtml != null && !maintenanceHtml.isBlank() ? maintenanceHtml : "Site is under maintenance";
        if (!content.contains("<html")) {
            content = "<!DOCTYPE html><html><head><meta charset=\"utf-8\"><title>Maintenance</title></head><body>" + content + "</body></html>";
        }
        return ResponseEntity.status(503)
                .header("Retry-After", "3600")
                .contentType(HTML_UTF8)
                .body(content);
    }

    /**
     * The latest published posts when this is the blog home (the {@code blog} category with no
     * post in the URL), newest first; otherwise null.
     */
    private List<Map<String, Object>> blogHomePosts(ContentResponse data, String category) {
        if (jdbcTemplate == null || data == null || data.getMetaData() == null) {
            return null;
        }
        var meta = data.getMetaData();
        CategoryData cat = meta.getCategory();
        if (cat == null || !"blog".equalsIgnoreCase(cat.getLinkRewrite()) || !"blog".equalsIgnoreCase(category)
                || meta.getSite() == null || meta.getLang() == null) {
            return null;
        }
        // PHP more_categories_on_blog_listing: posts of these categories are listed too.
        List<String> more = moreBlogCategories == null ? List.of()
                : moreBlogCategories.stream().filter(c -> c != null && !c.isBlank()).map(String::trim).toList();
        String moreCategoriesSql = more.isEmpty() ? ""
                : " OR c.link_rewrite IN (" + String.join(",", java.util.Collections.nCopies(more.size(), "?")) + ")";
        List<Object> args = new java.util.ArrayList<>(List.of(meta.getLang().getId(), meta.getSite().getId(), cat.getId()));
        args.addAll(more);
        try {
            return jdbcTemplate.queryForList(
                    "SELECT p.id, p.link_rewrite, p.category_id, p.read_count, p.author, p.created_at, "
                    + "c.link_rewrite AS category_link_rewrite, pl.name, pl.title, pl.description, pl.page_content, "
                    + "(SELECT COUNT(*) FROM comments cm WHERE cm.page_id = p.id AND cm.deleted_at IS NULL) AS comments_count "
                    + "FROM pages p JOIN page_langs pl ON pl.page_id = p.id AND pl.lang_id = ? "
                    + "JOIN categories c ON c.id = p.category_id "
                    + "WHERE p.site_id = ? AND (p.category_id = ? AND p.content_type = 'blog'" + moreCategoriesSql + ") AND p.publish_status = 1 "
                    + "AND p.deleted_at IS NULL "
                    + "AND (p.publish_at IS NULL OR p.publish_at <= CURRENT_TIMESTAMP) "
                    + "AND (p.expire_at IS NULL OR p.expire_at >= CURRENT_TIMESTAMP) "
                    + "ORDER BY p.created_at DESC, p.id DESC LIMIT " + Math.max(1, Math.min(blogPerPage, 100)),
                    args.toArray());
        } catch (Exception e) {
            log.warn("[frontend] could not list the latest blog posts: {}", e.getMessage());
            return null;
        }
    }

    /** The directory of the site's theme (sites.theme_id), or null when it can't be found. */
    private String siteThemeDirectory(String siteContext) {
        if (themeRepository == null || siteContext == null || siteContext.isBlank()) {
            return null;
        }
        try {
            Site site = siteRepository.findByContext(siteContext);
            if (site == null || site.getThemeId() == null) {
                return null;
            }
            var theme = themeRepository.findThemeByIdCached(site.getThemeId());
            return theme != null ? theme.getDirectory() : null;
        } catch (Exception e) {
            log.debug("[frontend] no theme for site '{}': {}", siteContext, e.getMessage());
            return null;
        }
    }

    /** The site theme's 404 page, or a plain one when the theme has none. */
    private ResponseEntity<String> notFound(String category, String siteContext) {
        String themed = pageRenderer.renderNotFound(category, siteThemeDirectory(siteContext));
        return ResponseEntity.status(404)
                .contentType(HTML_UTF8)
                .body(themed != null ? themed : "<!doctype html><html><body style='font-family:sans-serif;padding:2rem'>"
                        + "<h1>404 — Page not found</h1><p>No page exists for <code>"
                        + escapeHtml(category) + "</code>.</p></body></html>");
    }

    private static String escapeHtml(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    /** First non-blank value, or null. */
    private static String firstNonBlank(String... values) {
        if (values != null) {
            for (String v : values) {
                if (v != null && !v.isBlank()) return v;
            }
        }
        return null;
    }

    /** A URL segment is a language iff it matches a known ISO code. */
    private boolean isKnownLang(String seg) {
        try {
            return langRepository.findByIsoCode(seg) != null;
        } catch (Exception e) {
            return false;
        }
    }

    /** A URL segment is a platform iff it matches a known platform link-rewrite. */
    private boolean isKnownPlatform(String seg) {
        try {
            return platformRepository.findByLinkRewrite(seg) != null;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Resolve the site context from the request Host (matching a site's configured
     * domain), falling back to the configured {@code htcms.frontend.site} context.
     */
    private String resolveSiteContext(HttpServletRequest request) {
        String mapped = domainContext(domainsSpec, request.getServerName());
        if (mapped != null) {
            return mapped;
        }
        String host = request.getHeader("Host");
        if (host != null && !host.isBlank()) {
            String scheme = request.getScheme();
            for (String candidate : new String[]{scheme + "://" + host, "http://" + host, "https://" + host, host}) {
                try {
                    Site site = siteRepository.findByDomain(candidate);
                    if (site != null && site.getContext() != null) {
                        return site.getContext();
                    }
                } catch (Exception ignored) {
                    // fall through to the configured default
                }
            }
        }
        return defaultSite;
    }

    private boolean isAuthenticated() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        return a != null && a.isAuthenticated() && !(a instanceof AnonymousAuthenticationToken);
    }

    @GetMapping("/health")
    @ResponseBody
    public String health() {
        return "Health check OK";
    }
}
