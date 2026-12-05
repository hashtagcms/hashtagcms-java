package org.hashtagcms.frontend.render;

import org.hashtagcms.api.dto.CategoryData;
import org.springframework.beans.factory.annotation.Autowired;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.*;


/**
 * Thymeleaf-facing helper that mirrors the PHP Blade helper functions used by the
 * frontend module views (htcms_get_path, htcms_get_image_resource, htcms_trans, …).
 * Exposed to module templates as the {@code h} context variable, e.g.
 * {@code th:href="${h.path('/')}"} or {@code th:src="${h.img('logo.png')}"}.
 */
@Component
public class FrontendHelper {

    private String contextPath;

    /** Normalised so a root context ({@code /}) never yields {@code //path} links. */
    @Value("${server.servlet.context-path:}")
    void setContextPath(String contextPath) {
        this.contextPath = org.hashtagcms.core.web.ContextPaths.normalize(contextPath);
    }

    /** The theme asset base for this render ({@code assets/fe/<theme directory>}); set per page from the themes table. */
    private String themeAssets;

    /** Frontend asset cache-buster (PHP: {@code FE_RESOURCE_VERSION}); blank adds nothing to asset URLs. */
    private String version = "";

    @Value("${htcms.fe.version:}")
    void setVersion(String version) {
        this.version = version == null ? "" : version.trim();
    }

    /** Admin panel base path (PHP: {@code hashtagcmsadmin.cmsInfo.base_path}); used by {@link #adminPath(String)}. */
    @Value("${cms.admin.prefix:/admin}")
    private String adminPrefix;

    @Autowired(required = false)
    private TranslationService translationService;

    /** Current render locale (ISO code) for {@link #trans(String, String)}. */
    private String locale;

    /**
     * Language/platform URL prefix to keep on generated links (e.g. {@code en/web}) when
     * the current request carried a language or platform segment — mirrors PHP's
     * {@code LayoutManager::hasLangOrPlatformInUrl()} driving {@code htcms_get_path}.
     * Blank/null means links are emitted without a prefix.
     */
    private String urlPrefix;

    /** Default constructor for the Spring-managed bean ({@code @Value} field injection). */
    public FrontendHelper() {
    }

    /** Copy constructor used to build per-render, theme-scoped instances. */
    private FrontendHelper(String contextPath, String themeAssets, String adminPrefix,
                           TranslationService translationService, String locale, String urlPrefix, String version) {
        this.contextPath = contextPath;
        this.version = version;
        this.themeAssets = themeAssets;
        this.adminPrefix = adminPrefix;
        this.translationService = translationService;
        this.locale = locale;
        this.urlPrefix = urlPrefix;
    }

    /**
     * Returns a per-render copy whose {@link #img(String)} / {@link #asset(String)}
     * resolve against the given theme asset base (e.g. {@code assets/fe/classic}),
     * so module templates reference the assets of the <b>category's</b> theme. When
     * the override is blank the current asset base is kept.
     */
    public FrontendHelper withThemeAssets(String themeAssetsOverride) {
        String base = (themeAssetsOverride != null && !themeAssetsOverride.isBlank())
                ? themeAssetsOverride : this.themeAssets;
        return new FrontendHelper(this.contextPath, base, this.adminPrefix, this.translationService, this.locale, this.urlPrefix, this.version);
    }

    /** Per-render copy bound to a render locale (used for {@link #trans(String, String)}). */
    public FrontendHelper withLocale(String localeIso) {
        return new FrontendHelper(this.contextPath, this.themeAssets, this.adminPrefix, this.translationService, localeIso, this.urlPrefix, this.version);
    }

    /**
     * Per-render copy bound to a language/platform link prefix (e.g. {@code en/web}).
     * A blank/null prefix disables prefixing so {@link #path(String)} behaves as before.
     * Mirrors the {@code $lang/$platform} segment added by PHP {@code htcms_get_path}.
     */
    public FrontendHelper withUrlPrefix(String prefix) {
        String p = (prefix != null && !prefix.isBlank()) ? trimSlashes(prefix) : null;
        return new FrontendHelper(this.contextPath, this.themeAssets, this.adminPrefix, this.translationService, this.locale, p, this.version);
    }

