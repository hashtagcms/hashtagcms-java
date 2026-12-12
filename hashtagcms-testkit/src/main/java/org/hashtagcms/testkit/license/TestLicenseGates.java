package org.hashtagcms.testkit.license;

import org.hashtagcms.license.LicenseGate;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;

/**
 * Factory for creating test {@link LicenseGate} instances for unit and integration testing.
 */
public final class TestLicenseGates {

    private TestLicenseGates() {}

    /**
     * Creates a {@link LicenseGate} that entitles all packages and domains,
     * requires no network access (onlineCheck disabled), and is valid for 10 years.
     */
    public static LicenseGate alwaysValid() {
        TestLicenseKeys keys = new TestLicenseKeys();
        String token = keys.signWildcardKey();
        return LicenseGate.builder()
                .licenseKey(token)
                .publicKey(keys.getPublicKey())
                .onlineCheck(false)
                .failOpen(false)
                .build();
    }

    /**
     * Creates a {@link LicenseGate} entitled only to the specified packages.
     */
    public static LicenseGate forPackages(String... packages) {
        TestLicenseKeys keys = new TestLicenseKeys();
        String token = keys.signKey(Arrays.asList(packages), List.of("*"), Instant.now().plus(Duration.ofDays(3650)));
        return LicenseGate.builder()
                .licenseKey(token)
                .publicKey(keys.getPublicKey())
                .onlineCheck(false)
                .failOpen(false)
                .build();
    }

    /**
     * Creates a {@link LicenseGate} with an expired token.
     */
    public static LicenseGate expired() {
        TestLicenseKeys keys = new TestLicenseKeys();
        String token = keys.signKey(List.of("*"), List.of("*"), Instant.now().minus(Duration.ofDays(1)));
        return LicenseGate.builder()
                .licenseKey(token)
                .publicKey(keys.getPublicKey())
                .onlineCheck(false)
                .failOpen(false)
                .build();
    }

    /**
     * Creates a {@link LicenseGate} that always denies (missing license key).
     */
    public static LicenseGate denying() {
        return LicenseGate.builder()
                .licenseKey("")
                .publicKey(null)
                .onlineCheck(false)
                .failOpen(false)
                .build();
    }
}
