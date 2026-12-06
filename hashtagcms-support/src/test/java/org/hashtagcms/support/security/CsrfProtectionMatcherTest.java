package org.hashtagcms.support.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class CsrfProtectionMatcherTest {

    private final CsrfProtectionMatcher matcher = new CsrfProtectionMatcher("/admin", "/api/hashtagcms");

    private static MockHttpServletRequest req(String method, String uri) {
        MockHttpServletRequest r = new MockHttpServletRequest(method, uri);
        r.setContextPath("/hashtag-cms");
        r.setRequestURI("/hashtag-cms" + uri);
        return r;
    }

    @Test
    void stateChangingAdminGetsNeedAToken() {
        assertThat(matcher.matches(req("GET", "/admin/page/destroy/12"))).isTrue();
        assertThat(matcher.matches(req("GET", "/admin/page/destroy"))).isTrue();
        assertThat(matcher.matches(req("GET", "/admin/category/publish/3/1"))).isTrue();
        assertThat(matcher.matches(req("GET", "/admin/ajax/setSiteId/2"))).isTrue();
        assertThat(matcher.matches(req("GET", "/admin/ajax/setLanguage/2"))).isTrue();
        assertThat(matcher.matches(req("GET", "/admin/page/destroy;x=1/12"))).isTrue();
    }

    @Test
    void readOnlyGetsDoNot() {
        assertThat(matcher.matches(req("GET", "/admin/page"))).isFalse();
        assertThat(matcher.matches(req("GET", "/admin/page/edit/12"))).isFalse();
        assertThat(matcher.matches(req("GET", "/admin/publisher/edit/1"))).isFalse();
        assertThat(matcher.matches(req("GET", "/blog/destroy"))).isFalse();
        assertThat(matcher.matches(req("GET", "/api/hashtagcms/private/cache/v1/keys"))).isFalse();
    }

    @Test
    void cacheClearingNeedsATokenUnlessBearerAuthenticated() {
        assertThat(matcher.matches(req("GET", "/api/hashtagcms/private/cache/v1/clear-all"))).isTrue();
        assertThat(matcher.matches(req("GET", "/api/hashtagcms/private/cache/v1/clear-key"))).isTrue();
        MockHttpServletRequest bearer = req("GET", "/api/hashtagcms/private/cache/v1/clear-all");
        bearer.addHeader("Authorization", "Bearer 1|abc");
        assertThat(matcher.matches(bearer)).isFalse();
    }

    @Test
    void unsafeMethodsNeedATokenExceptApiAndInstaller() {
        assertThat(matcher.matches(req("POST", "/admin/page/save"))).isTrue();
        assertThat(matcher.matches(req("POST", "/login"))).isTrue();
        assertThat(matcher.matches(req("DELETE", "/admin/page/destroy/1"))).isTrue();
        assertThat(matcher.matches(req("POST", "/api/hashtagcms/public/user/v1/login"))).isFalse();
        assertThat(matcher.matches(req("POST", "/install/save"))).isFalse();
    }

    @Test
    void theFrontendCacheClearUsesTheInternalKeyNotACsrfToken() {
        assertThat(matcher.matches(req("POST", "/cms/cache/clear"))).isFalse();
        assertThat(matcher.matches(req("POST", "/cms/cache/clear/x"))).isTrue();
        assertThat(matcher.matches(req("POST", "/contact"))).isTrue();
    }
}
