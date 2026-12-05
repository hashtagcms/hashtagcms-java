package org.hashtagcms.frontend.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Typed frontend/core configuration — the Java counterpart of the PHP
 * {@code config/hashtagcms.php} ({@code info} block). Bound from {@code htcms.frontend.*}
 * (see {@code config/hashtagcms.properties}).
 *
 * <p>Existing {@code @Value("${htcms.frontend.*}")} lookups keep working; this class gives
 * the same keys a typed home and adds the values from the PHP {@code info} block
 * (site name, media path, records-per-page, blog-per-page) as editable properties.
 */
@Data
@ConfigurationProperties(prefix = "htcms.frontend")
public class HashtagCmsProperties {

    /** Public site name (PHP: info.site_name). */
    private String siteName = "Hashtag CMS";

    /**
     * Base folder of every theme's assets (PHP: info.assets_path.base_path); a theme's own folder
     * is {@code <base>/<themes.directory>}. Which theme a page uses comes from the themes table.
     */
    private String themeAssetsBase = "assets/fe";

    /** Frontend asset cache-buster (PHP: {@code FE_RESOURCE_VERSION}), added as {@code ?v=}; blank adds nothing. */
    private String version = "";

    /** Default site context (site UUID) used when the host maps to no site. */
    private String site = "";

    /** Default platform (PHP platform context), e.g. {@code web}. */
    private String platform = "web";

    /** Default language iso code. */
    private String lang = "en";

    /** Default store id. */
    private String storeId = "1";

    /** Media base path (PHP: info.media_path). */
    private String mediaPath = "/storage/media";

    /** Listing/page size for frontend collections (PHP: info.records_per_page). */
    private long recordsPerPage = 20;

    /** Blog listing page size (PHP: blog_per_page). */
    private long blogPerPage = 10;
}
