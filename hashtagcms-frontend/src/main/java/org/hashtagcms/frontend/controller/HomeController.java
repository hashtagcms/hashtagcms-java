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

    private final LoadDataProvider loadDataProvider;
    private final PageRenderer pageRenderer;
    private final SiteRepository siteRepository;
    private final org.hashtagcms.core.repo.jparepos.LangRepository langRepository;
    private final org.hashtagcms.core.repo.jparepos.PlatformRepository platformRepository;

    @Value("${htcms.fe.site:}")
    private String defaultSite;
    @Value("${htcms.fe.platform:web}")
    private String defaultPlatform;
    @Value("${htcms.fe.lang:en}")
    private String defaultLang;
    @Value("${htcms.fe.store-id:1}")
    private String defaultStoreId;
    /**
     * PHP {@code LayoutManager::setMandatoryCheck}: when true (default), a page whose mandatory
     * module returned nothing ({@code isContentFound = false}) answers 404.
     */
    @Value("${htcms.fe.mandatory-module-check:true}")
    private boolean mandatoryModuleCheck = true;

    /** Home page (category "/"). */
    @GetMapping("/")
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
    @GetMapping({"/{p1:(?!assets$|webjars$|uploads$|media$|storage$).+}", "/{p1:(?!assets$|webjars$|uploads$|media$|storage$).+}/{*rest}"})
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
        String platform = firstNonBlank(httpRequest.getParameter("platform"), attrPlatform, urlPlatform, defaultPlatform);
        String lang = firstNonBlank(httpRequest.getParameter("lang"), attrLang, urlLang, defaultLang);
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

            // Mandatory-module guard (PHP FrontendBaseController): a mandatory module that
            // returned nothing means there is no content for this URL → 404.
            if (mandatoryModuleCheck && data != null && Boolean.FALSE.equals(data.getIsContentFound())) {
                log.debug("[frontend] mandatory module returned no content for '{}'", category);
                return notFound(category);
            }

            // Required-login guard (Laravel: guests hitting a protected category, or a page
            // whose module row has required_login=1, are bounced to /login?redirect=<intended>,
            // then returned after login).
            CategoryData cat = data != null && data.getMetaData() != null ? data.getMetaData().getCategory() : null;
            boolean loginRequired = (cat != null && cat.getRequiredLogin() == 1)
                    || (data != null && Boolean.TRUE.equals(data.getIsLoginRequired()));
            if (loginRequired && !isAuthenticated()) {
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
            if (errorMessage != null && !errorMessage.isBlank()) {
                extras.put("errorMessage", errorMessage);
            }
            String redirect = httpRequest.getParameter("redirect");
            if (redirect != null && !redirect.isBlank()) {
                extras.put("redirect", redirect);
            }
            return ResponseEntity.ok()
                    .contentType(MediaType.TEXT_HTML)
                    .body(pageRenderer.render(data, extras, langOrPlatformInUrl));
        } catch (org.hashtagcms.core.exceptions.ResourceNotFoundException nf) {
            // Unknown category/page → 404 (not a server error).
            log.debug("[frontend] no such page '{}': {}", category, nf.getMessage());
            return notFound(category);
        } catch (Exception ex) {
            log.warn("[frontend] could not render category '{}'", category, ex);
            return ResponseEntity.status(502)
                    .contentType(MediaType.TEXT_HTML)
                    .body("<!doctype html><html><body style='font-family:sans-serif;padding:2rem'>"
                            + "<h1>Page temporarily unavailable</h1><p>Could not load content for <code>"
                            + escapeHtml(category) + "</code>.</p></body></html>");
        }
    }

    /** The theme's 404 page, or a plain one when the theme has none. */
    private ResponseEntity<String> notFound(String category) {
        String themed = pageRenderer.renderNotFound(category);
        return ResponseEntity.status(404)
                .contentType(MediaType.TEXT_HTML)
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
     * domain), falling back to the configured {@code htcms.fe.site} context.
     */
    private String resolveSiteContext(HttpServletRequest request) {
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
