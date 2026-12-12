package org.hashtagcms.frontend.controller;

import org.hashtagcms.api.dto.CategoryData;
import org.hashtagcms.api.dto.ContentResponse;
import org.hashtagcms.api.dto.LoadDataRequest;
import org.hashtagcms.api.spi.LoadDataProvider;
import org.hashtagcms.api.gateway.ContentGateway;
import org.hashtagcms.api.gateway.SiteRef;
import org.hashtagcms.support.web.LangPlatformRedirects;
import org.hashtagcms.frontend.render.PageRenderer;
import org.hashtagcms.frontend.web.LangPlatformResolveFilter;
import jakarta.servlet.http.HttpServletRequest;
import org.hashtagcms.frontend.security.CurrentVisitor;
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
    private final ContentGateway contentGateway;
    private final org.hashtagcms.frontend.web.SiteResolver siteResolver;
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

    /**
     * Shared task executor (virtual threads, caller's request context carried over): the site
     * config is fetched on it while load-data runs. Without one both run one after the other.
     */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private java.util.concurrent.ExecutorService executorService;

    /** The application's page controllers by bean name (PHP per-category controllers). */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private Map<String, CmsPageController> pageControllers;

    /** Set while a {@link CmsPageController} handles a request, so its own {@code renderCategory} call renders the page. */
    static final String ATTR_DISPATCHED = "htcms.pageControllerDispatched";

    /** Home page (category "/"). */
    @org.springframework.web.bind.annotation.RequestMapping(value = "/", method = {RequestMethod.GET, RequestMethod.POST, RequestMethod.DELETE})
    @ResponseBody
    public ResponseEntity<String> home(@RequestParam(name = "error_message", required = false) String errorMessage,
                                       HttpServletRequest httpRequest) {
        return renderSegments(List.of(), org.hashtagcms.support.web.AuthErrors.take(httpRequest), httpRequest, Map.of(), true);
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
     * handler; admin ({@code /admin/**}) and API ({@code /api/hashtagcms/**}) already own their more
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
        return renderSegments(segs, org.hashtagcms.support.web.AuthErrors.take(httpRequest), httpRequest, Map.of(), true);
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
        return renderSegments(segs, null, httpRequest, model, false);
    }

    /**
     * Resolve an optional leading lang + platform from the path (PHP's LanguageResolver /
     * PlatformResolver), leaving the remainder as the category, then load + render.
     */
    private ResponseEntity<String> renderSegments(List<String> rawSegments, String errorMessage, HttpServletRequest httpRequest,
                                                  Map<String, Object> model, boolean cmsUrl) {
        List<String> segments = new java.util.ArrayList<>(rawSegments);

        // The LangPlatformResolveFilter normally strips a leading /[lang]/[platform] prefix
        // before routing and exposes what it found as request attributes. Prefer those;
        // fall back to peeling here so the controller still works if the filter was bypassed
        // (e.g. in unit tests that invoke it directly).
        String attrLang = (String) httpRequest.getAttribute(LangPlatformResolveFilter.ATTR_LANG);
        String attrPlatform = (String) httpRequest.getAttribute(LangPlatformResolveFilter.ATTR_PLATFORM);
        boolean foundLangAttr = Boolean.TRUE.equals(httpRequest.getAttribute(LangPlatformResolveFilter.ATTR_FOUND_LANG));
        boolean foundPlatformAttr = Boolean.TRUE.equals(httpRequest.getAttribute(LangPlatformResolveFilter.ATTR_FOUND_PLATFORM));

        String siteParam = httpRequest.getParameter("site");
        String site = (siteParam != null && !siteParam.isBlank()) ? siteParam : siteResolver.context(httpRequest);
        // No site matches the host. A database with no sites at all (an app with its own data provider) carries on
        // as before, with no site context.
        if ((site == null || site.isBlank()) && siteCountOrUnknown() != 0) {
            return noSite(httpRequest.getServerName());
        }

        // Peel an optional leading language (by ISO code), then platform (by link-rewrite).
        String urlLang = null, urlPlatform = null;
        if (!segments.isEmpty() && isKnownLang(site, segments.get(0))) {
            urlLang = segments.remove(0);
        }
        if (!segments.isEmpty() && isKnownPlatform(site, segments.get(0))) {
            urlPlatform = segments.remove(0);
        }
        String urlCategory = segments.isEmpty() ? null : String.join("/", segments);

        // Whether the request URL carried a language or platform segment — drives
        // htcms_get_path link prefixing so navigation stays in the same language/platform.
        boolean langOrPlatformInUrl = foundLangAttr || foundPlatformAttr || urlLang != null || urlPlatform != null;

        // Precedence: explicit query param > URL segment > configured default.
        String category = firstNonBlank(httpRequest.getParameter("category"), urlCategory, "/");

        // One address per page (PHP CanonicalRedirectResolver): /en/web/example, /web/example and /example/ are
        // 301'd to /example when en and web are the site's defaults; /hi/example goes to /hi/web/example.
        org.hashtagcms.support.web.CanonicalUrl canonical = siteUrlBuilder(site, httpRequest);
        if (cmsUrl && canonical != null) {
            String target = canonicalRedirect(httpRequest, canonical, attrLang != null ? attrLang : urlLang,
                    attrPlatform != null ? attrPlatform : urlPlatform, urlCategory);
            if (target != null) {
                return ResponseEntity.status(301).header("Location", target).build();
            }
        }

        // Guest-only pages: an authenticated user is redirected home (Laravel 'guest' middleware),
        // keeping the request's lang/platform prefix.
        if (("login".equals(category) || "register".equals(category)) && isAuthenticated()) {
            String home = httpRequest.getContextPath() + LangPlatformRedirects.apply(httpRequest, "/");
            return ResponseEntity.status(302).header("Location", home).build();
        }
        // PHP LanguageResolver / PlatformResolver: a known x-lang / x-platform header picks the language and platform.
        String headerLang = httpRequest.getHeader("x-lang");
        headerLang = headerLang != null && !headerLang.isBlank() && isKnownLang(site, headerLang.trim()) ? headerLang.trim() : null;
        String headerPlatform = httpRequest.getHeader("x-platform");
        headerPlatform = headerPlatform != null && !headerPlatform.isBlank() && isKnownPlatform(site, headerPlatform.trim()) ? headerPlatform.trim() : null;
        // A URL without a language or platform is in the site's default ones (PHP), then htcms.frontend.lang/platform.
        String siteLang = canonical != null && !canonical.defaultLang().isEmpty() ? canonical.defaultLang() : null;
        String sitePlatform = canonical != null && !canonical.defaultPlatform().isEmpty() ? canonical.defaultPlatform() : null;
        String platform = firstNonBlank(httpRequest.getParameter("platform"), headerPlatform, attrPlatform, urlPlatform, sitePlatform, defaultPlatform);
        String lang = firstNonBlank(httpRequest.getParameter("lang"), headerLang, attrLang, urlLang, siteLang, defaultLang);
        String storeId = firstNonBlank(httpRequest.getParameter("storeId"), defaultStoreId);

        LoadDataRequest request = LoadDataRequest.builder()
                .site(site)
                .platform(platform)
                .lang(lang)
                .category(category)
                .storeId(storeId)
                .build();
        java.util.concurrent.Future<org.hashtagcms.api.dto.ConfigData> siteConfig = null;
        try {
            List<Header> headers = new java.util.ArrayList<>();
            // The visitor's query string reaches the modules, as PHP's request()->input() does: a UrlService
            // module with data_key_map "limit" sends ?limit=10 on to its service.
            Map<String, Object> queryParams = new java.util.HashMap<>();
            httpRequest.getParameterMap().forEach((k, v) -> {
                if (v != null && v.length > 0) {
                    queryParams.put(k, v[0]);
                }
            });
            // ?cacheDown=true (or PHP's ?clear_cache / ?clearCache) fetches the page fresh; in api mode it also
            // refreshes the frontend's copy. Only for a signed-in staff user, as in PHP: anyone else's is ignored,
            // or every visitor could make each page skip the cache.
            boolean cacheDown = wantsCacheDown(httpRequest) && CurrentVisitor.isStaff();
            // The site config (festivals, configData) does not depend on load-data: fetch it alongside.
            long configStart = System.nanoTime();
            siteConfig = siteConfigAsync(request, cacheDown);
            long loadStart = System.nanoTime();
            ContentResponse data = loadDataProvider.loadData(request, headers, queryParams, cacheDown);
            double loadDataTime = millis(loadStart);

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
            extras.put(PageRenderer.CANONICAL_PATH, category); // the canonical URL is built from it
            // Flash attributes from a redirect (form results, common/test's message banner) reach the page and its
            // module templates, as Laravel's session flash does.
            Map<String, ?> flash = org.springframework.web.servlet.support.RequestContextUtils.getInputFlashMap(httpRequest);
            if (flash != null) flash.forEach(extras::putIfAbsent);
            // A failed sign-in or sign-up: the field error and the typed values (PHP $errors and old()).
            Object authFieldErrors = httpRequest.getAttribute(org.hashtagcms.support.web.AuthErrors.ERRORS_ATTR);
            if (authFieldErrors != null) extras.putIfAbsent("errors", authFieldErrors);
            Object authOld = httpRequest.getAttribute(org.hashtagcms.support.web.AuthErrors.OLD_ATTR);
            if (authOld != null) extras.putIfAbsent("old", authOld);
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
                var config = siteConfig.get();
                Map<String, Object> performance = new java.util.LinkedHashMap<>();
                performance.put("configLoadTime", millis(configStart));
                performance.put("loadDataTime", loadDataTime);
                extras.put(PageRenderer.PERFORMANCE, performance);
                if (config != null) {
                    extras.put(PageRenderer.CONFIG_DATA, config); // h.configData(...)
                }
                if (config != null && config.getFestivals() != null) {
                    extras.put(PageRenderer.FESTIVALS, config.getFestivals());
                }
            } catch (Exception festivalError) {
                if (festivalError instanceof InterruptedException) {
                    Thread.currentThread().interrupt();
                }
                Throwable cause = festivalError instanceof java.util.concurrent.ExecutionException && festivalError.getCause() != null
                        ? festivalError.getCause() : festivalError;
                log.debug("[frontend] festivals not loaded for '{}': {}", category, cause.getMessage());
            }
            if (blogPosts != null) {
                extras.put(PageRenderer.VIEW_OVERRIDES, Map.of("story",
                        new PageRenderer.ViewOverride("stories", Map.of("results", blogPosts))));
                extras.put("isBlogHome", true);
            }
            return ResponseEntity.ok()
                    .contentType(HTML_UTF8)
                    .body(pageRenderer.render(data, extras, langOrPlatformInUrl));
        } catch (org.hashtagcms.support.exceptions.ResourceNotFoundException nf) {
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
        } finally {
            // Not needed (an early return or an error): stop it, it must not outlive the request.
            if (siteConfig != null && !siteConfig.isDone()) {
                siteConfig.cancel(true);
            }
        }
    }

    /** {@code htcms.seo.redirect-default-prefix}: 301 a page's other spellings to its canonical address (default on). */
    @Value("${htcms.seo.redirect-default-prefix:true}")
    private boolean redirectDefaultPrefix = true;

    /**
     * The URL builder for the site (its default language, platform and category, its languages and platforms, and
     * the canonical base), from the site config, which is cached. Null when the config can't be loaded.
     */
    private org.hashtagcms.support.web.CanonicalUrl siteUrlBuilder(String site, HttpServletRequest httpRequest) {
        if (site == null || site.isBlank() || loadDataProvider == null) {
            return null;
        }
        try {
            org.hashtagcms.api.dto.ConfigData config = loadDataProvider.getSiteConfig(
                    LoadDataRequest.builder().site(site).build(), false);
            return org.hashtagcms.support.web.CanonicalUrl.fromConfig(config, httpRequest);
        } catch (Exception e) {
            log.debug("[frontend] no site config for canonical URLs of '{}': {}", site, e.getMessage());
            return null;
        }
    }

    /**
     * Where a GET/HEAD of a CMS page should go instead (absolute, on the request's own host, query string kept), or
     * null when it is already at its canonical address. Never for a request that names its language or platform in an
     * x-lang / x-platform header, or with the redirect turned off.
     */
    private String canonicalRedirect(HttpServletRequest httpRequest, org.hashtagcms.support.web.CanonicalUrl canonical,
                                     String urlLang, String urlPlatform, String pagePath) {
        if (!redirectDefaultPrefix) {
            return null;
        }
        String method = httpRequest.getMethod();
        if (!"GET".equals(method) && !"HEAD".equals(method)) {
            return null;
        }
        if (httpRequest.getHeader("x-lang") != null || httpRequest.getHeader("x-platform") != null
                || httpRequest.getParameter("lang") != null || httpRequest.getParameter("platform") != null
                || httpRequest.getParameter("category") != null) {
            return null;
        }
        String original = (String) httpRequest.getAttribute(LangPlatformRedirects.ATTR_ORIGINAL_SERVLET_PATH);
        if (original == null || original.isBlank()) {
            original = httpRequest.getServletPath();
        }
        String path = canonical.redirectPath(original, urlLang, urlPlatform, pagePath);
        if (path == null) {
            return null;
        }
        String qs = httpRequest.getQueryString();
        return org.hashtagcms.support.web.CanonicalUrl.requestRoot(httpRequest)
                + org.hashtagcms.support.web.ContextPaths.normalize(httpRequest.getContextPath())
                + path + (qs != null && !qs.isBlank() ? "?" + qs : "");
    }

    /** The site config, fetched on the task executor while the caller loads the page data. */
    private java.util.concurrent.Future<org.hashtagcms.api.dto.ConfigData> siteConfigAsync(LoadDataRequest request, boolean cacheDown) {
        java.util.concurrent.Callable<org.hashtagcms.api.dto.ConfigData> fetch = () -> loadDataProvider.getSiteConfig(request, cacheDown);
        if (executorService != null) {
            try {
                return executorService.submit(fetch);
            } catch (java.util.concurrent.RejectedExecutionException shuttingDown) {
                // fall through: fetch it here
            }
        }
        java.util.concurrent.FutureTask<org.hashtagcms.api.dto.ConfigData> inline = new java.util.concurrent.FutureTask<>(fetch);
        inline.run();
        return inline;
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
        return org.hashtagcms.frontend.web.SiteResolver.domainContext(spec, host);
    }

    /** The 503 page of a site under maintenance (PHP {@code hashtagcms.message.maintenance.html}). */
    /**
     * No site matches the request's host (and the install has several sites, or none can be read). A clear page
     * instead of a bare 404, as PHP's SiteConfigResolver gives.
     */
    private int siteCountOrUnknown() {
        try {
            return contentGateway.siteCount();
        } catch (Exception e) {
            return -1;
        }
    }

    /** Hosts already logged by {@link #noSite}, so each is logged once. */
    private final java.util.Set<String> noSiteHosts = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private ResponseEntity<String> noSite(String host) {
        String h = org.springframework.web.util.HtmlUtils.htmlEscape(host == null ? "" : host);
        if (noSiteHosts.size() < 100 && noSiteHosts.add(String.valueOf(host))) {
            log.warn("[frontend] No site matches the domain '{}'. Set a site's domain to it, map it in "
                    + "htcms.frontend.domains, or set htcms.frontend.site.", host);
        }
        String body = "<!DOCTYPE html><html><head><meta charset=\"utf-8\"><title>No site matches this domain</title>"
                + "<meta name=\"robots\" content=\"noindex\"></head><body style=\"font-family:sans-serif;margin:3rem\">"
                + "<h1>No site matches this domain (" + h + ")</h1>"
                + "<p>Set a site's domain to this address in the admin panel, map the domain to a site in "
                + "<code>htcms.frontend.domains</code>, or set <code>htcms.frontend.site</code>.</p></body></html>";
        return ResponseEntity.status(404).contentType(HTML_UTF8).body(body);
    }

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
        if (data == null || data.getMetaData() == null) {
            return null;
        }
        var meta = data.getMetaData();
        CategoryData cat = meta.getCategory();
        if (cat == null || !"blog".equalsIgnoreCase(cat.getLinkRewrite()) || !"blog".equalsIgnoreCase(category)
                || meta.getSite() == null || meta.getLang() == null) {
            return null;
        }
        // PHP BlogController::index: Page::getLatestBlog (the blog category plus more_categories_on_blog_listing)
        // as PageResource rows, which is what the API's blog/latests returns.
        try {
            return contentGateway.latestBlogs(meta.getSite().getContext(), meta.getLang().getIsoCode(),
                    meta.getPlatform() != null ? meta.getPlatform().getLinkRewrite() : null, null,
                    Math.max(1, Math.min(blogPerPage, 100)), 1);
        } catch (Exception e) {
            log.warn("[frontend] could not list the latest blog posts: {}", e.getMessage());
            return null;
        }
    }

    /** The directory of the site's theme (sites.theme_id), or null when it can't be found. */
    private String siteThemeDirectory(String siteContext) {
        if (siteContext == null || siteContext.isBlank()) {
            return null;
        }
        try {
            return contentGateway.siteByContext(siteContext).map(SiteRef::themeDirectory).orElse(null);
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

    /** A URL segment is a language iff it matches an ISO code of the site. */
    private boolean isKnownLang(String site, String seg) {
        try {
            return contentGateway.isLanguage(site, seg);
        } catch (Exception e) {
            return false;
        }
    }

    /** A URL segment is a platform iff it matches a platform link-rewrite of the site. */
    private boolean isKnownPlatform(String site, String seg) {
        try {
            return contentGateway.isPlatform(site, seg);
        } catch (Exception e) {
            return false;
        }
    }

    private boolean isAuthenticated() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        return a != null && a.isAuthenticated() && !(a instanceof AnonymousAuthenticationToken);
    }

    /** {@code ?cacheDown=true}, or PHP's {@code ?clear_cache} / {@code ?clearCache} (present with any value). */
    static boolean wantsCacheDown(HttpServletRequest request) {
        return "true".equalsIgnoreCase(request.getParameter("cacheDown"))
                || request.getParameter("clear_cache") != null || request.getParameter("clearCache") != null;
    }

    @GetMapping("/health")
    @ResponseBody
    public String health() {
        return "Health check OK";
    }

    /** Milliseconds since {@code start} (a {@link System#nanoTime()}), to two places, as PHP's performance figures. */
    private static double millis(long start) {
        return Math.round((System.nanoTime() - start) / 10_000.0) / 100.0;
    }

}
