package org.hashtagcms.frontend.controller;

import org.hashtagcms.core.event.UserVisitEvent;
import org.hashtagcms.core.repo.jparepos.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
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

    // ── AnalyticsController: publishes UserVisitEvent per id ──────────────────────
    @Test
    void analyticsPublishesUserVisitEvents() {
        ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
        AnalyticsController c = new AnalyticsController(publisher);

        c.publish(5L, 9L);

        ArgumentCaptor<Object> cap = ArgumentCaptor.forClass(Object.class);
        verify(publisher, times(2)).publishEvent(cap.capture());
        assertThat(cap.getAllValues()).containsExactlyInAnyOrder(
                new UserVisitEvent("category", 5L), new UserVisitEvent("page", 9L));
    }

    @Test
    void analyticsSkipsMissingIds() {
        ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
        new AnalyticsController(publisher).publish(null, 0L);
        verify(publisher, never()).publishEvent(any());
    }

    // ── ProfileController: guest is blocked ───────────────────────────────────────
    @Test
    void profileStoreRedirectsGuestToLogin() {
        ProfileController c = new ProfileController(mock(JdbcTemplate.class));
        org.springframework.mock.web.MockHttpServletRequest req = new org.springframework.mock.web.MockHttpServletRequest();
        String view = c.store("Name", null, null, "999", null, null, req, mock(RedirectAttributes.class));
        assertThat(view).isEqualTo("redirect:/login?redirect=/profile");
    }

    @Test
    void profileStoreGuestBounceKeepsLangPlatformPrefix() {
        ProfileController c = new ProfileController(mock(JdbcTemplate.class));
        org.springframework.mock.web.MockHttpServletRequest req = new org.springframework.mock.web.MockHttpServletRequest();
        // simulate what LangPlatformResolveFilter records for a /hi/web/... request
        req.setAttribute(org.hashtagcms.core.web.LangPlatformRedirects.ATTR_FOUND_LANG, Boolean.TRUE);
        req.setAttribute(org.hashtagcms.core.web.LangPlatformRedirects.ATTR_FOUND_PLATFORM, Boolean.TRUE);
        req.setAttribute(org.hashtagcms.core.web.LangPlatformRedirects.ATTR_LANG, "hi");
        req.setAttribute(org.hashtagcms.core.web.LangPlatformRedirects.ATTR_PLATFORM, "web");
        String view = c.store("Name", null, null, "999", null, null, req, mock(RedirectAttributes.class));
        assertThat(view).isEqualTo("redirect:/hi/web/login?redirect=/hi/web/profile");
    }

    @Test
    void profileMeReturns401ForGuest() {
        ProfileController c = new ProfileController(mock(JdbcTemplate.class));
        ResponseEntity<?> r = c.me();
        assertThat(r.getStatusCode().value()).isEqualTo(401);
    }

    // ── BlogController: story 404 when missing, list queries blog pages ───────────
    @Test
    void blogStory404WhenNotFound() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        SiteRepository siteRepo = mock(SiteRepository.class);
        when(jdbc.queryForList(anyString(), any(Object[].class))).thenReturn(List.of());
        BlogController c = new BlogController(jdbc, siteRepo);
        ReflectionTestUtils.setField(c, "siteContext", "");
        ResponseEntity<?> r = c.story("missing", "blog", 1L);
        assertThat(r.getStatusCode().value()).isEqualTo(404);
    }

    @Test
    void blogLatestQueriesBlogPages() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForList(anyString(), any(Object[].class)))
                .thenReturn(List.of(Map.of("id", 3L, "name", "Test Blog")));
        BlogController c = new BlogController(jdbc, mock(SiteRepository.class));
        ReflectionTestUtils.setField(c, "siteContext", "");
        List<Map<String, Object>> rows = c.latest(null, 1L, 5);
        assertThat(rows).hasSize(1);
        // content_type = 'blog' must be part of the query
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).queryForList(sql.capture(), any(Object[].class));
        assertThat(sql.getValue()).contains("content_type = 'blog'");
    }

    // ── FrontendFormController.getComments: empty without ids, filters with ids ──
    @Test
    void getCommentsEmptyWithoutIds() {
        FrontendFormController c = newFormController(mock(JdbcTemplate.class));
        assertThat(c.getComments(0L, 0L, "desc")).isEmpty();
    }

    @Test
    void getCommentsQueriesWhenCategoryGiven() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForList(anyString(), any(Object[].class)))
                .thenReturn(List.of(Map.of("id", 1L)));
        FrontendFormController c = newFormController(jdbc);
        List<Map<String, Object>> rows = c.getComments(2L, 0L, "asc");
        assertThat(rows).hasSize(1);
        verify(jdbc).queryForList(contains("FROM comments"), any(Object[].class));
    }

    private FrontendFormController newFormController(JdbcTemplate jdbc) {
        FrontendFormController c = new FrontendFormController(
                mock(ContactRepository.class), mock(SubscriberRepository.class),
                mock(CommentRepository.class), mock(SiteRepository.class), jdbc);
        ReflectionTestUtils.setField(c, "siteContext", "");
        return c;
    }
}
