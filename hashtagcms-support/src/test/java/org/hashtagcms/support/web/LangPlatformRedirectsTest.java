package org.hashtagcms.support.web;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies the lang/platform redirect prefixing: when the request carried a
 * {@code /[lang]/[platform]} prefix (recorded by {@code LangPlatformResolveFilter}),
 * server-issued redirects keep it; otherwise they are returned unchanged.
 */
class LangPlatformRedirectsTest {

    private MockHttpServletRequest withPrefix(String lang, String platform) {
        MockHttpServletRequest req = new MockHttpServletRequest();
        if (lang != null) {
            req.setAttribute(LangPlatformRedirects.ATTR_FOUND_LANG, Boolean.TRUE);
            req.setAttribute(LangPlatformRedirects.ATTR_LANG, lang);
        }
        if (platform != null) {
            req.setAttribute(LangPlatformRedirects.ATTR_FOUND_PLATFORM, Boolean.TRUE);
            req.setAttribute(LangPlatformRedirects.ATTR_PLATFORM, platform);
        }
        return req;
    }

    @Test
    void noPrefixLeavesPathsUnchanged() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        assertThat(LangPlatformRedirects.prefix(req)).isEmpty();
        assertThat(LangPlatformRedirects.apply(req, "/login")).isEqualTo("/login");
        assertThat(LangPlatformRedirects.apply(req, "/")).isEqualTo("/");
        assertThat(LangPlatformRedirects.apply(req, "/password/reset?x=1")).isEqualTo("/password/reset?x=1");
    }

    @Test
    void langAndPlatformAreKept() {
        MockHttpServletRequest req = withPrefix("hi", "web");
        assertThat(LangPlatformRedirects.prefix(req)).isEqualTo("hi/web");
        assertThat(LangPlatformRedirects.apply(req, "/login")).isEqualTo("/hi/web/login");
        assertThat(LangPlatformRedirects.apply(req, "/")).isEqualTo("/hi/web/");
        // query strings are preserved after the prefixed path
        assertThat(LangPlatformRedirects.apply(req, "/register?error_code=1"))
                .isEqualTo("/hi/web/register?error_code=1");
    }

    @Test
    void onlyTheSegmentsActuallyPresentAreUsed() {
        assertThat(LangPlatformRedirects.prefix(withPrefix("hi", null))).isEqualTo("hi");
        assertThat(LangPlatformRedirects.apply(withPrefix("hi", null), "/login")).isEqualTo("/hi/login");
        assertThat(LangPlatformRedirects.prefix(withPrefix(null, "web"))).isEqualTo("web");
        assertThat(LangPlatformRedirects.apply(withPrefix(null, "web"), "/login")).isEqualTo("/web/login");
    }

    @Test
    void nullRequestAndBlankPathAreHandled() {
        assertThat(LangPlatformRedirects.prefix(null)).isEmpty();
        assertThat(LangPlatformRedirects.apply(withPrefix("hi", "web"), "")).isEqualTo("/hi/web/");
        assertThat(LangPlatformRedirects.apply(withPrefix("hi", "web"), null)).isEqualTo("/hi/web/");
    }
}
