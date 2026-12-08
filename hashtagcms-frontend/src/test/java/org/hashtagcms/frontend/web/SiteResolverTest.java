package org.hashtagcms.frontend.web;

import org.hashtagcms.api.gateway.ContentGateway;
import org.hashtagcms.api.gateway.SiteHosts;
import org.hashtagcms.api.gateway.SiteRef;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Finding the site by the request's host, in PHP's order. */
class SiteResolverTest {

    /** Sites by stored domain; only the database-mode lookups are used. */
    private static ContentGateway sites(Map<String, String> domainToContext) {
        return new ContentGateway() {
            public Optional<SiteRef> siteByContext(String c) {
                return domainToContext.containsValue(c) ? Optional.of(new SiteRef(1L, c, null)) : Optional.empty();
            }
            public int siteCount() { return domainToContext.size(); }
            public Optional<SiteRef> siteByDomain(String d) {
                return Optional.ofNullable(domainToContext.get(d)).map(c -> new SiteRef(1L, c, null));
            }
            public Optional<SiteRef> siteByHost(String host) {
                return domainToContext.entrySet().stream().filter(e -> SiteHosts.same(e.getKey(), host))
                        .findFirst().map(e -> new SiteRef(1L, e.getValue(), null));
            }
            public Optional<SiteRef> onlySite() {
                return domainToContext.size() == 1
                        ? Optional.of(new SiteRef(1L, domainToContext.values().iterator().next(), null)) : Optional.empty();
            }
            public boolean isLanguage(String s, String i) { return false; }
            public boolean isPlatform(String s, String l) { return false; }
            public List<Map<String, Object>> latestBlogs(String s, String l, String p, String c, int li, int pa) { return List.of(); }
            public Optional<Map<String, Object>> blogStory(String s, String l, String c, String r) { return Optional.empty(); }
        };
    }

    private static MockHttpServletRequest request(String host, int port) {
        MockHttpServletRequest r = new MockHttpServletRequest("GET", "/");
        r.setServerName(host);
        r.setServerPort(port);
        r.addHeader("Host", port == 80 ? host : host + ":" + port);
        return r;
    }

    @Test
    void normalizesHosts() {
        assertEquals("example.com", SiteHosts.normalize("https://www.Example.com:8443/path?x"));
        assertEquals("example.com", SiteHosts.normalize("example.com."));
        assertEquals("localhost", SiteHosts.normalize("http://localhost:8082"));
        assertEquals("[::1]", SiteHosts.normalize("http://[::1]:8080/"));
        assertEquals("", SiteHosts.normalize(null));
        assertTrue(SiteHosts.same("www.example.com", "https://example.com:443"));
        assertFalse(SiteHosts.same("shop.example.com", "example.com"));
    }

    @Test
    void exactDomainThenHostIgnoringPortAndWww() {
        var two = Map.of("https://a.test", "a", "b.test:8000", "b");
        SiteResolver r = new SiteResolver(sites(two), "", "");
        assertEquals("b", r.context(request("b.test", 8000)));
        assertEquals("b", r.context(request("www.b.test", 9999)));
        assertEquals("a", r.context(request("a.test", 8080)));
    }

    @Test
    void mapThenDefaultThenOnlySiteThenNothing() {
        var two = Map.of("https://a.test", "a", "https://b.test", "b");
        // A site's own domain wins over the map, as in PHP.
        assertEquals("a", new SiteResolver(sites(two), "a.test=b", "").context(request("a.test", 80)));
        assertEquals("b", new SiteResolver(sites(two), "www.dev.test=b", "").context(request("dev.test", 8080)));
        assertEquals("a", new SiteResolver(sites(two), "", "a").context(request("other.test", 80)));
        assertEquals("", new SiteResolver(sites(two), "", "").context(request("other.test", 80)));
        assertEquals("a", new SiteResolver(sites(Map.of("https://a.test", "a")), "", "")
                .context(request("other.test", 80)));
        // A default context that no site has (the bundle's seed context after an install) doesn't count.
        assertEquals("a", new SiteResolver(sites(Map.of("https://a.test", "a")), "other.test=gone", "stale")
                .context(request("other.test", 80)));
        assertEquals("", new SiteResolver(sites(two), "", "stale").context(request("other.test", 80)));
    }

    @Test
    void domainMapIgnoresPortAndWww() {
        assertEquals("x", SiteResolver.domainContext("www.example.com=x", "example.com"));
        assertEquals("x", SiteResolver.domainContext("example.com:8080=x, b.test=y", "www.example.com"));
        assertEquals(null, SiteResolver.domainContext("example.com=x", "shop.example.com"));
    }
}
