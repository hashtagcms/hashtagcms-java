package org.hashtagcms.common.web;

import org.springframework.core.annotation.AliasFor;
import org.springframework.web.bind.annotation.RestController;

import java.lang.annotation.*;

/**
 * Marks a class as a HashtagCMS <b>API</b> controller. It is a stereotype
 * ({@link RestController}) plus a marker used by the API module's path-prefix
 * configurer, so the handler receives the configured {@code htcms.api.route-prefix}
 * (default {@code /api/hashtagcms}) <em>regardless of which package it lives in</em>.
 *
 * <p>Use this in place of {@code @RestController} for API endpoints (including
 * consumer overrides in their own packages) so they still map under {@code /api/hashtagcms}.</p>
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@RestController
public @interface HashtagApiController {

    /** Optional explicit Spring bean name (e.g. an override name). */
    @AliasFor(annotation = RestController.class)
    String value() default "";
}
