package org.hashtagcms.support.web;

import org.hashtagcms.api.dto.SitemapData;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** sitemap.xml lists the canonical URLs, with hreflang alternates when a page has more than one language. */
class SitemapXmlTest {

    private static SitemapData data(List<String> langs, SitemapData.Url... urls) {
        return SitemapData.builder().domain("www.example.com").defaultLang("en").defaultPlatform("web").defaultCategory("home")
                .langs(langs).platforms(List.of("web", "android")).urls(List.of(urls)).build();
    }

    private static MockHttpServletRequest request() {
        MockHttpServletRequest r = new MockHttpServletRequest("GET", "/sitemap.xml");
        r.setScheme("https");
        r.setServerName("www.example.com");
        r.setServerPort(443);
        return r;
    }

    @Test
    void oneLanguageGivesPlainEntries() {
        String xml = SitemapXml.render(data(List.of("en"),
                new SitemapData.Url("web", "", List.of("en"), "2026-12-01"),
                new SitemapData.Url("web", "blog/a&b", List.of("en"), null)), request(), true);
        assertThat(xml).startsWith("<?xml version=\"1.0\" encoding=\"UTF-8\"?>")
                .contains("<loc>https://www.example.com/</loc>\n    <lastmod>2026-12-01</lastmod>")
                .contains("<loc>https://www.example.com/blog/a&amp;b</loc>")
                .doesNotContain("xhtml:link rel");
    }

    @Test
    void eachLanguageGetsItsOwnEntryWithAlternates() {
        String xml = SitemapXml.render(data(List.of("en", "hi"),
                new SitemapData.Url("web", "example", List.of("en", "hi"), null),
                new SitemapData.Url("android", "example", List.of("en"), null)), request(), true);
        assertThat(xml).contains("<loc>https://www.example.com/example</loc>")
                .contains("<loc>https://www.example.com/hi/web/example</loc>")
                .contains("<xhtml:link rel=\"alternate\" hreflang=\"hi\" href=\"https://www.example.com/hi/web/example\"/>")
                .contains("<xhtml:link rel=\"alternate\" hreflang=\"x-default\" href=\"https://www.example.com/example\"/>")
                .contains("<loc>https://www.example.com/en/android/example</loc>");
        assertThat(SitemapXml.render(data(List.of("en", "hi"),
                new SitemapData.Url("web", "example", List.of("en", "hi"), null)), request(), false)).doesNotContain("xhtml:link rel");
    }

    @Test
    void canonicalBaseWins() {
        SitemapData d = data(List.of("en"), new SitemapData.Url("web", "example", List.of("en"), null));
        d.setCanonicalBase("https://cdn.example.org");
        assertThat(SitemapXml.render(d, request(), true)).contains("<loc>https://cdn.example.org/example</loc>");
    }
}
