package org.hashtagcms.core.event;

/**
 * Published once the CMS is in the database: schema migrated and the core data seeded (site 1, the core admin
 * modules, permissions and roles). The Java counterpart of PHP's {@code HashtagCms\Events\HashtagCmsInstalled}.
 *
 * <p>Add-ons listen for it to add their admin modules, permissions and other rows that need the seeded data:</p>
 *
 * <pre>
 * &#64;EventListener
 * public void onInstalled(HashtagCmsInstalledEvent event) {
 *     // upsert by a natural key, e.g. INSERT ... WHERE NOT EXISTS (SELECT 1 FROM cms_modules WHERE controller_name = 'invoice')
 * }
 * </pre>
 *
 * <p>Published by {@code cms:install}, by the web installer after its seed step, and by
 * {@code cms:packages-register} for an add-on added to a site that is already installed. It can be published more
 * than once, so listeners must be idempotent. A listener that throws makes that step report a failure.</p>
 *
 * @param source where it was published: {@link #CONSOLE}, {@link #BROWSER} or {@link #PACKAGES_REGISTER}
 */
public record HashtagCmsInstalledEvent(String source) {

    public static final String CONSOLE = "console";
    public static final String BROWSER = "browser";
    public static final String PACKAGES_REGISTER = "packages-register";
}
