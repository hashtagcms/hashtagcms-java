package org.hashtagcms.admin.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.Getter;

/**
 * Assembles the {@code adminConfig} object exposed to the admin UI (JS). Values now
 * come from {@link AdminProperties} (bound from {@code htcms.admin.*}) rather than
 * being hardcoded, so the whole PHP {@code hashtagcmsadmin.php cmsInfo} block is
 * editable as properties. Infra-level keys (context path, prefixes, pagination) are
 * bound here directly as they live under different, app-wide property namespaces.
 */
@Component
@Getter
public class AdminUiConfig {

    @Value("${htcms.admin.pagination.items-per-page:20}") private long limit;
    @Value("${htcms.admin.pagination.prev-sign:<<}")          private String prevSign;
    @Value("${htcms.admin.pagination.next-sign:>>}")          private String nextSign;
    private String contextPath = "";
    @Value("${htcms.admin.prefix:/admin}")           private String adminPrefix;
    /** API base path with a leading slash, e.g. {@code /api/hashtagcms} (from {@code htcms.api.route-prefix}). */
    private String apiPrefix = "/api/hashtagcms";

    private final AdminProperties admin;

    @Value("${htcms.api.route-prefix:api/hashtagcms}")
    void setApiPrefix(String routePrefix) {
        String p = routePrefix == null ? "" : routePrefix.trim();
        while (p.endsWith("/")) p = p.substring(0, p.length() - 1);
        this.apiPrefix = p.isEmpty() ? "" : (p.startsWith("/") ? p : "/" + p);
    }

    /** Normalised so a root context ({@code /}) never yields {@code //admin} links. */
    @Value("${server.servlet.context-path:}")
    void setContextPath(String contextPath) {
        this.contextPath = org.hashtagcms.support.web.ContextPaths.normalize(contextPath);
    }

    public AdminUiConfig(AdminProperties admin) {
        this.admin = admin;
    }

    // --- Backward-compatible getters delegating to AdminProperties -------------
    public String getSiteLabel()        { return admin.getSiteLabel(); }
    public String getVersion()          { return admin.getVersion(); }
    public String getTheme()            { return admin.getTheme(); }
    public String getThemeAssets()      { return admin.getThemeAssets(); }
    public String getResourceDir()      { return admin.getResourceDir(); }
    public String getMediaPath()        { return admin.getMediaPath(); }
    public boolean isShowDeletePopup()  { return admin.isShowDeletePopup(); }
    public boolean isShowDownloadButton() { return admin.isShowDownloadButton(); }
    public String getCommonViewPath()   { return admin.getCommonViewPath(); }

    /**
     * Admin theme asset folder URL: {@code <app url or context path>/<theme assets>}, e.g.
     * {@code /hashtag-cms/assets/be/modern}. Follows {@code htcms.admin.theme-folder}, never hardcoded.
     */
    public String getAssetBase() {
        String appUrl = admin.getAppUrl();
        String root = (appUrl != null && !appUrl.isBlank()) ? stripTrailingSlash(appUrl.trim()) : contextPath;
        String assets = admin.getThemeAssets();
        assets = assets.startsWith("/") ? assets.substring(1) : assets;
        return root + "/" + stripTrailingSlash(assets);
    }

    /**
     * Admin asset URL with the version (PHP {@code htcms_admin_asset}): {@code asset('css/app.css')}
     * gives {@code <asset base>/css/app.css?v=<htcms.admin.version>}; nothing is added when the
     * version is blank, and {@code &v=} is used when the URL already has a query.
     * In templates: {@code th:href="${#adminAssets.asset('css/app.css')}"}.
     */
    public String asset(String url) {
        String rel = url == null ? "" : (url.startsWith("/") ? url.substring(1) : url);
        String full = getAssetBase() + "/" + rel;
        String version = admin.getVersion();
        if (version == null || version.isBlank()) {
            return full;
        }
        return full + (full.contains("?") ? "&" : "?") + "v=" + version.trim();
    }

    private static String stripTrailingSlash(String s) {
        return s.endsWith("/") ? s.substring(0, s.length() - 1) : s;
    }

    public Map<String, Object> getFullAdminConfig() {
        Map<String, Object> cfg = new LinkedHashMap<>();
        cfg.put("app_url",              admin.getAppUrl());
        cfg.put("defaultPage",          admin.getDefaultPage());
        cfg.put("site_label",           admin.getSiteLabel());
        cfg.put("base_path",            org.hashtagcms.support.web.ContextPaths.join(contextPath, adminPrefix));
        cfg.put("version",              admin.getVersion());
        cfg.put("theme",                admin.getTheme());
        cfg.put("theme_assets",         admin.getThemeAssets());
        String mediaPath = admin.getMediaPath();
        if (!contextPath.isEmpty()) {
            if (mediaPath != null && !mediaPath.startsWith("http://") && !mediaPath.startsWith("https://") && !mediaPath.startsWith("//")) {
                String mp = mediaPath.startsWith("/") ? mediaPath : "/" + mediaPath;
                mediaPath = contextPath + mp;
            }
        }
        cfg.put("media_path",           mediaPath);
        cfg.put("show_download_button", admin.isShowDownloadButton());
        cfg.put("records_per_page",     admin.getRecordsPerPage());
        cfg.put("action_field_title",   admin.getActionFieldTitle());
        cfg.put("action_as_ajax",       admin.getActionAsAjax());
        cfg.put("action_icon_css",      admin.getActionIconCss());
        cfg.put("module_types",         admin.getModuleTypes());
        cfg.put("make_field_as_link",   admin.getMakeFieldAsLink());
        return cfg;
    }
}