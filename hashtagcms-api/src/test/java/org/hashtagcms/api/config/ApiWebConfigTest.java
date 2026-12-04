package org.hashtagcms.api.config;

import org.hashtagcms.common.web.HashtagApiController;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.web.servlet.config.annotation.PathMatchConfigurer;

import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;

import static org.assertj.core.api.Assertions.assertThat;

class ApiWebConfigTest {

    @Test
    void normalizePrefixFormatsCorrectly() {
        assertThat(ApiWebConfig.normalize(null)).isEqualTo("/api");
        assertThat(ApiWebConfig.normalize("")).isEqualTo("");
        assertThat(ApiWebConfig.normalize("/")).isEqualTo("");
        assertThat(ApiWebConfig.normalize("   ")).isEqualTo("");
        assertThat(ApiWebConfig.normalize("api")).isEqualTo("/api");
        assertThat(ApiWebConfig.normalize("/api")).isEqualTo("/api");
        assertThat(ApiWebConfig.normalize("api/")).isEqualTo("/api");
        assertThat(ApiWebConfig.normalize("/api/")).isEqualTo("/api");
        assertThat(ApiWebConfig.normalize("api/hashtagcms")).isEqualTo("/api/hashtagcms");
        assertThat(ApiWebConfig.normalize("/api/hashtagcms/")).isEqualTo("/api/hashtagcms");
        assertThat(ApiWebConfig.normalize("custom/v2/api")).isEqualTo("/custom/v2/api");
    }

    @Test
    void resolvePrefixPrioritizesCmsApiPrefix() {
        MockEnvironment env = new MockEnvironment();
        env.setProperty("cms.api.prefix", "custom/api");
        env.setProperty("cms.api.route-prefix", "other/api");

        String resolved = ApiWebConfig.resolvePrefix(env, null);
        assertThat(resolved).isEqualTo("/custom/api");
    }

    @Test
    void resolvePrefixFallsBackToCmsApiRoutePrefix() {
        MockEnvironment env = new MockEnvironment();
        env.setProperty("cms.api.route-prefix", "api/v2");

        String resolved = ApiWebConfig.resolvePrefix(env, null);
        assertThat(resolved).isEqualTo("/api/v2");
    }

    @Test
    void resolvePrefixFallsBackToPhpRoutePrefix() {
        MockEnvironment env = new MockEnvironment();
        env.setProperty("hashtagcmsapi.route_prefix", "api/hashtagcms_custom");

        String resolved = ApiWebConfig.resolvePrefix(env, null);
        assertThat(resolved).isEqualTo("/api/hashtagcms_custom");
    }

    @Test
    void resolvePrefixFallsBackToPhpEnvVar() {
        MockEnvironment env = new MockEnvironment();
        env.setProperty("HASHTAGCMS_API_PREFIX", "api/env_prefix");

        String resolved = ApiWebConfig.resolvePrefix(env, null);
        assertThat(resolved).isEqualTo("/api/env_prefix");
    }

    @Test
    void resolvePrefixFallsBackToDefaultWhenEmpty() {
        MockEnvironment env = new MockEnvironment();
        String resolved = ApiWebConfig.resolvePrefix(env, null);
        assertThat(resolved).isEqualTo("/api");
    }

    @Test
    void configurePathMatchAppliesPrefixToApiControllers() {
        ApiWebConfig config = new ApiWebConfig("/custom/api");

        AtomicReference<String> capturedPrefix = new AtomicReference<>();
        AtomicReference<Predicate<Class<?>>> capturedPredicate = new AtomicReference<>();

        PathMatchConfigurer configurer = new PathMatchConfigurer() {
            @Override
            public PathMatchConfigurer addPathPrefix(String prefix, Predicate<Class<?>> predicate) {
                capturedPrefix.set(prefix);
                capturedPredicate.set(predicate);
                return this;
            }
        };

        config.configurePathMatch(configurer);

        assertThat(capturedPrefix.get()).isEqualTo("/custom/api");
        assertThat(capturedPredicate.get()).isNotNull();

        // Should match class in org.hashtagcms.api.controller
        assertThat(capturedPredicate.get().test(org.hashtagcms.api.controller.ApiCommonController.class)).isTrue();
        assertThat(capturedPredicate.get().test(org.hashtagcms.api.controller.ApiAuthController.class)).isTrue();
        assertThat(capturedPredicate.get().test(org.hashtagcms.api.controller.CacheController.class)).isTrue();
        assertThat(capturedPredicate.get().test(org.hashtagcms.api.controller.ConfigController.class)).isTrue();
        assertThat(capturedPredicate.get().test(org.hashtagcms.api.controller.LoadDataController.class)).isTrue();

        // Should match custom class with @HashtagApiController
        @HashtagApiController
        class CustomController {}
        assertThat(capturedPredicate.get().test(CustomController.class)).isTrue();

        // Should not match random non-annotated classes
        class NonApiController {}
        assertThat(capturedPredicate.get().test(NonApiController.class)).isFalse();
    }
}
