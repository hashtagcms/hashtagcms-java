package org.hashtagcms.api.controller;

import org.hashtagcms.api.service.ApiTokenService;
import org.hashtagcms.core.model.Comment;
import org.hashtagcms.core.model.Site;
import org.hashtagcms.core.repo.jparepos.CommentRepository;
import org.hashtagcms.core.repo.jparepos.ContactRepository;
import org.hashtagcms.core.repo.jparepos.SiteRepository;
import org.hashtagcms.core.repo.jparepos.SubscriberRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** The comment endpoints: a known site is required, and only a trusted frontend may name the user. */
class ApiCommentControllerTest {

    private CommentRepository commentRepository;
    private SiteRepository siteRepository;
    private JdbcTemplate jdbcTemplate;
    private ApiTokenService tokenService;
    private ApiCommentController controller;

    @BeforeEach
    void setUp() {
        commentRepository = mock(CommentRepository.class);
        siteRepository = mock(SiteRepository.class);
        jdbcTemplate = mock(JdbcTemplate.class);
        tokenService = mock(ApiTokenService.class);
        when(tokenService.resolveUserId(any())).thenReturn(null);
        Site site = new Site();
        site.setId(4L);
        site.setContext("htcms");
        when(siteRepository.findByContext("htcms")).thenReturn(site);
        // The answer counts the comments on the same page of the site, not every site's.
        when(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM comments WHERE site_id = ? AND page_id = ? AND deleted_at IS NULL",
                Long.class, 4L, 7L)).thenReturn(9L);
        controller = new ApiCommentController(mock(ContactRepository.class), mock(SubscriberRepository.class),
                commentRepository, siteRepository, jdbcTemplate, mock(ApplicationEventPublisher.class), tokenService);
        controller.setInternalKey("secret");
    }

    private static Map<String, Object> comment(String site) {
        Map<String, Object> body = new java.util.HashMap<>(Map.of("name", "Ann", "email", "ann@example.com",
                "comment", "Nice<script>x</script>!", "page_id", 7, "category_id", "3"));
        if (site != null) body.put("site", site);
        return body;
    }

    @Test
    void aCommentIsSavedForTheSiteSanitised() {
        ResponseEntity<?> r = controller.save(comment("htcms"), new MockHttpServletRequest());
        assertThat(r.getStatusCode().value()).isEqualTo(200);
        assertThat(body(r)).containsEntry("success", true).containsEntry("site_id", 4L).containsEntry("count", 9L);
        ArgumentCaptor<Comment> saved = ArgumentCaptor.forClass(Comment.class);
        verify(commentRepository).save(saved.capture());
        assertThat(saved.getValue().getSiteId()).isEqualTo(4L);
        assertThat(saved.getValue().getComment()).isEqualTo("Nice!"); // PHP plainText(): the script block and the tags go
        assertThat(saved.getValue().getPageId()).isEqualTo(7L);
        assertThat(saved.getValue().getCategoryId()).isEqualTo(3L);
        assertThat(saved.getValue().getUserId()).isNull();
    }

    @Test
    void anUnknownOrMissingSiteIs400() {
        assertThat(controller.save(comment(null), new MockHttpServletRequest()).getStatusCode().value()).isEqualTo(400);
        assertThat(controller.save(comment("nope"), new MockHttpServletRequest()).getStatusCode().value()).isEqualTo(400);
        assertThat(controller.list(Map.of("site", "nope", "page_id", 1), new MockHttpServletRequest()).getStatusCode().value()).isEqualTo(400);
        verify(commentRepository, never()).save(any());
    }

    @Test
    void missingFieldsAre400WithTheFieldErrors() {
        ResponseEntity<?> r = controller.save(Map.of("site", "htcms"), new MockHttpServletRequest());
        assertThat(r.getStatusCode().value()).isEqualTo(400);
        assertThat(((Map<String, Object>) body(r).get("message")).keySet()).contains("name", "email", "comment");
    }

    @Test
    @SuppressWarnings("unchecked")
    void aNonNumericPageOrParentIs400LikePhp() {
        Map<String, Object> body = comment("htcms");
        body.put("page_id", "abc");
        body.put("parent_id", "x1");
        ResponseEntity<?> r = controller.save(body, new MockHttpServletRequest());
        assertThat(r.getStatusCode().value()).isEqualTo(400);
        assertThat(((Map<String, Object>) body(r).get("message")).keySet()).contains("page_id", "parent_id");
        verify(commentRepository, never()).save(any());
    }

    @Test
    void onlyATrustedCallerMayNameTheUser() {
        Map<String, Object> body = comment("htcms");
        body.put("user_id", 12);
        controller.save(body, new MockHttpServletRequest());
        MockHttpServletRequest trusted = new MockHttpServletRequest();
        trusted.addHeader("X-Htcms-Internal-Key", "secret");
        controller.save(body, trusted);
        ArgumentCaptor<Comment> saved = ArgumentCaptor.forClass(Comment.class);
        verify(commentRepository, times(2)).save(saved.capture());
        assertThat(saved.getAllValues().get(0).getUserId()).isNull();
        assertThat(saved.getAllValues().get(1).getUserId()).isEqualTo(12L);
    }

    @Test
    void theBearerTokenNamesTheUser() {
        when(tokenService.resolveUserId("Bearer t")).thenReturn(5L);
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.addHeader("Authorization", "Bearer t");
        controller.save(comment("htcms"), req);
        ArgumentCaptor<Comment> saved = ArgumentCaptor.forClass(Comment.class);
        verify(commentRepository).save(saved.capture());
        assertThat(saved.getValue().getUserId()).isEqualTo(5L);
    }

    @Test
    @SuppressWarnings("unchecked")
    void theListIsTheSitesCommentsOnAPage() {
        when(jdbcTemplate.queryForList(anyString(), any(Object[].class))).thenReturn(List.of(Map.of("id", 1)));
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setParameter("site", "htcms");
        req.setParameter("page_id", "7");
        req.setParameter("order", "asc");
        ResponseEntity<?> r = controller.list(null, req);
        assertThat(r.getStatusCode().value()).isEqualTo(200);
        assertThat((List<Object>) r.getBody()).hasSize(1);
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).queryForList(sql.capture(), any(Object[].class));
        assertThat(sql.getValue()).contains("site_id = ?", "page_id = ?", "ORDER BY id ASC");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> body(ResponseEntity<?> r) {
        return (Map<String, Object>) r.getBody();
    }
}
