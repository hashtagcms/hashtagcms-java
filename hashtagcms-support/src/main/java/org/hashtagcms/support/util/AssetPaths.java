package org.hashtagcms.support.util;

/**
 * Theme asset placeholders and media URLs, shared by the API (which fills the placeholders in the theme and category
 * HTML it sends, as PHP's {@code LayoutManager::parseStringForPath} does) and the frontend.
 *
 * <p>The placeholders are PHP's: {@code %{resource_path}%} is the theme's asset folder, {@code %{css_path}%},
 * {@code %{js_path}%} and {@code %{image_path}%} its {@code css}, {@code js} and {@code img} folders
 * ({@code %{img_path}%} is an alias), and {@code %{version}%} the frontend asset version.</p>
 */
public final class AssetPaths {

    private AssetPaths() {
    }

    /**
     * The folder that holds the themes' assets, like PHP's {@code assets_path.base_url} plus {@code base_path}: the
     * asset base URL (a CDN) when one is set, else the context path, then {@code themeAssetsBase}.
     *
     * @param assetsBaseUrl   {@code htcms.frontend.assets-base-url}, or blank
     * @param contextPath     {@code server.servlet.context-path}, or blank
     * @param themeAssetsBase {@code htcms.frontend.theme-assets-base}, for example {@code assets/fe}
     */
    public static String themesBase(String assetsBaseUrl, String contextPath, String themeAssetsBase) {
        String folder = trimSlashes(themeAssetsBase);
        String root = assetsBaseUrl != null && !assetsBaseUrl.isBlank()
                ? assetsBaseUrl.trim().replaceAll("/+$", "")
                : (contextPath == null ? "" : contextPath.trim().replaceAll("/+$", ""));
        return folder.isEmpty() ? root : root + "/" + folder;
    }

    /**
     * Fills the placeholders. With no version, a {@code ?v=%{version}%} (or {@code &v=}, {@code version=}) query is
     * dropped whole, so URLs stay clean.
     *
     * @param assetBase the theme's asset folder, for example {@code /hashtag-cms/assets/fe/modern}
     */
    public static String fill(String html, String assetBase, String version) {
        if (html == null || html.isEmpty()) return html;
        String v = version == null ? "" : version.trim();
        if (v.isEmpty()) {
            html = html.replaceAll("[?&](?:v|version)=%\\{version\\}%", "");
        }
        return html
                .replace("%{resource_path}%", assetBase)
                .replace("%{css_path}%", assetBase + "/css")
                .replace("%{js_path}%", assetBase + "/js")
                .replace("%{image_path}%", assetBase + "/img")
                .replace("%{img_path}%", assetBase + "/img")
                .replace("%{version}%", v);
    }

    /** The reverse of {@link #fill} for the paths: the theme's asset folder back to the placeholders. */
    public static String unfill(String html, String assetBase) {
        if (html == null || html.isEmpty() || assetBase == null || assetBase.isEmpty()) return html;
        return html.replace(assetBase + "/css", "%{css_path}%")
                .replace(assetBase + "/js", "%{js_path}%")
                .replace(assetBase + "/img", "%{image_path}%")
                .replace(assetBase, "%{resource_path}%");
    }

    /**
     * A media file's URL (PHP {@code htcms_get_media}): an absolute URL as it is, an upload path under the context
     * path, else the file under {@code mediaPath} (which may itself be an absolute URL, for files kept in a bucket).
     */
    public static String media(String file, String contextPath, String mediaPath) {
        if (file == null || file.isBlank()) return "";
        String ctx = contextPath == null ? "" : contextPath;
        if (file.startsWith("http://") || file.startsWith("https://") || file.startsWith("//")) {
            return file;
        }
        if (file.startsWith("/uploads/") || file.startsWith("/media/") || file.startsWith("/storage/media/")) {
            return ctx + file;
        }
        if (file.startsWith("uploads/") || file.startsWith("storage/media/")) {
            return ctx + "/" + file;
        }
        String f = file.startsWith("/") ? file.substring(1) : file;
        String mp = mediaPath == null ? "/storage/media" : mediaPath;
        String base = mp.endsWith("/") ? mp.substring(0, mp.length() - 1) : mp;
        if (base.startsWith("http://") || base.startsWith("https://") || base.startsWith("//")) {
            return base + "/" + f;
        }
        return ctx + (base.startsWith("/") ? base : "/" + base) + "/" + f;
    }

    private static String trimSlashes(String s) {
        return s == null ? "" : s.trim().replaceAll("^/+", "").replaceAll("/+$", "");
    }
}