    /**
     * Site-relative path -&gt; absolute app path (mirrors PHP {@code htcms_get_path}).
     * When the current request carried a language/platform segment (see
     * {@link #withUrlPrefix(String)}), the resolved {@code lang/platform} prefix is kept
     * on the generated link so navigation stays in the same language/platform; otherwise
     * the plain context-relative path is returned.
     */
    public String path(String url) {
        String u = (url == null) ? "" : url.trim();
        u = u.startsWith("/") ? u.substring(1) : u;   // strip a single leading slash
        if ("/".equals(url)) {
            u = "";                                    // home
        }
        if (urlPrefix != null && !urlPrefix.isBlank()) {
            String full = u.isEmpty() ? urlPrefix + "/" : urlPrefix + "/" + u;
            full = full.replaceAll("/{2,}", "/");      // collapse accidental double slashes
            return contextPath + "/" + full;
        }
        if (u.isEmpty()) {
            return contextPath + "/";
        }
        return contextPath + "/" + u;
    }

    /**
     * Admin-panel path (mirrors PHP {@code htcms_admin_path}). Always context-relative to
     * the admin base path and never language/platform-prefixed, since the admin app owns
     * its own {@code /admin/**} routes. {@code adminPath('dashboard')} -&gt; {@code /ctx/admin/dashboard}.
     */
    public String adminPath(String name) {
        String base = (adminPrefix == null || adminPrefix.isBlank()) ? "/admin" : adminPrefix;
        if (!base.startsWith("/")) {
            base = "/" + base;
        }
        if (name == null || name.isBlank()) {
            return contextPath + base;
        }
        String n = name.startsWith("/") ? name.substring(1) : name;
        return contextPath + base + "/" + n;
    }

    /** Admin-panel base path (mirrors PHP {@code htcms_admin_path()} with no argument). */
    public String adminPath() {
        return adminPath(null);
    }

    /** Trim leading/trailing slashes from a URL segment string. */
    private static String trimSlashes(String s) {
        int start = 0, end = s.length();
        while (start < end && s.charAt(start) == '/') {
            start++;
        }
        while (end > start && s.charAt(end - 1) == '/') {
            end--;
        }
        return s.substring(start, end);
    }

    /** Theme image URL with the version (kept for older templates; same as {@link #image(String)}). */
    public String img(String name) {
        return image(name);
    }

    /** Any file under the theme's asset folder, with the version: {@code asset('js/app.js')}. */
    public String asset(String rel) {
        return versioned(contextPath + "/" + themeAssets + "/" + stripLeadingSlash(rel));
    }

    /** Theme CSS URL with the version (mirrors PHP {@code htcms_get_css_resource}). */
    public String css(String name) {
        return asset("css/" + stripLeadingSlash(name));
    }

    /** Theme JS URL with the version (mirrors PHP {@code htcms_get_js_resource}). */
    public String js(String name) {
        return asset("js/" + stripLeadingSlash(name));
    }

    /** Theme image URL with the version (mirrors PHP {@code htcms_get_image_resource}). */
    public String image(String name) {
        return asset("img/" + stripLeadingSlash(name));
    }

    /** The frontend asset version ({@code htcms.fe.version}); blank when not set. */
    public String getVersion() {
        return version;
    }

    /** Appends {@code ?v=<version>} (or {@code &v=} when the URL has a query); unchanged when the version is blank. */
    public static String appendVersion(String url, String version) {
        if (url == null || version == null || version.isBlank()) {
            return url;
        }
        return url + (url.contains("?") ? "&" : "?") + "v=" + version;
    }

    private String versioned(String url) {
        return appendVersion(url, version);
    }

    private static String stripLeadingSlash(String s) {
        if (s == null) return "";
        return s.startsWith("/") ? s.substring(1) : s;
    }

    /**
     * Translation lookup (PHP {@code trans()/__()}). Resolves {@code key} (optionally
     * namespaced, e.g. {@code hashtagcms::links.dashboard}) in the current render
     * locale, falling back to the default locale, then {@code fallback}, then the key.
     */
    public String trans(String key, String fallback) {
        if (translationService != null) {
            return translationService.translate(key, locale, fallback);
        }
        return fallback != null ? fallback : key;
    }

    /** Single-arg translation (PHP {@code __('group.key')}); the key is its own fallback. */
    public String trans(String key) {
        return trans(key, null);
    }

    /** Current render locale (ISO code), exposed for templates that need it. */
    public String getLocale() {
        return locale;
    }

