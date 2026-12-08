package org.hashtagcms.support.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Redis is off unless asked for: in-memory cache, Redis auto-configuration excluded. */
class RedisOptionalDefaultsTest {

    private static StandardEnvironment env(Map<String, Object> props) {
        StandardEnvironment e = new StandardEnvironment();
        e.getPropertySources().addFirst(new MapPropertySource("test", props));
        new HashtagCmsDefaultsEnvironmentPostProcessor().postProcessEnvironment(e, new SpringApplication());
        return e;
    }

    @Test
    void redisOffByDefault() {
        StandardEnvironment e = env(Map.of());
        assertThat(e.getProperty("spring.cache.type")).isEqualTo("simple");
        assertThat(e.getProperty("spring.autoconfigure.exclude"))
                .contains("org.springframework.boot.data.redis.autoconfigure.DataRedisAutoConfiguration");
    }

    @Test
    void keepsTheHostsOwnExcludesAndCacheType() {
        StandardEnvironment e = env(Map.of("spring.autoconfigure.exclude", "com.example.FooAutoConfiguration",
                "spring.cache.type", "none"));
        assertThat(e.getProperty("spring.cache.type")).isEqualTo("none");
        assertThat(e.getProperty("spring.autoconfigure.exclude"))
                .startsWith("com.example.FooAutoConfiguration,")
                .contains("DataRedisAutoConfiguration");
    }

    @Test
    void redisOnLeavesSpringBootAlone() {
        StandardEnvironment e = env(Map.of("htcms.redis.enabled", "true"));
        assertThat(e.getProperty("spring.cache.type")).isNull();
        assertThat(e.getProperty("spring.autoconfigure.exclude")).isNull();
        assertThat(env(Map.of("REDIS_ENABLED", "true")).getProperty("spring.autoconfigure.exclude")).isNull();
    }

    @Test
    void redisCallsTimeOutQuicklyUnlessTheHostSaysOtherwise() {
        StandardEnvironment e = env(Map.of("htcms.redis.enabled", "true"));
        assertThat(e.getProperty("spring.data.redis.connect-timeout")).isEqualTo("2s");
        assertThat(e.getProperty("spring.data.redis.timeout")).isEqualTo("2s");
        assertThat(e.getProperty("spring.data.redis.repositories.enabled")).isEqualTo("false");
        assertThat(env(Map.of("spring.data.redis.timeout", "500ms")).getProperty("spring.data.redis.timeout"))
                .isEqualTo("500ms");
    }
}
