package org.hashtagcms.frontend.remote;

import org.hashtagcms.api.dto.ConfigData;
import org.hashtagcms.api.dto.ContentResponse;
import org.hashtagcms.api.dto.LangData;
import org.hashtagcms.api.dto.MetaData;
import org.hashtagcms.api.dto.PlatformData;
import org.hashtagcms.api.dto.SiteTitleData;
import org.hashtagcms.api.dto.ThemeData;
import org.hashtagcms.api.gateway.InteractionGateway;
import org.hashtagcms.api.gateway.SiteRef;
import org.hashtagcms.api.gateway.UserGateway;
import org.hashtagcms.api.spi.LoadDataProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** The HTTP gateways call the PHP API paths and turn its answers into what the frontend expects. */
class HttpGatewaysTest {

    private final StubApi api = new StubApi();

    @AfterEach
    void reset() {
        RequestContextHolder.resetRequestAttributes();
    }

    // ── content ──────────────────────────────────────────────────────────────

    private static ConfigData config() {
        PlatformData web = new PlatformData();
        web.setLinkRewrite("web");
        SiteTitleData site = new SiteTitleData();
        site.setId(3L);
        site.setContext("htcms");
        ConfigData c = new ConfigData();
        c.setLang(List.of(LangData.builder().isoCode("en").build(), LangData.builder().isoCode("HI").build()));
        c.setPlatformData(List.of(web));
        c.setSite(site);
        return c;
    }

    @Test
    void languagesAndPlatformsComeFromTheSiteConfigAndAreKeptAMinute() {
        LoadDataProvider provider = mock(LoadDataProvider.class);
        when(provider.getSiteConfig(any(), anyBoolean())).thenReturn(config());
        AtomicLong now = new AtomicLong(0);
        HttpContentGateway g = new HttpContentGateway(api, provider, "htcms", "en", "web", "1", now::get);
        assertThat(g.isLanguage(null, "en")).isTrue();
        assertThat(g.isLanguage("htcms", "hi")).isTrue();
        assertThat(g.isLanguage("htcms", "fr")).isFalse();
        assertThat(g.isPlatform(null, "web")).isTrue();
        assertThat(g.isPlatform(null, "app")).isFalse();
        verify(provider, times(1)).getSiteConfig(argThat(r -> "htcms".equals(r.getSite())), eq(false));
        now.set(61_000);
        g.isLanguage(null, "en");
        verify(provider, times(2)).getSiteConfig(any(), eq(false));
        assertThat(g.siteByDomain("www.example.com")).isEmpty();
    }

    @Test
    void withNoSiteThereIsNothingToCheck() {
        LoadDataProvider provider = mock(LoadDataProvider.class);
        HttpContentGateway g = new HttpContentGateway(api, provider, "", "en", "web", "1");
        assertThat(g.isLanguage(null, "en")).isFalse();
        verifyNoInteractions(provider);
    }

    @Test
    void aSiteHasItsIdAndItsHomePagesTheme() throws Exception {
        LoadDataProvider provider = mock(LoadDataProvider.class);
        when(provider.getSiteConfig(any(), anyBoolean())).thenReturn(config());
        ThemeData theme = new ThemeData();
        theme.setDirectory("neo");
        when(provider.loadData(any(), any(), any(), anyBoolean()))
                .thenReturn(ContentResponse.builder().metaData(MetaData.builder().theme(theme).build()).build());
        HttpContentGateway g = new HttpContentGateway(api, provider, "htcms", "en", "web", "1");
        assertThat(g.siteByContext("htcms")).contains(new SiteRef(3L, "htcms", "neo"));
    }

    @Test
    void blogListsAndStories() {
        HttpContentGateway g = new HttpContentGateway(api, mock(LoadDataProvider.class), "htcms", "en", "web", "1");
        api.answer(ApiClient.BLOG_LATESTS, 200, "[{\"id\":1,\"linkRewrite\":\"a\"}]");
        assertThat(g.latestBlogs(null, "en", "web", null, 5, 2)).containsExactly(Map.of("id", 1, "linkRewrite", "a"));
        assertThat(api.last().params()).containsEntry("site", "htcms").containsEntry("limit", 5).containsEntry("page", 2);

        api.answer(ApiClient.BLOG_STORY, 404, "{}");
        assertThat(g.blogStory("htcms", "en", "blog", "missing")).isEmpty();
        api.answer(ApiClient.BLOG_STORY, 200, "{\"id\":2}");
        assertThat(g.blogStory("htcms", "en", "blog", "found")).contains(Map.of("id", 2));
        assertThat(api.last().params()).containsEntry("link_rewrite", "found").containsEntry("category", "blog");
    }

