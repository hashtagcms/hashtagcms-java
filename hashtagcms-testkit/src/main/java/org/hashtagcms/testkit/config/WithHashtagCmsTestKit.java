package org.hashtagcms.testkit.config;

import org.springframework.context.annotation.Import;

import java.lang.annotation.*;

/**
 * Meta-annotation for integration tests to import the full HashtagCMS TestKit
 * infrastructure (in-memory data provider).
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Import(TestProviderConfiguration.class)
public @interface WithHashtagCmsTestKit {
}
