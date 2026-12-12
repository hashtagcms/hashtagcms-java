package org.hashtagcms.testkit.config;

import org.hashtagcms.common.license.LicenseAutoConfiguration;
import org.hashtagcms.common.license.LicenseEnforcer;
import org.hashtagcms.testkit.license.FakeLicenseEnforcer;
import org.hashtagcms.testkit.license.TestLicenseGates;
import org.hashtagcms.license.LicenseGate;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

/**
 * Test auto-configuration that runs before {@link LicenseAutoConfiguration} and
 * registers a permissive licence enforcer, so a licensed add-on's tests need no real key.
 * Active only when the licence library is on the test classpath (a licensed add-on's
 * tests); turn it off with {@code htcms.license.testkit.enabled=false}.
 */
@AutoConfiguration(before = LicenseAutoConfiguration.class)
@ConditionalOnClass(name = "org.hashtagcms.license.LicenseGate")
@ConditionalOnProperty(name = "htcms.license.testkit.enabled", havingValue = "true", matchIfMissing = true)
public class TestLicenseAutoConfiguration {

    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE)
    @ConditionalOnMissingBean(LicenseGate.class)
    public LicenseGate testLicenseGate() {
        return TestLicenseGates.alwaysValid();
    }

    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE)
    @ConditionalOnMissingBean(LicenseEnforcer.class)
    public LicenseEnforcer testLicenseEnforcer() {
        return new FakeLicenseEnforcer();
    }
}
