package org.hashtagcms.support.web;

import jakarta.servlet.http.HttpServletRequest;
import org.hashtagcms.api.dto.AlternateLink;
import org.hashtagcms.api.dto.CategoryAllData;
import org.hashtagcms.api.dto.ConfigData;
import org.hashtagcms.api.dto.DefaultData;
import org.hashtagcms.api.dto.LangData;
import org.hashtagcms.api.dto.PlatformData;
import org.hashtagcms.api.dto.PropData;
import org.hashtagcms.api.gateway.SiteHosts;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * One address per page (PHP {@code HashtagCms\Core\Utils\CanonicalUrl}). The canonical link, the hreflang links, the
 * load-data API's {@code meta.canonicalUrl} / {@code meta.alternates} and the redirect from a default
 * {@code /{lang}/{platform}} prefix are all built here, so they always agree.
 *
 * <ul>
 *   <li>The default language and platform are left out: {@code /blog}, not {@code /en/web/blog}.</li>
 *   <li>When either one is not the default, both stay ({@code /hi/web/blog}, {@code /en/android/blog}).</li>
 *   <li>Both also stay when the page's first segment is itself a language code or a platform (a category named
 *       {@code hi}), because the short form would be read as that language.</li>
 *   <li>The site's default category is the site root: {@code /} (or {@code /hi/web} for another language).</li>
 *   <li>{@code ?page=N} is kept only above page 1; every other query parameter is dropped.</li>
 * </ul>
 *
 * <p>The base is the site prop {@code canonical_base} when set, else the request's own scheme, host, port and
 * context path when the request host is the site's domain ({@code www.} and the port ignored), else the site's
 * domain with the request's scheme and context path.</p>
 */
public final class CanonicalUrl {

    /** Site prop that pins the base of every canonical URL, such as {@code https://www.example.com}. */
    public static final String BASE_PROP = "canonical_base";

    private static final Pattern SCHEME = Pattern.compile("^[a-zA-Z][a-zA-Z0-9+.-]*://.*");

    private final String base;
    private final String defaultLang;
    private final String defaultPlatform;
    private final List<String> langCodes;
    private final List<String> platformCodes;
    private final String defaultCategory;

    public CanonicalUrl(String base, String defaultLang, String defaultPlatform,
                        List<String> langCodes, List<String> platformCodes, String defaultCategory) {
        this.base = stripTrailingSlashes(base == null ? "" : base);
        this.defaultLang = defaultLang == null ? "" : defaultLang;
        this.defaultPlatform = defaultPlatform == null ? "" : defaultPlatform;
        this.langCodes = clean(langCodes);
        this.platformCodes = clean(platformCodes);
        this.defaultCategory = trimSlashes(defaultCategory == null ? "" : defaultCategory);
    }

    /** From the site config the frontend loads (site-configs: site, defaultData, langs, platforms, props). */
    public static CanonicalUrl fromConfig(ConfigData config, HttpServletRequest request) {
        if (config == null || config.getSite() == null || config.getDefaultData() == null) {
            return null;
        }
        DefaultData defaults = config.getDefaultData();
        List<LangData> langs = config.getLang() != null ? config.getLang() : List.of();
        List<PlatformData> platforms = config.getPlatformData() != null ? config.getPlatformData() : List.of();
        String defaultLang = "";
        for (LangData l : langs) {
            if (l != null && l.getId() == defaults.getLangId()) {
                defaultLang = l.getIsoCode();
            }
        }
        String defaultPlatform = "";
        for (PlatformData p : platforms) {
            if (p != null && p.getId() == defaults.getPlatformId()) {
                defaultPlatform = p.getLinkRewrite();
            }
        }
        String defaultCategory = defaults.getCategory() != null ? defaults.getCategory().getLinkRewrite() : null;
        if ((defaultCategory == null || defaultCategory.isEmpty()) && config.getCategories() != null) {
            for (CategoryAllData c : config.getCategories()) {
                if (c != null && c.getId() != null && c.getId() == defaults.getCategoryId()) {
                    defaultCategory = c.getLinkRewrite();
                }
            }
        }
        List<String> langCodes = new ArrayList<>();
        langs.forEach(l -> langCodes.add(l == null ? null : l.getIsoCode()));
        List<String> platformCodes = new ArrayList<>();
        platforms.forEach(p -> platformCodes.add(p == null ? null : p.getLinkRewrite()));
        return new CanonicalUrl(baseFor(config.getSite().getDomain(), propValue(config.getProps(), BASE_PROP), request),
                defaultLang, defaultPlatform, langCodes, platformCodes, defaultCategory);
    }

