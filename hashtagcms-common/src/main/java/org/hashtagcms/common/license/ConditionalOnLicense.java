package org.hashtagcms.common.license;

import org.springframework.context.annotation.Conditional;

import java.lang.annotation.*;

/**
 * Registers the annotated {@code @Bean}/{@code @Configuration} only when the
 * current license entitles the given feature slug (or a trial is active). Use for
 * feature-level gating of premium capabilities within a module.
 *
 * <pre>{@code
 * @Bean
 * @ConditionalOnLicense("sso")
 * SsoFilter ssoFilter() { ... }
 * }</pre>
 */
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Conditional(OnLicenseCondition.class)
public @interface ConditionalOnLicense {

    /** The license feature slug required (e.g. {@code sso}, {@code workflows}). */
    String value();
}
