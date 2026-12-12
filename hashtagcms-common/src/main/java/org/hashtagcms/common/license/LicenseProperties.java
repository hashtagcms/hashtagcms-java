package org.hashtagcms.common.license;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.NestedConfigurationProperty;

/**
 * Settings for the licence check of licensed HashtagCMS add-ons. Prefix {@code htcms.license}.
 *
 * <p>The free CMS never reads these: nothing is checked until a licensed add-on asks
 * {@link LicenseEnforcer} for its slug. A normal install needs none of them.</p>
 */
@Data
@ConfigurationProperties(prefix = "htcms.license")
public class LicenseProperties {

    /** The RS256 licence key (JWT). Env: {@code HTCMS_LICENSE_KEY}. */
    private String key = "";

    /** Where the licence server's RSA public key (PEM) is. Bundled in hashtagcms-common. */
    private String publicKeyLocation = "classpath:/license/public.key";

    /** Licence server base URL, used for the online revocation check. */
    private String host = "https://hashtagcms.org";

    /** Path of the validate endpoint on the licence server. */
    private String validatePath = "/api/hashtagcms/public/license/validate";

    /** Whether to run the online revocation check at all. */
    private boolean onlineCheck = true;

    /**
     * When the licence server can't be reached, let a genuine, signed, unexpired key
     * keep working. Signature, expiry, package and domain are always checked offline.
     */
    private boolean failOpen = true;

    /** HTTP timeout (seconds) for the online revocation check. */
    private int httpTimeoutSeconds = 4;

    /** How long (hours) an online revocation answer is cached in memory. */
    private int cacheTtlHours = 24;

    /** Domain the key must allow. Blank = not checked (keep blank on localhost). */
    private String domain = "";

    /** Folder for the small, checksummed licence state file (trial start, last good check). */
    private String cacheDir = "${user.home}/.hashtagcms";

    @NestedConfigurationProperty
    private Trial trial = new Trial();

    @Data
    public static class Trial {
        /** Let a licensed add-on run without a key for a while. Applies only when no key is set. */
        private boolean enabled = true;
        /** Trial length in days, counted per licensed add-on from the first time it starts. */
        private int days = 14;
    }
}
