package org.hashtagcms.common.web;

import org.springframework.core.annotation.AliasFor;
import org.springframework.stereotype.Controller;

import java.lang.annotation.*;

/**
 * Marks a class as a HashtagCMS <b>admin</b> controller. It is a stereotype
 * ({@link Controller}) plus a marker used by the admin module's path-prefix
 * configurer, so the handler receives the configured {@code htcms.admin.prefix}
 * (default {@code /admin}) <em>regardless of which package it lives in</em>.
 *
 * <p>Consumers overriding an admin controller in their own package should annotate
 * it with this (and give the bean the documented override name) so it still maps
 * under {@code /admin}. Use {@code @HashtagAdminController} in place of
 * {@code @Controller}; add {@code @ResponseBody} or use {@code @RestController}
 * plus this marker if you need JSON responses.</p>
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Inherited
@Controller
public @interface HashtagAdminController {

    /** Optional explicit Spring bean name (e.g. the override name like {@code countryController}). */
    @AliasFor(annotation = Controller.class)
    String value() default "";
}