    // ── interactions ─────────────────────────────────────────────────────────

    @Test
    void formsGoToTheCommonEndpointsAndAFailureIsThrown() {
        HttpInteractionGateway g = new HttpInteractionGateway(api, Runnable::run);
        api.answer(ApiClient.CONTACT, 200, "{\"success\":true}");
        g.saveContact("htcms", "Ann", "a@b.co", null, "Hi");
        assertThat(api.last().params()).containsEntry("site", "htcms").containsEntry("comment", "Hi");
        api.answer(ApiClient.NEWSLETTER, 400, "{\"success\":false,\"message\":\"Site ID or Context is required.\"}");
        assertThatThrownBy(() -> g.subscribe("", "a@b.co")).hasMessageContaining("Site ID or Context is required.");
    }

    @Test
    void commentsAreListedAndSaved() {
        HttpInteractionGateway g = new HttpInteractionGateway(api, Runnable::run);
        assertThat(g.comments("htcms", null, 0L, true)).isEmpty();
        assertThat(api.calls).isEmpty();
        api.answer(ApiClient.COMMENTS, 200, "[{\"id\":4}]");
        assertThat(g.comments("htcms", null, 9L, false)).hasSize(1);
        assertThat(api.last().params()).containsEntry("page_id", 9L).containsEntry("order", "asc");

        api.answer(ApiClient.COMMENT, 200, "{\"success\":true,\"site_id\":3,\"count\":12}");
        InteractionGateway.CommentResult ok = g.saveComment("htcms",
                new InteractionGateway.CommentInput("Ann", "a@b.co", "Hi", 1L, 9L, null), 7L);
        assertThat(ok).isEqualTo(new InteractionGateway.CommentResult(3L, null, 12));
        assertThat(api.last().params()).containsEntry("user_id", 7L);

        api.answer(ApiClient.COMMENT, 200, "{\"success\":false,\"message\":\"db down\",\"site_id\":3,\"count\":12}");
        assertThat(g.saveComment("htcms", new InteractionGateway.CommentInput("Ann", "a@b.co", "Hi", 1L, 9L, null), null)
                .error()).isEqualTo("db down");
    }

