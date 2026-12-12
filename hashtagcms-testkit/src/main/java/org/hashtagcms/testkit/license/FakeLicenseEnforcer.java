package org.hashtagcms.testkit.license;

import org.hashtagcms.common.license.LicenseEnforcer;
import org.hashtagcms.common.license.LicenseException;
import org.hashtagcms.common.license.LicenseProperties;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Test fake for {@link LicenseEnforcer} allowing fine-grained control of
 * license verification during unit and integration tests.
 *
 * <p>By default, all product modules and features are treated as licensed.
 * Specific slugs can be denied to test fail-closed error handling.</p>
 */
public class FakeLicenseEnforcer extends LicenseEnforcer {

    private final Set<String> deniedSlugs = ConcurrentHashMap.newKeySet();
    private final Map<String, String> denialReasons = new ConcurrentHashMap<>();
    private final List<String> recordedRequiredChecks = new CopyOnWriteArrayList<>();
    private final List<String> recordedHasChecks = new CopyOnWriteArrayList<>();

    public FakeLicenseEnforcer() {
        super(TestLicenseGates.alwaysValid(), new LicenseProperties());
    }

    /**
     * Configure this enforcer to deny a specific product or feature slug.
     */
    public FakeLicenseEnforcer deny(String slug, String reason) {
        deniedSlugs.add(slug);
        denialReasons.put(slug, reason);
        return this;
    }

    /**
     * Configure this enforcer to allow a specific product or feature slug.
     */
    public FakeLicenseEnforcer allow(String slug) {
        deniedSlugs.remove(slug);
        denialReasons.remove(slug);
        return this;
    }

    @Override
    public void requireLicensed(String slug) {
        recordedRequiredChecks.add(slug);
        if (deniedSlugs.contains(slug)) {
            String reason = denialReasons.getOrDefault(slug, "denied_by_test");
            throw new LicenseException(slug, reason,
                    "Test license rejection for slug '" + slug + "' (reason: " + reason + ")");
        }
    }

    @Override
    public boolean has(String slug) {
        recordedHasChecks.add(slug);
        return !deniedSlugs.contains(slug);
    }

    public List<String> getRecordedRequiredChecks() {
        return Collections.unmodifiableList(recordedRequiredChecks);
    }

    public List<String> getRecordedHasChecks() {
        return Collections.unmodifiableList(recordedHasChecks);
    }

    public void reset() {
        deniedSlugs.clear();
        denialReasons.clear();
        recordedRequiredChecks.clear();
        recordedHasChecks.clear();
    }
}
