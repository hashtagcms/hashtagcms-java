package org.hashtagcms.api.config;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

/**
 * On the API module's HTTP controllers: they are made only while {@code htcms.api.routes.enabled} is {@code true}
 * (the default). With {@code false} no {@code /api/hashtagcms/**} route answers (the private cache API included),
 * while the module's services, repositories and the in-process load-data provider and gateways a bundled frontend
 * uses stay available, for an app that renders pages from the database but publishes no headless API.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@ConditionalOnProperty(name = ConditionalOnApiRoutes.PROPERTY, havingValue = "true", matchIfMissing = true)
public @interface ConditionalOnApiRoutes {

    /** The switch: {@code false} turns every API route off. */
    String PROPERTY = "htcms.api.routes.enabled";
}
