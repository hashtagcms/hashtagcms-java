package org.hashtagcms.frontend.controller;

import org.hashtagcms.core.model.Contact;
import org.hashtagcms.core.model.Site;
import org.hashtagcms.core.repo.jparepos.CommentRepository;
import org.hashtagcms.core.repo.jparepos.ContactRepository;
import org.hashtagcms.core.repo.jparepos.SiteRepository;
import org.hashtagcms.core.repo.jparepos.SubscriberRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/** Contact and newsletter forms validate like PHP CommonLogic, remove script blocks and refuse duplicates. */
class FrontendFormControllerValidationTest {

    private ContactRepository contacts;
    private SubscriberRepository subscribers;
    private FrontendFormController controller;

    @BeforeEach
    void setUp() {
        contacts = mock(ContactRepository.class);
        subscribers = mock(SubscriberRepository.class);
        SiteRepository sites = mock(SiteRepository.class);
        Site site = new Site();
        site.setId(1L);
        when(sites.findByContext(anyString())).thenReturn(site);
        controller = new FrontendFormController(contacts, subscribers, mock(CommentRepository.class), sites,
                mock(JdbcTemplate.class));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> body(ResponseEntity<?> r) {
        return (Map<String, Object>) r.getBody();
    }

    @Test
    void invalidContactIs422WithFieldErrorsAndSavesNothing() {
        ResponseEntity<?> r = controller.contact("", "nope", "1".repeat(17), " ");
        assertThat(r.getStatusCode().value()).isEqualTo(422);
        assertThat(body(r)).containsEntry("success", false);
        assertThat((Map<String, ?>) body(r).get("message")).containsKeys("name", "email", "phone", "comment");
        verify(contacts, never()).save(any());
    }

    @Test
    void validContactIsSavedWithoutScriptBlocks() {
        ResponseEntity<?> r = controller.contact("Alice", "alice@example.com", null, "Hi <script>alert(1)</script>!");
        assertThat(r.getStatusCode().value()).isEqualTo(200);
        assertThat(body(r)).containsEntry("success", true);
        ArgumentCaptor<Contact> saved = ArgumentCaptor.forClass(Contact.class);
        verify(contacts).save(saved.capture());
        assertThat(saved.getValue().getComment()).doesNotContain("script").startsWith("Hi");
    }

    @Test
    void invalidNewsletterEmailIs422() {
        assertThat(controller.newsletter("not-an-email").getStatusCode().value()).isEqualTo(422);
        assertThat(controller.subscribe(null).getStatusCode().value()).isEqualTo(422);
        verify(subscribers, never()).save(any());
    }

    @Test
    void newsletterDoesNotSaveADuplicateAndAnswersLikeANewSignUp() {
        when(subscribers.countByEmailAndSiteIdAndDeletedAtIsNull(anyString(), anyLong())).thenReturn(1L);
        ResponseEntity<?> r = controller.newsletter("news@example.com");
        assertThat(r.getStatusCode().value()).isEqualTo(200);
        // PHP replaces "already subscribed" with the thank-you, so the form does not reveal who is subscribed.
        assertThat(body(r)).containsEntry("success", true).containsEntry("status", 200)
                .containsEntry("message", "Thank you! You have been subscribed to our newsletter.");
        verify(subscribers, never()).save(any());
    }

    @Test
    void contactAnswersLikePhp() {
        ResponseEntity<?> r = controller.contact("Alice", "alice@example.com", null, "Hello");
        assertThat(body(r)).containsOnlyKeys("success", "message", "status")
                .containsEntry("message", "Information have been saved successfully.");
    }

    @Test
    void plainFormPostsGoBackWithFlashAndAjaxGetsJson() {
        org.springframework.mock.web.MockHttpServletRequest req = new org.springframework.mock.web.MockHttpServletRequest();
        req.setScheme("https"); req.setServerName("example.com"); req.setServerPort(443);
        req.addHeader("referer", "https://example.com/contact");
        req.setParameter("name", "");
        org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap ra =
                new org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap();
        Object view = controller.contact("", "bad", null, "", req, ra);
        assertThat(view).isEqualTo("redirect:https://example.com/contact");
        assertThat((Map<String, ?>) ra.getFlashAttributes().get("errors")).containsKeys("name", "email", "comment");
        assertThat(ra.getFlashAttributes()).containsKey("old");

        ra = new org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap();
        assertThat(controller.newsletter("ok@example.com", req, ra)).isEqualTo("redirect:https://example.com/contact");
        assertThat(ra.getFlashAttributes().get("success")).isEqualTo("Thank you! You have been subscribed to our newsletter.");

        req.addHeader("Accept", "application/json, text/plain");
        Object json = controller.newsletter("ok@example.com", req, ra);
        assertThat(json).isInstanceOf(ResponseEntity.class);
    }
}
