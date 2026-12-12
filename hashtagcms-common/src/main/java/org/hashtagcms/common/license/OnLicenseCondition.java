package org.hashtagcms.common.license;

import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.util.ClassUtils;

import java.util.Map;

/**
 * Backs {@link ConditionalOnLicense}. Runs while beans are being registered (before the
 * {@link LicenseEnforcer} bean exists), so it reads {@code htcms.license.*} itself.
 * Without the licence library on the classpath it never matches.
 */
public class OnLicenseCondition implements Condition {

    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        Map<String, Object> attrs = metadata.getAnnotationAttributes(ConditionalOnLicense.class.getName());
        if (attrs == null || !ClassUtils.isPresent("org.hashtagcms.license.LicenseGate", context.getClassLoader())) {
            return false;
        }
        String slug = String.valueOf(attrs.get("value"));
        LicenseProperties props = Binder.get(context.getEnvironment())
                .bind("htcms.license", LicenseProperties.class)
                .orElseGet(LicenseProperties::new);
        return new LicenseEnforcer(LicenseGates.build(props, context.getResourceLoader(), false), props).has(slug);
    }
}
