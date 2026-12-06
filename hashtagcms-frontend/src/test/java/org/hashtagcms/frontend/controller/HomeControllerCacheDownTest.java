package org.hashtagcms.frontend.controller;

import org.hashtagcms.frontend.security.CurrentVisitor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThat;

/** A page is fetched fresh only for staff, and PHP's ?clear_cache / ?clearCache ask for it too. */
class HomeControllerCacheDownTest {

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static MockHttpServletRequest with(String name, String value) {
        MockHttpServletRequest r = new MockHttpServletRequest("GET", "/");
        if (name != null) r.setParameter(name, value);
        return r;
    }

    @Test
    void theThreeSpellingsAskForAFreshPage() {
        assertThat(HomeController.wantsCacheDown(with("cacheDown", "true"))).isTrue();
        assertThat(HomeController.wantsCacheDown(with("clear_cache", ""))).isTrue();
        assertThat(HomeController.wantsCacheDown(with("clearCache", "1"))).isTrue();
        assertThat(HomeController.wantsCacheDown(with("cacheDown", "false"))).isFalse();
        assertThat(HomeController.wantsCacheDown(with(null, null))).isFalse();
    }

    @Test
    void aGuestIsNotStaffSoCannotFlushThePage() {
        assertThat(CurrentVisitor.isStaff()).isFalse();
        SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken(
                "k", "anonymousUser", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));
        assertThat(CurrentVisitor.isStaff()).isFalse();
    }
}
