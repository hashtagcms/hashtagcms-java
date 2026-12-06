package org.hashtagcms.frontend.config;

import lombok.Data;
import org.hashtagcms.api.spi.FrontendDataMode;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.diagnostics.FailureAnalyzedException;

/**
 * Where the frontend gets its data ({@code htcms.frontend.data.*}).
 *
 * <ul>
 *   <li>{@code mode=database} (default), or {@code local}: in-process, from the API module's services. Needs
 *       {@code hashtagcms-api} on the classpath, so it is for the bundle.</li>
 *   <li>{@code mode=api}, or {@code remote}: over HTTP from a HashtagCMS API, with no database connection. Set
 *       {@code api-base-url} to the API's base URL, including its prefix, for example
 *       {@code https://admin.example.com/hashtag-cms/api/hashtagcms}.</li>
 * </ul>
 *
 * <p>The app refuses to start, and says why, when the mode is not one of those four values or when the mode is
 * {@code api} with no {@code api-base-url}.</p>
 */
@Data
@ConfigurationProperties(prefix = "htcms.frontend.data")
public class FrontendDataProperties implements InitializingBean {

    /** {@code database} (default), {@code local}, {@code api} or {@code remote}. */
    private String mode = "database";

    /**
     * Base URL of the HashtagCMS API, including its prefix, with no trailing slash. Required in {@code api} mode.
     * Example: {@code https://admin.example.com/hashtag-cms/api/hashtagcms}.
     */
    private String apiBaseUrl = "";

    /**
     * In {@code api} mode, how long the frontend keeps its copy of a site config (site, language, platform) before
     * asking the API again (PHP {@code external_config_cache_ttl}). {@code 0} keeps no copy.
     */
    private java.time.Duration configCacheTtl = java.time.Duration.ofMinutes(60);

    /**
     * In {@code api} mode, how long the frontend keeps its copy of a page's data before asking the API again (PHP
     * {@code external_data_cache_ttl}). {@code 0} keeps no copy. Signed-in visitors and form posts always get fresh
     * data, and {@code ?cacheDown=true} on a page URL refreshes the copy.
     */
    private java.time.Duration dataCacheTtl = java.time.Duration.ofMinutes(30);

    /**
     * The PHP API's theme asset folder (its {@code hashtagcms.info.assets_path}: {@code ASSET_URL} plus
     * {@code base_path}). Both APIs fill the asset paths in the theme's HTML; the frontend looks for the API's folder
     * (this one, the favicon's folder, then its own), turns those paths back into placeholders and serves its own copy
     * of the theme's assets.
     */
    private String apiAssetPath = "/assets/hashtagcms/fe";

    /** The parsed mode. */
    public FrontendDataMode dataMode() {
        return FrontendDataMode.of(mode);
    }

    public void setApiBaseUrl(String apiBaseUrl) {
        this.apiBaseUrl = apiBaseUrl == null ? "" : apiBaseUrl.trim().replaceAll("/+$", "");
    }

    @Override
    public void afterPropertiesSet() {
        FrontendDataMode parsed;
        try {
            parsed = dataMode();
        } catch (IllegalArgumentException e) {
            throw new FailureAnalyzedException(e.getMessage(),
                    "Set " + FrontendDataMode.PROPERTY + " to database (the default, for the bundle) or api "
                            + "(the frontend calls an API over HTTP).");
        }
        if (parsed == FrontendDataMode.API && apiBaseUrl.isBlank()) {
            throw new FailureAnalyzedException(
                    FrontendDataMode.PROPERTY + " is api, but htcms.frontend.data.api-base-url is not set.",
                    "Set htcms.frontend.data.api-base-url (env HTCMS_FRONTEND_DATA_API_BASE_URL) to the API's base URL, "
                            + "for example https://admin.example.com/hashtag-cms/api/hashtagcms, or run "
                            + "./htcms cms:setup-standalone --api-url <url>.");
        }
    }
}
