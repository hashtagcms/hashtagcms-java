package org.hashtagcms.frontend.controller;

import org.hashtagcms.api.gateway.ContentGateway;
import org.hashtagcms.api.gateway.InteractionGateway;
import org.hashtagcms.api.gateway.UserGateway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Unit tests for the frontend controllers added this session. */
class FrontendControllersTest {

    @AfterEach
    void clearAuth() {
        SecurityContextHolder.clearContext();
    }

    // ── AnalyticsController: records a view per id ────────────────────────────────
    @Test
    void analyticsRecordsAViewPerId() {
        InteractionGateway gateway = mock(InteractionGateway.class);
        AnalyticsController c = new AnalyticsController(gateway);

        c.publish("5", "9", null);

        verify(gateway).recordView("category", 5L);
        verify(gateway).recordView("page", 9L);
    }

    @Test
    void analyticsReadsTheSdkJsonBody() {
        InteractionGateway gateway = mock(InteractionGateway.class);
        new AnalyticsController(gateway).publish(null, null,
                java.util.Map.of("categoryId", 2, "pageId", 3, "event", "category_page_view"));
        verify(gateway).recordView("category", 2L);
        verify(gateway).recordView("page", 3L);
    }

    @Test
    void analyticsSkipsMissingIds() {
        InteractionGateway gateway = mock(InteractionGateway.class);
        new AnalyticsController(gateway).publish(null, "0", null);
        verifyNoInteractions(gateway);
    }

    // ── ProfileController: guest is blocked ───────────────────────────────────────
    @Test
    void profileStoreRedirectsGuestToLogin() {
        ProfileController c = new ProfileController(mock(UserGateway.class));
        org.springframework.mock.web.MockHttpServletRequest req = new org.springframework.mock.web.MockHttpServletRequest();
        String view = c.store("Name", null, null, "999", null, null, req, mock(RedirectAttributes.class));
        assertThat(view).isEqualTo("redirect:/login?redirect=/profile");
    }

    @Test
    void profileStoreGuestBounceKeepsLangPlatformPrefix() {
        ProfileController c = new ProfileController(mock(UserGateway.class));
        org.springframework.mock.web.MockHttpServletRequest req = new org.springframework.mock.web.MockHttpServletRequest();
        // simulate what LangPlatformResolveFilter records for a /hi/web/... request
        req.setAttribute(org.hashtagcms.support.web.LangPlatformRedirects.ATTR_FOUND_LANG, Boolean.TRUE);
        req.setAttribute(org.hashtagcms.support.web.LangPlatformRedirects.ATTR_FOUND_PLATFORM, Boolean.TRUE);
        req.setAttribute(org.hashtagcms.support.web.LangPlatformRedirects.ATTR_LANG, "hi");
        req.setAttribute(org.hashtagcms.support.web.LangPlatformRedirects.ATTR_PLATFORM, "web");
        String view = c.store("Name", null, null, "999", null, null, req, mock(RedirectAttributes.class));
        assertThat(view).isEqualTo("redirect:/hi/web/login?redirect=/hi/web/profile");
    }

    @Test
    void profileMeReturns401ForGuest() {
        ProfileController c = new ProfileController(mock(UserGateway.class));
        ResponseEntity<?> r = c.me();
        assertThat(r.getStatusCode().value()).isEqualTo(401);
    }

    // ── BlogController: story 404 when missing, list from the content gateway ────
    @Test
    void blogStory404WhenNotFound() {
        ContentGateway content = mock(ContentGateway.class);
        when(content.blogStory(any(), any(), any(), any())).thenReturn(java.util.Optional.empty());
        BlogController c = new BlogController(content, new org.hashtagcms.frontend.web.SiteResolver(content, "", ""));
        ResponseEntity<?> r = c.story("missing", "blog", "en", new org.springframework.mock.web.MockHttpServletRequest());
        assertThat(r.getStatusCode().value()).isEqualTo(404);
    }

    @Test
    void blogStoryFound() {
        ContentGateway content = mock(ContentGateway.class);
        when(content.blogStory("", "hi", "news", "hello")).thenReturn(java.util.Optional.of(Map.of("id", 3L)));
        BlogController c = new BlogController(content, new org.hashtagcms.frontend.web.SiteResolver(content, "", ""));
        ResponseEntity<?> r = c.story("hello", "news", "hi", new org.springframework.mock.web.MockHttpServletRequest());
        assertThat(r.getStatusCode().value()).isEqualTo(200);
        assertThat(r.getBody()).isEqualTo(Map.of("id", 3L));
    }

    @Test
    void blogLatestAsksForTheBlogCategoryInTheDefaultLanguage() {
        ContentGateway content = mock(ContentGateway.class);
        when(content.latestBlogs("", "en", null, "blog", 5, 1)).thenReturn(List.of(Map.of("id", 3L, "name", "Test Blog")));
        BlogController c = new BlogController(content, new org.hashtagcms.frontend.web.SiteResolver(content, "", ""));
        assertThat(c.latest(null, null, 5, new org.springframework.mock.web.MockHttpServletRequest())).hasSize(1);
        c.latest("news", "hi", 500, new org.springframework.mock.web.MockHttpServletRequest());
        verify(content).latestBlogs("", "hi", null, "news", 100, 1);
    }

    // ── FrontendFormController.getComments: from the interaction gateway ─────────
    @Test
    void getCommentsNewestFirstUnlessAsc() {
        InteractionGateway gateway = mock(InteractionGateway.class);
        when(gateway.comments("", 2L, 0L, false)).thenReturn(List.of(Map.of("id", 1L)));
        FrontendFormController c = newFormController(gateway);
        assertThat(c.getComments(2L, 0L, "asc")).hasSize(1);
        c.getComments(0L, 3L, "desc");
        verify(gateway).comments("", 0L, 3L, true);
    }

    private FrontendFormController newFormController(InteractionGateway gateway) {
        return new FrontendFormController(gateway, new org.hashtagcms.frontend.web.SiteResolver(mock(ContentGateway.class), "", ""));
    }
}