    @Test
    void aViewIsSentInTheBackgroundWithTheVisitorsIp() {
        MockHttpServletRequest visit = new MockHttpServletRequest();
        visit.setRemoteAddr("203.0.113.9");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(visit));
        java.util.List<Runnable> queued = new java.util.ArrayList<>();
        HttpInteractionGateway g = new HttpInteractionGateway(api, queued::add);
        g.recordView("page", 5L);
        assertThat(api.calls).isEmpty(); // not sent on the visitor's thread
        RequestContextHolder.resetRequestAttributes();
        api.answer(ApiClient.KPI_PUBLISH, 200, "{}");
        queued.forEach(Runnable::run);
        assertThat(api.last().params()).isEqualTo(Map.of("pageId", 5L));
        assertThat(api.last().visitorIp()).isEqualTo("203.0.113.9");
    }

    // ── users ────────────────────────────────────────────────────────────────

    @Test
    void registerReportsATakenEmail() {
        HttpUserGateway g = new HttpUserGateway(api);
        api.answer(ApiClient.REGISTER, 200, "{\"user\":{\"id\":8,\"name\":\"Ann\",\"email\":\"a@b.co\"}}");
        assertThat(g.register("Ann", "a@b.co", "secret1")).isEqualTo(new UserGateway.UserAccount(8L, "Ann", "a@b.co"));
        // The token the API returns on registration is revoked: the frontend signs in again itself.
        api.answer(ApiClient.REGISTER, 200, "{\"user\":{\"id\":8,\"name\":\"Ann\",\"email\":\"a@b.co\"},"
                + "\"token\":{\"access_token\":\"9|reg\"}}");
        api.answer(ApiClient.LOGOUT, 200, "{}");
        g.register("Ann", "a@b.co", "secret1");
        assertThat(api.last().path()).isEqualTo(ApiClient.LOGOUT);
        assertThat(api.last().bearer()).isEqualTo("9|reg");
        api.answer(ApiClient.REGISTER, 422, "{\"email\":[\"The email has already been taken.\"]}");
        assertThatThrownBy(() -> g.register("Ann", "a@b.co", "secret1"))
                .isInstanceOf(IllegalStateException.class).hasMessage(HttpUserGateway.EMAIL_TAKEN);
        api.answer(ApiClient.REGISTER, 422, "{\"password\":[\"The password must be at least 6 characters.\"]}");
        assertThatThrownBy(() -> g.register("Ann", "a@b.co", "x"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("at least 6");
    }

    @Test
    void loginReturnsTheAccountAndTheApiToken() {
        HttpUserGateway g = new HttpUserGateway(api);
        api.answer(ApiClient.LOGIN, 200, "{\"user\":{\"id\":8,\"name\":\"Ann\",\"email\":\"a@b.co\",\"userType\":\"Visitor\"},"
                + "\"token\":{\"access_token\":\"1|abc\",\"scope\":[\"*\"]}}");
        assertThat(g.login("a@b.co", "secret1")).contains(new UserGateway.SignedIn(
                new UserGateway.UserAccount(8L, "Ann", "a@b.co"), "Visitor", "1|abc"));
        assertThat(api.last().path()).isEqualTo(ApiClient.LOGIN);
        assertThat(api.last().params()).containsEntry("email", "a@b.co").containsEntry("password", "secret1");

        api.answer(ApiClient.LOGIN, 422, "{\"message\":\"Email or password is incorrect.\"}");
        assertThat(g.login("a@b.co", "nope")).isEmpty();
        api.answer(ApiClient.LOGIN, 200, "{\"user\":{\"id\":8}}");
        assertThatThrownBy(() -> g.login("a@b.co", "secret1")).isInstanceOf(IllegalStateException.class);
        api.answer(ApiClient.LOGIN, 500, "{}");
        assertThatThrownBy(() -> g.login("a@b.co", "secret1")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void logoutEndsTheTokenAndNeverThrows() {
        HttpUserGateway g = new HttpUserGateway(api);
        g.logout(new UserGateway.UserSession(8L, null));
        assertThat(api.calls).isEmpty();
        api.answer(ApiClient.LOGOUT, 500, "{}");
        g.logout(new UserGateway.UserSession(8L, "1|abc"));
        assertThat(api.last().path()).isEqualTo(ApiClient.LOGOUT);
        assertThat(api.last().bearer()).isEqualTo("1|abc");
    }

    @Test
    void theProfileNeedsTheVisitorsToken() {
        HttpUserGateway g = new HttpUserGateway(api);
        assertThatThrownBy(() -> g.profile(new UserGateway.UserSession(8L, null))).isInstanceOf(IllegalStateException.class);
        api.answer(ApiClient.ME, 200, "{\"data\":{\"id\":8,\"name\":\"Ann\",\"email\":\"a@b.co\",\"profile\":{\"mobile\":\"123\"}}}");
        Map<String, Object> p = g.profile(new UserGateway.UserSession(8L, "tok"));
        assertThat(api.last().bearer()).isEqualTo("tok");
        assertThat((Map<String, Object>) p.get("profile")).containsEntry("mobile", "123").containsEntry("father_name", null);
        api.answer(ApiClient.ME, 200, "{\"data\":{\"id\":8,\"name\":\"Ann\",\"email\":\"a@b.co\"}}");
        assertThat((Map<String, Object>) g.profile(new UserGateway.UserSession(8L, "tok")).get("profile"))
                .containsEntry("mobile", "").containsEntry("date_of_birth", "");
        assertThat((Map<String, Object>) p.get("user")).containsEntry("email", "a@b.co");
    }

    @Test
    void passwordResetTokensAndResults() {
        HttpUserGateway g = new HttpUserGateway(api);
        api.answer(ApiClient.PASSWORD_FORGOT, 200, "{\"success\":true,\"token\":\"tok\"}");
        assertThat(g.createPasswordResetToken("a@b.co")).contains("tok");
        api.answer(ApiClient.PASSWORD_FORGOT, 422, "{\"message\":\"We can't find a user with that e-mail address.\"}");
        assertThat(g.createPasswordResetToken("x@b.co")).isEqualTo(Optional.empty());
        api.answer(ApiClient.PASSWORD_FORGOT, 200, "{\"success\":true}");
        assertThatThrownBy(() -> g.createPasswordResetToken("a@b.co")).hasMessageContaining("internal key");

        api.answer(ApiClient.PASSWORD_RESET, 200, "{\"success\":true}");
        assertThat(g.resetPassword("a@b.co", "tok", "secret1")).isEqualTo(UserGateway.PasswordResetResult.SUCCESS);
        api.answer(ApiClient.PASSWORD_RESET, 422, "{\"status\":\"EXPIRED\"}");
        assertThat(g.resetPassword("a@b.co", "tok", "secret1")).isEqualTo(UserGateway.PasswordResetResult.EXPIRED);
        api.answer(ApiClient.PASSWORD_RESET, 422, "{\"errors\":{}}");
        assertThat(g.resetPassword("a@b.co", "tok", "secret1")).isEqualTo(UserGateway.PasswordResetResult.INVALID_TOKEN);
    }
}
