package org.hashtagcms.admin.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.NestedConfigurationProperty;

import java.util.List;
import java.util.Map;

/**
 * Typed admin configuration — the Java counterpart of the PHP
 * {@code config/hashtagcmsadmin.php} ({@code cmsInfo} block). Bound from the
 * {@code htcms.admin.*} properties (see {@code config/hashtagcmsadmin.properties}).
 *
 * <p>Existing {@code @Value("${htcms.admin.*}")} lookups keep working — this class
 * simply gives the same keys a typed home and adds the values that used to be
 * hardcoded in {@link AdminUiConfig} (default page, action grid config, permission
 * cache), so they are now editable as properties.
 */
@Data
@ConfigurationProperties(prefix = "htcms.admin")
public class AdminProperties {

    /** Landing controller when no module is specified (PHP: cmsInfo.defaultPage). */
    private String defaultPage = "dashboard";

    /** Admin panel title (PHP: cmsInfo.site_label). */
    private String siteLabel = "HashtagCMS - Admin";

    /** Absolute app URL for admin asset/link building (PHP: cmsInfo.app_url). Blank = context-relative. */
    private String appUrl = "";

    /** Backend resource cache-buster (PHP: cmsInfo.version). */
    private String version = "";

    /**
     * Admin theme parent folder (under {@code views/} and {@code assets/}). Rarely
     * changed — it is the {@code be} in {@code be/modern}.
     */
    private String themeBase = "be";

    /**
     * Admin theme folder name — the single knob for switching the backend theme.
     * Templates live under {@code views/<themeBase>/<themeFolder>/} and assets under
     * {@code assets/<themeBase>/<themeFolder>/}, so setting
     * {@code htcms.admin.theme-folder=classic} re-points every admin view/asset path
     * at once. It is the {@code modern} in {@code be/modern}.
     */
    private String themeFolder = "modern";

    /**
     * Admin theme id (PHP: cmsInfo.theme). Defaults to {@code <themeBase>/<themeFolder>};
     * set {@code htcms.admin.theme} explicitly only to override the derived value.
     */
    private String theme;

    /** Admin theme asset base (PHP: cmsInfo.theme_assets). Defaults to {@code assets/<themeBase>/<themeFolder>}. */
    private String themeAssets;

    /** Admin resource/view directory (PHP: cmsInfo.resource_dir). Defaults to {@code <themeBase>/<themeFolder>}. */
    private String resourceDir;

    /** Common view path for shared admin fragments. Defaults to {@code views/<themeBase>/<themeFolder>/common}. */
    private String commonViewPath;

    /** Theme id, derived from {@link #themeBase}/{@link #themeFolder} unless explicitly set. */
    public String getTheme() {
        return theme != null ? theme : themeBase + "/" + themeFolder;
    }

    /** Theme asset base, derived unless explicitly set. */
    public String getThemeAssets() {
        return themeAssets != null ? themeAssets : "assets/" + themeBase + "/" + themeFolder;
    }

    /** Resource/view directory, derived unless explicitly set. */
    public String getResourceDir() {
        return resourceDir != null ? resourceDir : themeBase + "/" + themeFolder;
    }

    /** Common view path for shared fragments, derived unless explicitly set. */
    public String getCommonViewPath() {
        return commonViewPath != null ? commonViewPath : "views/" + themeBase + "/" + themeFolder + "/common";
    }

    /** Media base path (PHP: cmsInfo.media_path). */
    private String mediaPath = "/storage/media";

    /** Show a confirm popup before delete (PHP: cmsInfo.show_delete_popup, default true). */
    private boolean showDeletePopup = true;

    /** Show the download button on listings (PHP: cmsInfo.show_download_button). */
    private boolean showDownloadButton = true;

    /** Listing page size (PHP: cmsInfo.records_per_page). */
    private long recordsPerPage = 20;

    /** Listing action column header (PHP: cmsInfo.action_field_title). */
    private Map<String, String> actionFieldTitle = Map.of("label", "Action", "key", "action");

    /** Actions performed via AJAX rather than a full navigation (PHP: cmsInfo.action_as_ajax). */
    private List<String> actionAsAjax = List.of("delete", "approve", "publish_status");

    /** Icon CSS per action (PHP: cmsInfo.action_icon_css). */
    private Map<String, String> actionIconCss = Map.of(
            "edit", "fa fa-edit",
            "delete", "fa fa-trash-o",
            "approve", "glyphicon glyphicon-ok",
            "loading", "fa-spinner fa-pulse fa-fw");

    /** Frontend module types (PHP: moved to DB; kept here for the admin UI defaults). */
    private List<String> moduleTypes = List.of(
            "Static", "Query", "Service", "Custom", "QueryService", "UrlService", "ServiceLater");

    /**
     * Which listing fields render as action links (PHP: cmsInfo.make_field_as_link).
     * The {@code publish_status} entry drives the toggle icon in the listing: the
     * tabular-view component reads {@code css_<value>} for the row's status, so the
     * classes MUST carry the FontAwesome glyph (e.g. {@code fa-circle-o} /
     * {@code fa-check-square-o}) — without the glyph class the icon renders blank.
     */
    private List<Map<String, String>> makeFieldAsLink = List.of(
            Map.of("key", "id", "action", "edit"),
            Map.of("key", "publish_status", "action", "publish",
                    "css_0", "text-warning fa fa-circle-o",
                    "css_1", "text-success fa fa-check-square-o"));

    /**
     * Verbose module-resolution/permission debug logging (PHP: cmsInfo.debug_logging).
     * Leave OFF in production. Enable via {@code htcms.admin.debug-logging=true}.
     */
    private boolean debugLogging = false;

    /** Number of pages shown in listing chart widgets (PHP: chartPages). */
    private int chartPages = 10;

    /** Allow raw JSON queries in the Query module (PHP: json_query_in_query_module). */
    private boolean jsonQueryInQueryModule = false;

    /** Browser-renderable image extensions for the media picker (PHP: imageSupportedByBrowsers). */
    private List<String> imageSupportedByBrowsers = List.of(
            "apng", "avif", "gif", "jpg", "jpeg", "jfif", "pjpeg", "pjp", "png",
            "svg", "webp", "bmp", "ico", "cur", "tif", "tiff");

    /** Media upload settings (PHP: top-level 'media' block). */
    @NestedConfigurationProperty
    private Media media = new Media();

    @Data
    public static class Media {
        /** Upload sub-directory under the storage root (PHP: media.upload_path). */
        private String uploadPath = "media";
    }

    /** Permission cache tuning (PHP: hashtagcmsadmin.php 'permissions'). */
    @NestedConfigurationProperty
    private Permissions permissions = new Permissions();

    @Data
    public static class Permissions {
        /** Module cache TTL in seconds (PHP: permissions.module_cache_ttl). */
        private long moduleCacheTtl = 60L * 60L * 24L;
        /** Cache key prefix (PHP: permissions.cache_key_prefix). */
        private String cacheKeyPrefix = "cms_permissions_";
        /** Permission cache TTL in seconds; 0 disables (PHP: permissions.cache_ttl). */
        private long cacheTtl = 0;

        public static final List<String> DEFAULT_READ_ONLY_ACTIONS = List.of("read", "download");

        /**
         * Actions a read-only module grant still allows (PHP: permissions.readonly_actions). Every other action
         * (edit, delete, publish, approve and your own permissions) is refused on a read-only grant.
         */
        private List<String> readOnlyActions = DEFAULT_READ_ONLY_ACTIONS;
    }
}
