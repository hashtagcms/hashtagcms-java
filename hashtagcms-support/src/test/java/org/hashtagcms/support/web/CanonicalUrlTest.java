package org.hashtagcms.support.web;

import org.hashtagcms.api.dto.AlternateLink;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The URL builder, as PHP's CanonicalUrlTest checks it. */
class CanonicalUrlTest {

    private static CanonicalUrl builder() {
        return new CanonicalUrl("https://www.example.com", "en", "web", List.of("en", "hi"), List.of("web", "android"), "home");
    }

    @Test
    void theDefaultLanguageAndPlatformAreLeftOut() {
        CanonicalUrl b = builder();
        assertThat(b.url("en", "web", "example")).isEqualTo("https://www.example.com/example");
        assertThat(b.url("en", "web", "/blog/my-post/")).isEqualTo("https://www.example.com/blog/my-post");
        assertThat(b.url("en", "web", "")).isEqualTo("https://www.example.com/");
    }

    @Test
    void anotherLanguageOrPlatformKeepsBothSegments() {
        CanonicalUrl b = builder();
        assertThat(b.url("hi", "web", "example")).isEqualTo("https://www.example.com/hi/web/example");
        assertThat(b.url("en", "android", "example")).isEqualTo("https://www.example.com/en/android/example");
        assertThat(b.url("hi", "web", "")).isEqualTo("https://www.example.com/hi/web");
    }

    @Test
    void theDefaultCategoryIsTheSiteRoot() {
        CanonicalUrl b = builder();
        assertThat(b.url("en", "web", "home")).isEqualTo("https://www.example.com/");
        assertThat(b.url("hi", "web", "home")).isEqualTo("https://www.example.com/hi/web");
        assertThat(b.url("en", "web", "home/more")).isEqualTo("https://www.example.com/home/more");
    }

    @Test
    void aCategoryNamedLikeALanguageOrPlatformKeepsThePrefix() {
        CanonicalUrl b = builder();
        assertThat(b.url("en", "web", "hi")).isEqualTo("https://www.example.com/en/web/hi");
        assertThat(b.url("en", "web", "android/apps")).isEqualTo("https://www.example.com/en/web/android/apps");
    }

    @Test
    void onlyAPageNumberAboveOneIsKept() {
        CanonicalUrl b = builder();
        assertThat(b.url("en", "web", "blog", "2")).isEqualTo("https://www.example.com/blog?page=2");
        assertThat(b.url("en", "web", "blog", "1")).isEqualTo("https://www.example.com/blog");
        assertThat(b.url("en", "web", "blog", "abc")).isEqualTo("https://www.example.com/blog");
        assertThat(b.url("en", "web", "blog", List.of("2"))).isEqualTo("https://www.example.com/blog");
    }

    @Test
    void alternatesListEachLanguageAndXDefault() {
        assertThat(builder().alternates("web", "example", null)).containsExactly(
                new AlternateLink("en", "https://www.example.com/example"),
                new AlternateLink("hi", "https://www.example.com/hi/web/example"),
                new AlternateLink("x-default", "https://www.example.com/example"));
        CanonicalUrl single = new CanonicalUrl("https://x.test", "en", "web", List.of("en"), List.of("web"), "");
        assertThat(single.alternates("web", "example", null)).isEmpty();
    }

    @Test
    void theBaseIsTheRequestHostWhenItIsTheSiteDomainOtherwiseTheDomain() {
        MockHttpServletRequest local = request("http", "localhost", 8082, "/hashtag-cms");
        assertThat(CanonicalUrl.baseFor("localhost", null, local)).isEqualTo("http://localhost:8082/hashtag-cms");
        assertThat(CanonicalUrl.baseFor("", null, local)).isEqualTo("http://localhost:8082/hashtag-cms");

        MockHttpServletRequest other = request("https", "evil.test", 443, "");
        assertThat(CanonicalUrl.baseFor("www.example.com", null, other)).isEqualTo("https://www.example.com");
        MockHttpServletRequest www = request("https", "example.com", 443, "");
        assertThat(CanonicalUrl.baseFor("www.example.com", null, www)).isEqualTo("https://example.com");

        assertThat(CanonicalUrl.baseFor("localhost", "https://cdn.example.org/site/", local)).isEqualTo("https://cdn.example.org/site");
        assertThat(CanonicalUrl.baseFor("localhost", "shop.example.org", local)).isEqualTo("http://shop.example.org");
    }

    @Test
    void theRedirectFixesOnlyThePrefixAndATrailingSlash() {
        CanonicalUrl b = builder();
        assertThat(b.redirectPath("/en/web/example", "en", "web", "example")).isEqualTo("/example");
        assertThat(b.redirectPath("/en/example", "en", null, "example")).isEqualTo("/example");
        assertThat(b.redirectPath("/web/example", null, "web", "example")).isEqualTo("/example");
        assertThat(b.redirectPath("/en/web", "en", "web", "")).isEqualTo("/");
        assertThat(b.redirectPath("/en/web/home", "en", "web", "home")).isEqualTo("/home");
        assertThat(b.redirectPath("/example/", null, null, "example")).isEqualTo("/example");
        assertThat(b.redirectPath("/hi/example", "hi", null, "example")).isEqualTo("/hi/web/example");
        assertThat(b.redirectPath("/android/example", null, "android", "example")).isEqualTo("/en/android/example");
        // Already canonical
        assertThat(b.redirectPath("/example", null, null, "example")).isNull();
        assertThat(b.redirectPath("/hi/web/example", "hi", "web", "example")).isNull();
        assertThat(b.redirectPath("/en/web/hi", "en", "web", "hi")).isNull();
        assertThat(b.redirectPath("/", null, null, "")).isNull();
    }

    private static MockHttpServletRequest request(String scheme, String host, int port, String contextPath) {
        MockHttpServletRequest r = new MockHttpServletRequest("GET", contextPath + "/example");
        r.setScheme(scheme);
        r.setServerName(host);
        r.setServerPort(port);
        r.setContextPath(contextPath);
        return r;
    }
}
