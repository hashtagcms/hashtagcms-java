package org.hashtagcms.common.license;

/**
 * Thrown when a license-gated module cannot be enabled (no valid license and no
 * active trial). Propagating this during context initialization aborts startup —
 * the fail-closed hard stop.
 */
public class LicenseException extends RuntimeException {

    private final String slug;
    private final String reason;

    public LicenseException(String slug, String reason, String message) {
        super(message);
        this.slug = slug;
        this.reason = reason;
    }

    public String getSlug() {
        return slug;
    }

    public String getReason() {
        return reason;
    }
}
