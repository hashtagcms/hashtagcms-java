package org.hashtagcms.common.license;

import lombok.extern.slf4j.Slf4j;
import org.hashtagcms.license.LicenseGate;

import java.util.function.Supplier;

/**
 * The one place a licensed HashtagCMS add-on asks "am I licensed?".
 *
 * <p>The free CMS never calls it, and it does nothing until asked: the key, the public
 * key and the state file are only read on the first call.</p>
 *
 * <ul>
 *   <li>{@link #requireLicensed(String)}: a valid key for the slug passes; with no key at
 *       all, an active trial passes; otherwise it throws {@link LicenseException}
 *       (call it at startup to stop an unlicensed licensed add-on).</li>
 *   <li>{@link #has(String)}: the same answer without throwing.</li>
 * </ul>
 */
@Slf4j
public class LicenseEnforcer {

    private final Supplier<LicenseGate> gateSupplier;
    private final LicenseProperties props;
    private volatile LicenseGate gate;
    private volatile boolean gateLoaded;
    private volatile LicenseStateStore state;

    public LicenseEnforcer(LicenseGate gate, LicenseProperties props) {
        this(() -> gate, props);
    }

    /** Builds the gate lazily, on the first check. */
    public LicenseEnforcer(Supplier<LicenseGate> gateSupplier, LicenseProperties props) {
        this.gateSupplier = gateSupplier;
        this.props = props;
    }

    /**
     * Stops a licensed add-on that has no licence.
     *
     * @param slug the module's package slug (for example {@code data-api}, {@code workflows})
     * @throws LicenseException if not licensed and no active trial
     */
    public void requireLicensed(String slug) {
        if (isLicensed(slug)) {
            state().recordGood(slug);
            log.info("[license] '{}' verified, enabled.", slug);
            return;
        }
        if (trialActive(slug)) {
            log.warn("[license] '{}' running in TRIAL mode, {} day(s) left. "
                    + "Set htcms.license.key (HTCMS_LICENSE_KEY) before the trial ends.",
                    slug, trialDaysRemaining(slug));
            return;
        }
        LicenseGate g = gate();
        String reason = g == null ? "missing_public_key" : g.reason();
        throw new LicenseException(slug, reason,
                "HashtagCMS module '" + slug + "' is not licensed (reason: " + reason + "). "
                        + "Set a valid key in htcms.license.key / HTCMS_LICENSE_KEY.");
    }

    /** @return true if the slug is licensed or its trial is active. */
    public boolean has(String slug) {
        return isLicensed(slug) || trialActive(slug);
    }

    private boolean isLicensed(String slug) {
        LicenseGate g = gate();
        return g != null && g.licensed(slug, props.getDomain());
    }

    private boolean trialActive(String slug) {
        LicenseProperties.Trial t = props.getTrial();
        // A trial applies only with no key at all; a bad or expired key is an error.
        if (!t.isEnabled() || props.getKey() != null && !props.getKey().isBlank()) {
            return false;
        }
        return trialDaysRemaining(slug) > 0;
    }

    private long trialDaysRemaining(String slug) {
        long start = state().trialStartOrInit(slug);
        long elapsedDays = (System.currentTimeMillis() / 1000L - start) / 86_400L;
        return Math.max(0, props.getTrial().getDays() - elapsedDays);
    }

    private LicenseGate gate() {
        if (!gateLoaded) {
            synchronized (this) {
                if (!gateLoaded) {
                    gate = gateSupplier.get();
                    gateLoaded = true;
                }
            }
        }
        return gate;
    }

    private LicenseStateStore state() {
        LicenseStateStore s = state;
        if (s == null) {
            synchronized (this) {
                if (state == null) {
                    state = new LicenseStateStore(props.getCacheDir());
                }
                s = state;
            }
        }
        return s;
    }
}
