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
    void newsletterRefusesADuplicateForTheSameSite() {
        when(subscribers.countByEmailAndSiteIdAndDeletedAtIsNull(anyString(), anyLong())).thenReturn(1L);
        ResponseEntity<?> r = controller.newsletter("news@example.com");
        assertThat(r.getStatusCode().value()).isEqualTo(200);
        assertThat(body(r).get("message").toString()).contains("already subscribed");
        verify(subscribers, never()).save(any());
    }
}
