package org.hashtagcms.common.license;

import org.hashtagcms.license.LicenseGate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Licence check for licensed add-ons: fails closed without a licence, trial on-ramp with no
 * key, and stays asleep (no beans, no file, no key read) for the free CMS.
 */
class LicenseEnforcerTest {

    /** A gate with no key and no public key always denies (missing_license_key). */
    private LicenseGate denyingGate() {
        return LicenseGate.builder().licenseKey("").publicKey(null).onlineCheck(false).build();
    }

    private LicenseProperties props(Path dir, boolean trialEnabled, int trialDays) {
        LicenseProperties p = new LicenseProperties();
        p.setKey("");
        p.setCacheDir(dir.toString());
        p.getTrial().setEnabled(trialEnabled);
        p.getTrial().setDays(trialDays);
        return p;
    }

    @Test
    void failsClosedWhenUnlicensedAndTrialDisabled(@TempDir Path dir) {
        LicenseEnforcer enforcer = new LicenseEnforcer(denyingGate(), props(dir, false, 0));

        LicenseException ex = assertThrows(LicenseException.class, () -> enforcer.requireLicensed("data-api"));
        assertEquals("data-api", ex.getSlug());
        assertFalse(enforcer.has("data-api"), "unlicensed + no trial must not be entitled");
    }

    @Test
    void allowsWithinTrialWindow(@TempDir Path dir) {
        LicenseEnforcer enforcer = new LicenseEnforcer(denyingGate(), props(dir, true, 14));

        assertDoesNotThrow(() -> enforcer.requireLicensed("data-api"));
        assertTrue(enforcer.has("data-api"), "an active trial must be entitled");
    }

    @Test
    void failsClosedWhenTrialExpired(@TempDir Path dir) {
        LicenseEnforcer enforcer = new LicenseEnforcer(denyingGate(), props(dir, true, 0));

        assertThrows(LicenseException.class, () -> enforcer.requireLicensed("workflows"));
    }

    @Test
    void aBadKeyIsNotATrial(@TempDir Path dir) {
        LicenseProperties p = props(dir, true, 14);
        p.setKey("not-a-jwt");
        LicenseEnforcer enforcer = new LicenseEnforcer(denyingGate(), p);

        assertThrows(LicenseException.class, () -> enforcer.requireLicensed("data-api"));
    }

    @Test
    void eachLicensedAddOnGetsItsOwnTrial(@TempDir Path dir) throws Exception {
        LicenseEnforcer enforcer = new LicenseEnforcer(denyingGate(), props(dir, true, 14));
        assertTrue(enforcer.has("data-api"));
        assertTrue(enforcer.has("workflows"));

        String state = Files.readString(dir.resolve("license.state"));
        assertTrue(state.contains("trial.start.data-api="), state);
        assertTrue(state.contains("trial.start.workflows="), state);
    }

    @Test
    void doesNothingUntilAnAddOnAsks(@TempDir Path dir) {
        AtomicInteger gateBuilds = new AtomicInteger();
        new LicenseEnforcer(() -> {
            gateBuilds.incrementAndGet();
            return denyingGate();
        }, props(dir.resolve("state"), true, 14));

        assertEquals(0, gateBuilds.get(), "no key is read before a licensed add-on asks");
        assertFalse(Files.exists(dir.resolve("state")), "no state file before a licensed add-on asks");
    }

    @Test
    void noLicenceBeansWithoutTheLicenceLibrary() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(LicenseAutoConfiguration.class))
                .withClassLoader(new FilteredClassLoader("org.hashtagcms.license"))
                .run(ctx -> assertThat(ctx).doesNotHaveBean(LicenseEnforcer.class));
    }

    @Test
    void enforcerIsReadyWhenAnAddOnBringsTheLibrary(@TempDir Path dir) {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(LicenseAutoConfiguration.class))
                .withPropertyValues("htcms.license.cache-dir=" + dir, "htcms.license.online-check=false",
                        "htcms.license.trial.enabled=false")
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(LicenseEnforcer.class);
                    assertFalse(ctx.getBean(LicenseEnforcer.class).has("data-api"));
                });
    }
}
