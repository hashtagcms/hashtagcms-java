package org.hashtagcms.support.web;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SafeRedirectsTest {

    @Test
    void acceptsAppRelativePaths() {
        assertThat(SafeRedirects.isSafeRelative("/")).isTrue();
        assertThat(SafeRedirects.isSafeRelative("/en/web/blog?page=2#top")).isTrue();
        assertThat(SafeRedirects.isSafeRelative("/hashtag-cms/admin/dashboard")).isTrue();
    }

    @Test
    void rejectsOffSiteTargets() {
        assertThat(SafeRedirects.isSafeRelative(null)).isFalse();
        assertThat(SafeRedirects.isSafeRelative("")).isFalse();
        assertThat(SafeRedirects.isSafeRelative("https://evil.example")).isFalse();
        assertThat(SafeRedirects.isSafeRelative("//evil.example")).isFalse();
        assertThat(SafeRedirects.isSafeRelative("/\\evil.example")).isFalse();
        assertThat(SafeRedirects.isSafeRelative("/a\\b")).isFalse();
        assertThat(SafeRedirects.isSafeRelative("/\tevil")).isFalse();
        assertThat(SafeRedirects.isSafeRelative("javascript:alert(1)")).isFalse();
        assertThat(SafeRedirects.isSafeRelative("evil.example")).isFalse();
    }

    @Test
    void recognisesTheLoginPage() {
        assertThat(SafeRedirects.isLoginPage("/login")).isTrue();
        assertThat(SafeRedirects.isLoginPage("/login/")).isTrue();
        assertThat(SafeRedirects.isLoginPage("/login?redirect=/login")).isTrue();
        assertThat(SafeRedirects.isLoginPage("/en/web/login#x")).isTrue();
        assertThat(SafeRedirects.isLoginPage("/blog/how-to-login")).isFalse();
        assertThat(SafeRedirects.isLoginPage("/profile")).isFalse();
        assertThat(SafeRedirects.isLoginPage(null)).isFalse();
    }
}