    /** The base every canonical URL starts with, without a trailing slash (see the class comment). */
    public static String baseFor(String siteDomain, String canonicalBase, HttpServletRequest request) {
        String scheme = request != null && request.getScheme() != null ? request.getScheme() : "https";
        String cb = canonicalBase == null ? "" : canonicalBase.trim();
        if (!cb.isEmpty()) {
            return stripTrailingSlashes(SCHEME.matcher(cb).matches() ? cb : scheme + "://" + cb.replaceAll("^/+", ""));
        }
        if (request == null) {
            String d = siteDomain == null ? "" : siteDomain.trim();
            return d.isEmpty() ? "" : stripTrailingSlashes(SCHEME.matcher(d).matches() ? d : "https://" + d);
        }
        String contextPath = ContextPaths.normalize(request.getContextPath());
        String domain = siteDomain == null ? "" : siteDomain.trim();
        if (domain.isEmpty() || SiteHosts.same(domain, request.getServerName())) {
            return stripTrailingSlashes(requestRoot(request) + contextPath);
        }
        String host = domain.replaceFirst("^[a-zA-Z][a-zA-Z0-9+.-]*://", "").split("[/?#]", 2)[0];
        return stripTrailingSlashes(scheme + "://" + host + contextPath);
    }

    /** {@code scheme://host[:port]} of the request (the port only when it is not the scheme's own). */
    public static String requestRoot(HttpServletRequest request) {
        String scheme = request.getScheme();
        int port = request.getServerPort();
        boolean defaultPort = ("http".equals(scheme) && port == 80) || ("https".equals(scheme) && port == 443);
        String host = request.getServerName();
        if (host != null && host.contains(":") && !host.startsWith("[")) {
            host = "[" + host + "]"; // IPv6 literal
        }
        return scheme + "://" + host + (defaultPort || port <= 0 ? "" : ":" + port);
    }

    /** A prop's value from a site-configs {@code props} list, or null. */
    public static String propValue(List<PropData> props, String name) {
        if (props == null) {
            return null;
        }
        for (PropData p : props) {
            if (p != null && Objects.equals(p.getName(), name)) {
                return p.getValue();
            }
        }
        return null;
    }

    public String base() {
        return base;
    }

    public String defaultLang() {
        return defaultLang;
    }

    public String defaultPlatform() {
        return defaultPlatform;
    }

    public List<String> langCodes() {
        return langCodes;
    }

    /** The canonical path without the base: {@code /}, {@code /blog/my-post}, {@code /hi/web/blog/my-post}. */
    public String path(String lang, String platform, String pagePath) {
        String p = pagePath(pagePath);
        String path = prefix(lang, platform, p) + (p.isEmpty() ? "" : "/" + p);
        return path.isEmpty() ? "/" : path;
    }

    /** The full canonical URL, with {@code ?page=N} only above page 1. */
    public String url(String lang, String platform, String pagePath, Object page) {
        String path = path(lang, platform, pagePath);
        String url = base + ("/".equals(path) && !base.isEmpty() ? "/" : path);
        int n = pageNumber(page);
        return n > 1 ? url + "?page=" + n : url;
    }

    public String url(String lang, String platform, String pagePath) {
        return url(lang, platform, pagePath, null);
    }

