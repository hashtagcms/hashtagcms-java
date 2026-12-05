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
        this.contextPath = org.hashtagcms.support.web.ContextPaths.normalize(contextPath);
    }

    /** The theme asset base for this render ({@code assets/fe/<theme directory>}); set per page from the themes table. */
    private String themeAssets;

    /** Frontend asset cache-buster (PHP: {@code FE_RESOURCE_VERSION}); blank adds nothing to asset URLs. */
    private String version = "";

    @Value("${htcms.frontend.version:}")
    void setVersion(String version) {
        this.version = version == null ? "" : version.trim();
    }

    /**
     * Where uploaded files are served from (PHP {@code hashtagcmsadmin.cmsInfo.media_path}): a path on this app
     * (default {@code /storage/media}) or a full URL such as an S3 bucket or CDN ({@code https://bucket.s3.amazonaws.com/media}).
     */
    private String mediaPath = "/storage/media";

    @Value("${htcms.frontend.media-path:/storage/media}")
    void setMediaPath(String mediaPath) {
        this.mediaPath = mediaPath == null || mediaPath.isBlank() ? "/storage/media" : mediaPath.trim();
    }

    /**
     * Where theme assets are served from (PHP {@code hashtagcms.info.assets_path.base_url}, env {@code ASSET_URL}):
     * blank serves them from this app; a URL such as {@code https://cdn.example.com} serves them from a CDN.
     */
    private String assetsBaseUrl = "";

    @Value("${htcms.frontend.assets-base-url:${ASSET_URL:}}")
    void setAssetsBaseUrl(String assetsBaseUrl) {
        this.assetsBaseUrl = assetsBaseUrl == null ? "" : assetsBaseUrl.trim();
    }

    /**
     * Per-domain asset addresses (PHP {@code assets_path} keyed by host): {@code host=url} pairs separated by commas,
     * e.g. {@code www.a.com=https://cdn-a.example.com,www.b.com=https://cdn-b.example.com}. A host listed here wins
     * over {@link #assetsBaseUrl}.
     */
    private Map<String, String> assetsBaseUrlByDomain = Map.of();

    @Value("${htcms.frontend.assets-base-url-by-domain:}")
    void setAssetsBaseUrlByDomain(String spec) {
        Map<String, String> m = new LinkedHashMap<>();
        if (spec != null) {
            for (String pair : spec.split(",")) {
                int eq = pair.indexOf('=');
                if (eq > 0 && eq < pair.length() - 1) {
                    m.put(pair.substring(0, eq).trim().toLowerCase(Locale.ROOT), pair.substring(eq + 1).trim());
                }
            }
        }
        this.assetsBaseUrlByDomain = Map.copyOf(m);
    }

    /** The request host of this render (see {@link #withHost(String)}). */
    private String host;

    /** The page of this render (see {@link #withPage(PageState)}). */
    private PageState page;

    /** Admin panel base path (PHP: {@code hashtagcmsadmin.cmsInfo.base_path}); used by {@link #adminPath(String)}. */
    @Value("${htcms.admin.prefix:/admin}")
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

    /** A per-render copy with every setting of this one. */
    private FrontendHelper copy() {
        FrontendHelper c = new FrontendHelper();
        c.contextPath = contextPath;
        c.mediaPath = mediaPath;
        c.version = version;
        c.themeAssets = themeAssets;
        c.adminPrefix = adminPrefix;
        c.translationService = translationService;
        c.locale = locale;
        c.urlPrefix = urlPrefix;
        c.assetsBaseUrl = assetsBaseUrl;
        c.assetsBaseUrlByDomain = assetsBaseUrlByDomain;
        c.host = host;
        c.page = page;
        return c;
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
        FrontendHelper c = copy();
        c.themeAssets = base;
        return c;
    }

    /** Per-render copy bound to a render locale (used for {@link #trans(String, String)}). */
    public FrontendHelper withLocale(String localeIso) {
        FrontendHelper c = copy();
        c.locale = localeIso;
        return c;
    }

    /**
     * Per-render copy bound to a language/platform link prefix (e.g. {@code en/web}).
     * A blank/null prefix disables prefixing so {@link #path(String)} behaves as before.
     * Mirrors the {@code $lang/$platform} segment added by PHP {@code htcms_get_path}.
     */
    public FrontendHelper withUrlPrefix(String prefix) {
        String p = (prefix != null && !prefix.isBlank()) ? trimSlashes(prefix) : null;
        FrontendHelper c = copy();
        c.urlPrefix = p;
        return c;
    }

    /** Per-render copy for a request host, which picks the per-domain asset address ({@link #assetBase()}). */
    public FrontendHelper withHost(String requestHost) {
        FrontendHelper c = copy();
        c.host = requestHost;
        return c;
    }

    /**
     * Per-render copy that knows the page being rendered, for {@link #siteProps()}, {@link #configData(String)},
     * {@link #sharedData(String)} and {@link #languageUrl(String)}.
     */
    public FrontendHelper withPage(PageState pageState) {
        FrontendHelper c = copy();
        c.page = pageState;
        return c;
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
        return versioned(assetBase() + "/" + stripLeadingSlash(rel));
    }

    /**
     * The theme's asset folder address without a trailing slash (PHP {@code htcms_get_resource}): on this app
     * ({@code /ctx/assets/fe/<theme>}), or under the CDN address for this host or the default one.
     */
    public String assetBase() {
        String cdn = host != null ? assetsBaseUrlByDomain.get(host.toLowerCase(Locale.ROOT)) : null;
        if (cdn == null || cdn.isBlank()) cdn = assetsBaseUrl;
        String folder = trimSlashes(themeAssets == null ? "" : themeAssets);
        if (cdn != null && !cdn.isBlank()) {
            String base = cdn.endsWith("/") ? cdn.substring(0, cdn.length() - 1) : cdn;
            return folder.isEmpty() ? base : base + "/" + folder;
        }
        return contextPath + "/" + folder;
    }

    /** PHP {@code htcms_get_resource}: any file under the theme's asset folder, with the version. */
    public String resource(String rel) {
        return rel == null || rel.isBlank() ? "" : asset(rel);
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

    /** The frontend asset version ({@code htcms.frontend.version}); blank when not set. */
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
     * PHP {@code htcms_get_language_url}: the current page in another language,
     * {@code /ctx/<iso>/<platform>/<category>}.
     */
    public String languageUrl(String isoCode) {
        return languageUrl(isoCode, null);
    }

    /** PHP {@code htcms_get_language_url($isoCode, $path)}: {@code path} in another language. */
    public String languageUrl(String isoCode, String path) {
        String platform = page != null && page.meta() != null && page.meta().getPlatform() != null
                ? page.meta().getPlatform().getLinkRewrite() : null;
        String p = path;
        if (p == null && page != null && page.meta() != null && page.meta().getCategory() != null) {
            p = page.meta().getCategory().getLinkRewrite();
        }
        String full = (isoCode == null ? "" : isoCode) + "/" + (platform == null ? "" : platform) + "/" + (p == null || "/".equals(p) ? "" : p);
        full = trimSlashes(full.replaceAll("/{2,}", "/"));
        return contextPath + "/" + full;
    }

    /**
     * PHP {@code htcms_get_site_props()}: the page's site, language, category, page and platform, plus the site
     * props as name/value pairs. Print it in a script with Thymeleaf's JavaScript inlining.
     */
    public Map<String, Object> siteProps() {
        Map<String, Object> m = new LinkedHashMap<>();
        org.hashtagcms.api.dto.MetaData meta = page != null ? page.meta() : null;
        org.hashtagcms.api.dto.SiteData site = meta != null ? meta.getSite() : null;
        CategoryData category = meta != null ? meta.getCategory() : null;
        org.hashtagcms.api.dto.PageInfo pageInfo = meta != null ? meta.getPage() : null;
        org.hashtagcms.api.dto.PlatformData platform = meta != null ? meta.getPlatform() : null;
        m.put("siteId", site != null ? site.getId() : null);
        m.put("siteContext", site != null ? site.getContext() : null);
        m.put("underMaintenance", site != null ? (int) site.getUnderMaintenance() : null);
        m.put("language", meta != null && meta.getLang() != null ? meta.getLang().getName() : null);
        m.put("categoryId", category != null ? category.getId() : null);
        m.put("categoryName", category != null ? category.getName() : null);
        m.put("categoryLinkRewrite", category != null ? category.getLinkRewrite() : null);
        m.put("pageId", pageInfo != null && pageInfo.getId() != null ? pageInfo.getId() : -1);
        m.put("pageLinkRewrite", pageInfo != null && pageInfo.getLinkRewrite() != null ? pageInfo.getLinkRewrite() : "");
        m.put("pageName", pageInfo != null && pageInfo.getName() != null ? pageInfo.getName() : "");
        m.put("platformId", platform != null ? platform.getId() : null);
        m.put("platformName", platform != null ? platform.getName() : null);
        Map<String, Object> props = new LinkedHashMap<>();
        if (meta != null && meta.getProps() != null) {
            meta.getProps().forEach(kv -> props.put(kv.getName(), kv.getValue()));
        }
        m.put("props", props);
        return m;
    }

    /**
     * PHP {@code htcms_get_config_data($key)}: one part of the site config ({@code site}, {@code defaultData},
     * {@code platforms}, {@code langs}, {@code currencies}, {@code zones}, {@code countries}, {@code categories},
     * {@code props}, {@code festivals}); null for an unknown key or when the page has no config.
     */
    public Object configData(String key) {
        org.hashtagcms.api.dto.ConfigData c = page != null ? page.config() : null;
        if (c == null || key == null) return c == null ? null : (key == null ? c : null);
        return switch (key) {
            case "site" -> c.getSite();
            case "defaultData" -> c.getDefaultData();
            case "platforms" -> c.getPlatformData();
            case "langs" -> c.getLang();
            case "currencies", "currency" -> c.getCurrency();
            case "zones" -> c.getZone();
            case "countries" -> c.getCountries();
            case "categories" -> c.getCategories();
            case "props" -> c.getProps();
            case "festivals" -> c.getFestivals();
            default -> null;
        };
    }

    /** PHP {@code htcms_get_config_data()}: the whole site config, or null. */
    public Object configData() {
        return page != null ? page.config() : null;
    }

    /**
     * PHP {@code htcms_get_shared_data($alias)}: the data of a module on this page that is marked "shared", so
     * another module can use it; null when there is no such module or it returned nothing.
     */
    public Object sharedData(String alias) {
        if (page == null || alias == null || page.modules() == null) return null;
        for (org.hashtagcms.api.dto.ModuleData m : page.modules()) {
            if (m != null && m.getShared() == 1 && alias.equals(m.getAlias())) {
                Object d = m.getData();
                boolean empty = d == null || (d instanceof Collection<?> col && col.isEmpty())
                        || (d instanceof Map<?, ?> map && map.isEmpty()) || (d instanceof CharSequence cs && cs.isEmpty());
                return empty ? null : d;
            }
        }
        return null;
    }

    /**
     * PHP {@code getFormattedDate}: how long ago the date was ("5 minutes ago", "2 days ago", "3 weeks from now"),
     * as Carbon's {@code fromNow()}. Takes a date object or text such as {@code 2026-12-01 09:30:05}; blank for null.
     */
    public String getFormattedDate(Object date) {
        return fromNow(date, java.time.LocalDateTime.now());
    }

    static String fromNow(Object date, java.time.LocalDateTime now) {
        java.time.LocalDateTime then = toLocalDateTime(date);
        if (then == null) return date == null ? "" : String.valueOf(date);
        boolean past = !then.isAfter(now);
        java.time.LocalDateTime a = past ? then : now, b = past ? now : then;
        long seconds = java.time.Duration.between(a, b).getSeconds();
        java.time.Period period = java.time.Period.between(a.toLocalDate(), b.toLocalDate());
        if (b.toLocalTime().isBefore(a.toLocalTime())) period = java.time.Period.between(a.toLocalDate(), b.toLocalDate().minusDays(1));
        long n;
        String unit;
        if (seconds < 60) { n = seconds; unit = "second"; }
        else if (seconds < 3600) { n = seconds / 60; unit = "minute"; }
        else if (seconds < 86400) { n = seconds / 3600; unit = "hour"; }
        else if (period.toTotalMonths() >= 12) { n = period.getYears(); unit = "year"; }
        else if (period.toTotalMonths() >= 1) { n = period.toTotalMonths(); unit = "month"; }
        else if (seconds >= 7 * 86400L) { n = seconds / (7 * 86400L); unit = "week"; }
        else { n = seconds / 86400; unit = "day"; }
        return n + " " + unit + (n == 1 ? "" : "s") + (past ? " ago" : " from now");
    }

    private static java.time.LocalDateTime toLocalDateTime(Object date) {
        if (date == null) return null;
        if (date instanceof java.time.LocalDateTime t) return t;
        if (date instanceof java.time.LocalDate d) return d.atStartOfDay();
        if (date instanceof java.time.OffsetDateTime o) return o.atZoneSameInstant(java.time.ZoneId.systemDefault()).toLocalDateTime();
        if (date instanceof java.time.ZonedDateTime z) return z.withZoneSameInstant(java.time.ZoneId.systemDefault()).toLocalDateTime();
        if (date instanceof java.time.Instant i) return java.time.LocalDateTime.ofInstant(i, java.time.ZoneId.systemDefault());
        if (date instanceof java.sql.Timestamp ts) return ts.toLocalDateTime();
        if (date instanceof java.sql.Date sd) return sd.toLocalDate().atStartOfDay();
        if (date instanceof java.util.Date d) return java.time.LocalDateTime.ofInstant(d.toInstant(), java.time.ZoneId.systemDefault());
        String s = String.valueOf(date).trim();
        if (s.isEmpty()) return null;
        try {
            if (s.length() == 10) return java.time.LocalDate.parse(s).atStartOfDay();
            if (s.endsWith("Z") || s.matches(".*[+-]\\d{2}:\\d{2}$")) {
                return java.time.OffsetDateTime.parse(s).atZoneSameInstant(java.time.ZoneId.systemDefault()).toLocalDateTime();
            }
            return java.time.LocalDateTime.parse(s.replace(' ', 'T'));
        } catch (java.time.format.DateTimeParseException e) {
            return null;
        }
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
        String base = mediaPath.endsWith("/") ? mediaPath.substring(0, mediaPath.length() - 1) : mediaPath;
        if (base.startsWith("http://") || base.startsWith("https://") || base.startsWith("//")) {
            return base + "/" + f;   // files kept in S3, GCS or behind a CDN
        }
        return contextPath + (base.startsWith("/") ? base : "/" + base) + "/" + f;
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

    /**
     * Removes script blocks and keeps the rest of the text (PHP {@code sanitize}): the same
     * pattern, so {@code <script>…</script>} (also with an encoded {@code /}) disappears and
     * ordinary text, spaces and punctuation stay.
     */
    public String sanitize(String str) {
        return str == null ? "" : org.hashtagcms.support.util.PublicFormRules.sanitize(str);
    }

    /** PHP {@code getHeaderMenuHtml}'s default classes (Bootstrap nav). */
    private static final Map<String, Object> DEFAULT_MENU_CSS = Map.of(
            "item", Map.of("li", "nav-item", "a", "nav-link"),
            "childItem", Map.of("li", "", "a", "dropdown-item"),
            "itemWithChild", Map.of("li", "nav-item dropdown", "a", "nav-link dropdown-toggle", "group", "dropdown-menu"),
            "active", "active");

    /** {@link #headerMenuHtml(List, int, Map, String)} with every item shown and the default classes. */
    public String headerMenuHtml(List<?> data) {
        return headerMenuHtml(data, -1, null, null);
    }

    /** {@link #headerMenuHtml(List, int, Map, String)} with the default classes. */
    public String headerMenuHtml(List<?> data, int maxLimit) {
        return headerMenuHtml(data, maxLimit, null, null);
    }

    /**
     * Header menu as {@code <li>} items (PHP {@code htcms_get_header_menu_html}). Items with a {@code child} list
     * become dropdowns. With {@code maxLimit} above 0 and more items than that, the items from position
     * {@code maxLimit} on go under a "More" dropdown, as in PHP. {@code css} overrides the classes with PHP's keys
     * ({@code item}, {@code childItem}, {@code itemWithChild}, {@code active}); the item whose {@code active_key}
     * equals {@code activeKey} gets the active class. Text and attributes are escaped.
     */
    @SuppressWarnings("unchecked")
    public String headerMenuHtml(List<?> data, int maxLimit, Map<String, Object> css, String activeKey) {
        if (data == null || data.isEmpty()) {
            return "";
        }
        Map<String, Object> c = css != null ? css : DEFAULT_MENU_CSS;
        Map<String, Object> withChild = (Map<String, Object>) c.getOrDefault("itemWithChild", DEFAULT_MENU_CSS.get("itemWithChild"));
        int count = data.size();
        int menuMax = maxLimit <= 0 ? count : maxLimit;
        boolean shouldAddMore = count > menuMax;
        StringBuilder html = new StringBuilder();
        for (int index = 0; index < count; index++) {
            if (!(data.get(index) instanceof Map<?, ?> raw)) {
                continue;
            }
            Map<String, Object> menu = (Map<String, Object>) raw;
            if (shouldAddMore && index == menuMax - 1) {
                html.append("<li class='").append(attr(withChild.get("li"))).append("'><a data-toggle='dropdown' aria-haspopup='true'")
                        .append(" aria-expanded='false' class='").append(attr(withChild.get("a"))).append("' title='More' href='#'>More</a>")
                        .append("<ul class='").append(attr(withChild.get("group"))).append("'>");
            }
            List<?> children = menu.get("child") instanceof List<?> l ? l : List.of();
            boolean hasChild = !children.isEmpty();
            html.append(menuItem(menu, !hasChild, c, false, activeKey));
            if (hasChild) {
                html.append("<ul class='").append(attr(withChild.get("group"))).append("'>");
                for (Object child : children) {
                    if (child instanceof Map<?, ?> childMenu) {
                        html.append(menuItem((Map<String, Object>) childMenu, true, c, true, activeKey));
                    }
                }
                html.append("</ul></li>");
            }
            if (shouldAddMore && index == count - 1) {
                html.append("</ul></li>");
            }
        }
        return html.toString();
    }

    /** PHP {@code LayoutManager::makeMenu}. */
    @SuppressWarnings("unchecked")
    private String menuItem(Map<String, Object> data, boolean withLi, Map<String, Object> css, boolean isChild, String activeKey) {
        Map<String, Object> item = (Map<String, Object>) css.getOrDefault(isChild ? "childItem" : "item",
                DEFAULT_MENU_CSS.get(isChild ? "childItem" : "item"));
        Map<String, Object> withChild = (Map<String, Object>) css.getOrDefault("itemWithChild", DEFAULT_MENU_CSS.get("itemWithChild"));
        Object key = data.get("active_key");
        String activeCss = key != null && activeKey != null && key.toString().equals(activeKey)
                ? " " + css.getOrDefault("active", "active") : "";
        Object nav = data.get("link_navigation");
        String link = path(nav != null && !nav.toString().isEmpty() ? nav.toString() : String.valueOf(data.getOrDefault("link_rewrite", "")));
        StringBuilder other = new StringBuilder();
        for (String[] param : new String[][]{{"target", "target"}, {"link_relation", "rel"}, {"title", "title"}}) {
            Object v = data.get(param[0]);
            if (v != null && !v.toString().isEmpty()) {
                other.append(' ').append(param[1]).append("='").append(attr(v)).append("' ");
            }
        }
        String liCss = withLi ? String.valueOf(item.getOrDefault("li", "")) : String.valueOf(withChild.getOrDefault("li", ""));
        String aCss = withLi ? String.valueOf(item.getOrDefault("a", "")) : String.valueOf(withChild.getOrDefault("a", ""));
        String dataCss = withLi ? "" : " data-toggle=\"dropdown\" aria-haspopup=\"true\" aria-expanded=\"false\" ";
        return "<li class='" + attr(liCss + activeCss) + "' " + dataCss + "><a " + other + "class='" + attr(aCss)
                + "' href='" + attr(link) + "'>" + attr(data.get("name")) + "</a>" + (withLi ? "</li>" : "");
    }

    private static String attr(Object value) {
        return value == null ? "" : value.toString().replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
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