    /** Gravatar URL for an email (mirrors the PHP md5-based avatar). */
    public String gravatar(String email, int size) {
        String hash = md5(email == null ? "" : email.trim().toLowerCase());
        return "https://www.gravatar.com/avatar/" + hash + "?d=mp&s=" + size;
    }

    private static String md5(String s) {
        try {
            byte[] d = java.security.MessageDigest.getInstance("MD5")
                    .digest(s.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    public String getContextPath() {
        return contextPath;
    }

    public String getThemeAssets() {
        return themeAssets;
    }

    /**
     * Media resource URL (mirrors PHP {@code htcms_get_media}). Returns an absolute or context-relative path.
     */
    public String media(String file) {
        if (file == null || file.isBlank()) {
            return "";
        }
        if (file.startsWith("http://") || file.startsWith("https://") || file.startsWith("//")) {
            return file;
        }
        if (file.startsWith("/uploads/") || file.startsWith("/media/") || file.startsWith("/storage/media/")) {
            return contextPath + file;
        }
        if (file.startsWith("uploads/") || file.startsWith("storage/media/")) {
            return contextPath + "/" + file;
        }
        String f = file.startsWith("/") ? file.substring(1) : file;
        return contextPath + "/media/" + f;
    }

    /** Format a Date, LocalDate, LocalDateTime or Timestamp (mirrors PHP {@code getFormattedDate}). */
    public String formatDate(Object date, String pattern) {
        if (date == null) {
            return "";
        }
        String pat = (pattern != null && !pattern.isBlank()) ? pattern : "yyyy-MM-dd";
        try {
            if (date instanceof java.time.temporal.TemporalAccessor ta) {
                return java.time.format.DateTimeFormatter.ofPattern(pat).format(ta);
            }
            if (date instanceof java.util.Date d) {
                return new java.text.SimpleDateFormat(pat).format(d);
            }
        } catch (Exception ignored) {
        }
        return String.valueOf(date);
    }

    /** Format a date with default format "yyyy-MM-dd". */
    public String formatDate(Object date) {
        return formatDate(date, "yyyy-MM-dd");
    }

    private static final java.util.regex.Pattern SCRIPT_BLOCK = java.util.regex.Pattern.compile(
            "(script.*?(?:/|&#47;|&#x0002F;)script)",
            java.util.regex.Pattern.CASE_INSENSITIVE | java.util.regex.Pattern.UNICODE_CASE | java.util.regex.Pattern.DOTALL);

    /**
     * Removes script blocks and keeps the rest of the text (PHP {@code sanitize}): the same
     * pattern, so {@code <script>…</script>} (also with an encoded {@code /}) disappears and
     * ordinary text, spaces and punctuation stay.
     */
    public String sanitize(String str) {
        if (str == null) {
            return "";
        }
        return SCRIPT_BLOCK.matcher(str).replaceAll("");
    }

    /**
     * Breadcrumbs builder (mirrors PHP {@code htcms_get_breadcrumb}).
     * Returns a list of maps with keys 'label', 'path', and 'active'.
     */
    public List<Map<String, Object>> breadcrumb(CategoryData category, Object page) {
        List<Map<String, Object>> list = new ArrayList<>();
        Map<String, Object> home = new LinkedHashMap<>();
        home.put("label", "Home");
        home.put("path", path("/"));
        home.put("active", false);
        list.add(home);

        if (category != null && category.getName() != null && !category.getName().isBlank()) {
            Map<String, Object> cat = new LinkedHashMap<>();
            cat.put("label", category.getName());
            cat.put("path", path(category.getLinkRewrite() != null ? category.getLinkRewrite() : ""));
            cat.put("active", false);
            list.add(cat);
        }

        String pageName = null;
        if (page instanceof String s && !s.isBlank()) {
            pageName = s;
        } else if (page instanceof Map<?, ?> m) {
            Object n = m.get("name");
            if (n == null) n = m.get("title");
            if (n != null) pageName = n.toString();
        }

        if (pageName != null && !pageName.isBlank()) {
            Map<String, Object> pg = new LinkedHashMap<>();
            pg.put("label", pageName);
            pg.put("path", "#");
            pg.put("active", false);
            list.add(pg);
        }

        if (!list.isEmpty()) {
            list.get(list.size() - 1).put("active", true);
        }
        return Collections.unmodifiableList(list);
    }

    /** Convenience breadcrumb builder when only category is available. */
    public List<Map<String, Object>> breadcrumb(CategoryData category) {
        return breadcrumb(category, null);
    }
}