    /**
     * hreflang links: one per language of the site, plus {@code x-default} (the default language), each the canonical
     * URL of this page in that language. Empty when the site has only one language.
     */
    public List<AlternateLink> alternates(String platform, String pagePath, Object page) {
        if (langCodes.size() < 2) {
            return List.of();
        }
        List<AlternateLink> links = new ArrayList<>();
        for (String code : langCodes) {
            links.add(new AlternateLink(code, url(code, platform, pagePath, page)));
        }
        if (!defaultLang.isEmpty()) {
            links.add(new AlternateLink("x-default", url(defaultLang, platform, pagePath, page)));
        }
        return links;
    }

    /** The page's path without the language and platform: trimmed of slashes, and "" for the default category. */
    public String pagePath(String pagePath) {
        String p = trimSlashes((pagePath == null ? "" : pagePath).replaceAll("/{2,}", "/"));
        if (!p.isEmpty() && !defaultCategory.isEmpty() && p.equals(defaultCategory)) {
            return "";
        }
        return p;
    }

    /**
     * {@code /{lang}/{platform}} when the URL of this page needs it, else "". The page path is used as given (no
     * default category handling), so the redirect can fix only the prefix and keep the rest of the URL.
     */
    public String prefix(String lang, String platform, String pagePath) {
        String l = lang == null || lang.isEmpty() ? defaultLang : lang;
        String pl = platform == null || platform.isEmpty() ? defaultPlatform : platform;
        String p = trimSlashes(pagePath == null ? "" : pagePath);
        boolean needed = !l.equals(defaultLang) || !pl.equals(defaultPlatform);
        if (!needed && !p.isEmpty()) {
            String first = p.split("/", 2)[0];
            needed = langCodes.contains(first) || platformCodes.contains(first);
        }
        return needed ? "/" + l + "/" + pl : "";
    }

    /** A page number from {@code ?page} (1 when it is missing or not a whole number). */
    public static int pageNumber(Object page) {
        if (page instanceof Integer i) {
            return Math.max(1, i);
        }
        if (page instanceof String s && !s.isEmpty() && s.chars().allMatch(Character::isDigit)) {
            try {
                return Math.max(1, Integer.parseInt(s));
            } catch (NumberFormatException tooBig) {
                return 1;
            }
        }
        return 1;
    }

    /**
     * Where a GET of {@code originalPath} (the path after the context path, as typed, e.g. {@code /en/web/example/})
     * should go instead, or null when it is already at its canonical address. {@code lang}/{@code platform} are the
     * ones the URL named (null when it named none) and {@code pagePath} what is left after them. Only the prefix
     * and a trailing slash are fixed: {@code /en/web/home} goes to {@code /home}.
     */
    public String redirectPath(String originalPath, String lang, String platform, String pagePath) {
        if (defaultLang.isEmpty() || defaultPlatform.isEmpty() || originalPath == null) {
            return null;
        }
        boolean trailingSlash = !"/".equals(originalPath) && originalPath.endsWith("/");
        boolean prefixed = lang != null || platform != null;
        if (!prefixed && !trailingSlash) {
            return null;
        }
        String l = lang != null ? lang : defaultLang;
        String pl = platform != null ? platform : defaultPlatform;
        String p = trimSlashes(pagePath == null ? "" : pagePath.replaceAll("/{2,}", "/"));
        String expected = prefix(l, pl, p) + (p.isEmpty() ? "" : "/" + p);
        expected = expected.isEmpty() ? "/" : expected;
        String current = "/" + trimSlashes(originalPath.replaceAll("/{2,}", "/"));
        if (current.equals(expected) && !trailingSlash) {
            return null;
        }
        return expected;
    }

    private static List<String> clean(List<String> codes) {
        List<String> out = new ArrayList<>();
        if (codes != null) {
            for (String c : codes) {
                if (c != null && !c.isEmpty()) {
                    out.add(c);
                }
            }
        }
        return List.copyOf(out);
    }

    static String trimSlashes(String s) {
        return s.replaceAll("^/+", "").replaceAll("/+$", "");
    }

    private static String stripTrailingSlashes(String s) {
        return s.replaceAll("/+$", "");
    }
}
