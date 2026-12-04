package hashtag.cms.api.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import hashtag.cms.api.dto.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class LoginRequiredGuardTest {

    private final ObjectMapper om = new ObjectMapper();

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static ContentResponse response(boolean loginRequired) {
        ModuleData hookModule = ModuleData.builder().alias("story").data(List.of(Map.of("title", "members only"))).build();
        ModuleData themeModule = ModuleData.builder().alias("side").data(Map.of("x", 1)).queryData(List.of(Map.of("q", 1))).build();
        HookDataWithModule hook = HookDataWithModule.builder().alias("body").modules(List.of(hookModule)).build();
        ThemeData theme = new ThemeData();
        theme.setHooks(List.of(hook));
        theme.setModules(List.of(themeModule));
        MetaData meta = new MetaData();
        meta.setTheme(theme);
        ContentResponse r = new ContentResponse();
        r.setMetaData(meta);
        r.setIsLoginRequired(loginRequired);
        r.setHtml(new Html());
        return r;
    }

    @Test
    void anonymousCallerGetsFlagsButNoContent() {
        ContentResponse original = response(true);

        ContentResponse out = LoginRequiredGuard.protect(original, false, om);

        assertThat(out.getIsLoginRequired()).isTrue();
        assertThat(out.getHtml()).isNull();
        ModuleData hookModule = out.getMetaData().getTheme().getHooks().get(0).getModules().get(0);
        assertThat(hookModule.getData()).isNull();
        assertThat(hookModule.getAlias()).isEqualTo("story");
        assertThat(out.getMetaData().getTheme().getModules().get(0).getQueryData()).isNull();
        // the (possibly cached) original is untouched
        assertThat(original.getMetaData().getTheme().getHooks().get(0).getModules().get(0).getData()).isNotNull();
    }

    @Test
    void publicPagesAndTrustedCallersAreUnchanged() {
        ContentResponse open = response(false);
        assertThat(LoginRequiredGuard.protect(open, false, om)).isSameAs(open);
        ContentResponse locked = response(true);
        assertThat(LoginRequiredGuard.protect(locked, true, om)).isSameAs(locked);
    }

    @Test
    void trustIsASignedInUserOrTheInternalKey() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        assertThat(LoginRequiredGuard.isTrusted(req, "")).isFalse();

        SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken(
                "k", "anon", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));
        assertThat(LoginRequiredGuard.isTrusted(req, "secret")).isFalse();

        req.addHeader(LoginRequiredGuard.INTERNAL_KEY_HEADER, "wrong");
        assertThat(LoginRequiredGuard.isTrusted(req, "secret")).isFalse();
        MockHttpServletRequest good = new MockHttpServletRequest();
        good.addHeader(LoginRequiredGuard.INTERNAL_KEY_HEADER, "secret");
        assertThat(LoginRequiredGuard.isTrusted(good, "secret")).isTrue();
        assertThat(LoginRequiredGuard.isTrusted(good, "")).isFalse();

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("u", null, AuthorityUtils.NO_AUTHORITIES));
        assertThat(LoginRequiredGuard.isTrusted(req, "")).isTrue();
    }
}
