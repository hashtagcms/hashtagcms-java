package org.hashtagcms.common.license;

import org.hashtagcms.license.LicenseGate;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.core.io.ResourceLoader;

/**
 * Wires {@link LicenseEnforcer} for licensed HashtagCMS add-ons.
 *
 * <p>Active only when {@code org.hashtagcms:license-client-jvm} is on the classpath, which
 * happens when a licensed add-on (for example a Data API module) is added: it brings that
 * library. A normal install doesn't have it, so this does nothing. Even when active, the
 * free CMS is never checked: only a licensed add-on that calls the enforcer is.</p>
 */
@AutoConfiguration
@ConditionalOnClass(name = "org.hashtagcms.license.LicenseGate")
@EnableConfigurationProperties(LicenseProperties.class)
public class LicenseAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public LicenseEnforcer licenseEnforcer(LicenseProperties props, ResourceLoader resourceLoader,
                                           org.springframework.beans.factory.ObjectProvider<LicenseGate> customGate) {
        return new LicenseEnforcer(() -> {
            LicenseGate g = customGate.getIfAvailable();
            return g != null ? g : LicenseGates.build(props, resourceLoader, true);
        }, props);
    }
}
