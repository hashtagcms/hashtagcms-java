package org.hashtagcms.frontend.config;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

/**
 * On the frontend's controllers other than the page renderer: they are made only while
 * {@code htcms.frontend.public-routes.enabled} is {@code true} (the default). With {@code false} the frontend draws
 * pages and nothing else: no sign-up ({@code POST /register}), profile, password reset, contact, newsletter and
 * comment forms, analytics/KPI publish, blog list and story pages, {@code /sitemap.xml}, {@code /health} or the
 * remote cache-clear route. The services and gateways behind them stay available in-process, for an app that keeps
 * its own versions of these pages.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@ConditionalOnProperty(name = ConditionalOnFrontendPublicRoutes.PROPERTY, havingValue = "true", matchIfMissing = true)
public @interface ConditionalOnFrontendPublicRoutes {

    /** The switch: {@code false} turns the frontend's extra routes off. */
    String PROPERTY = "htcms.frontend.public-routes.enabled";
}
