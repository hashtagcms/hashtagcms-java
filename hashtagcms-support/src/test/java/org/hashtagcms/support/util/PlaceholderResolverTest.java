package org.hashtagcms.support.util;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.*;

class PlaceholderResolverTest {

    private PlaceholderResolver resolverWith(String... kv) {
        MockEnvironment env = new MockEnvironment();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            env.setProperty(kv[i], kv[i + 1]);
        }
        return new PlaceholderResolver(env);
    }

    @Test
    void resolvesASimpleKey() {
        PlaceholderResolver r = resolverWith("services.catalog.url", "https://catalog.example.com");
        assertEquals("https://catalog.example.com", r.resolve("{{env.services.catalog.url}}"));
    }

    @Test
    void resolvesPlaceholderEmbeddedInAUrl() {
        PlaceholderResolver r = resolverWith("services.catalog.url", "https://catalog.example.com");
        assertEquals("https://catalog.example.com/products?id=5",
                r.resolve("{{env.services.catalog.url}}/products?id=5"));
    }

    @Test
    void resolvesMultiplePlaceholders() {
        PlaceholderResolver r = resolverWith("host", "https://h", "path", "/v1");
        assertEquals("https://h/v1/x", r.resolve("{{env.host}}{{env.path}}/x"));
    }

    @Test
    void usesFallbackWhenKeyMissing() {
        PlaceholderResolver r = resolverWith();
        assertEquals("https://fallback.example.com",
                r.resolve("{{env.missing.key|https://fallback.example.com}}"));
    }

    @Test
    void prefersEnvironmentValueOverFallback() {
        PlaceholderResolver r = resolverWith("api.url", "https://real");
        assertEquals("https://real", r.resolve("{{env.api.url|https://fallback}}"));
    }

    @Test
    void leavesTokenIntactWhenMissingAndNoFallback() {
        PlaceholderResolver r = resolverWith();
        assertEquals("{{env.nope}}", r.resolve("{{env.nope}}"));
    }

    @Test
    void doesNotMatchTokensWithInnerSpaces() {
        // The syntax is strict ({{env.KEY}}) so it stays selective against other
        // {{ ... }} templating; a spaced variant is left untouched.
        PlaceholderResolver r = resolverWith("api.url", "https://real");
        assertEquals("{{ env.api.url }}", r.resolve("{{ env.api.url }}"));
    }

    @Test
    void passesThroughValuesWithoutPlaceholders() {
        PlaceholderResolver r = resolverWith("api.url", "https://real");
        assertEquals("https://static.example.com/x", r.resolve("https://static.example.com/x"));
    }

    @Test
    void nullAndEmptyAreReturnedUnchanged() {
        PlaceholderResolver r = resolverWith();
        assertNull(r.resolve(null));
        assertEquals("", r.resolve(""));
    }

    @Test
    void neverResolvesSecretsOrConnectionSettings() {
        PlaceholderResolver r = resolverWith(
                "spring.datasource.password", "db-secret",
                "spring.datasource.url", "jdbc:mysql://u:p@db/x",
                "htcms.api.internal-key", "k",
                "SPRING_DATASOURCE_PASSWORD", "db-secret",
                "payment.api-key", "k2",
                "services.catalog.url", "https://catalog");
        assertEquals("{{env.spring.datasource.password}}", r.resolve("{{env.spring.datasource.password}}"));
        assertEquals("{{env.spring.datasource.url}}", r.resolve("{{env.spring.datasource.url}}"));
        assertEquals("{{env.htcms.api.internal-key}}", r.resolve("{{env.htcms.api.internal-key}}"));
        assertEquals("{{env.SPRING_DATASOURCE_PASSWORD}}", r.resolve("{{env.SPRING_DATASOURCE_PASSWORD}}"));
        assertEquals("fb", r.resolve("{{env.payment.api-key|fb}}"));
        assertEquals("https://catalog", r.resolve("{{env.services.catalog.url}}"));
    }

    @Test
    void allowedPrefixesLimitWhichKeysResolve() {
        PlaceholderResolver r = resolverWith(
                PlaceholderResolver.ALLOWED_PREFIXES_PROPERTY, "services.",
                "services.catalog.url", "https://catalog",
                "server.port", "8080");
        assertEquals("https://catalog", r.resolve("{{env.services.catalog.url}}"));
        assertEquals("{{env.server.port}}", r.resolve("{{env.server.port}}"));
    }
}
