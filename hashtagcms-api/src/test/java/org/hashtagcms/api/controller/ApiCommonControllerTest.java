package org.hashtagcms.api.controller;

import org.hashtagcms.core.event.UserVisitEvent;
import org.hashtagcms.core.model.Contact;
import org.hashtagcms.core.model.Site;
import org.hashtagcms.core.model.Subscriber;
import org.hashtagcms.core.repo.jparepos.ContactRepository;
import org.hashtagcms.core.repo.jparepos.SiteRepository;
import org.hashtagcms.core.repo.jparepos.SubscriberRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ApiCommonControllerTest {

    private ContactRepository contactRepository;
    private SubscriberRepository subscriberRepository;
    private SiteRepository siteRepository;
    private ApplicationEventPublisher eventPublisher;
    private ApiCommonController controller;

    @BeforeEach
    void setUp() {
        contactRepository = mock(ContactRepository.class);
        subscriberRepository = mock(SubscriberRepository.class);
        siteRepository = mock(SiteRepository.class);
        eventPublisher = mock(ApplicationEventPublisher.class);
        controller = new ApiCommonController(contactRepository, subscriberRepository, siteRepository, eventPublisher);
    }

    private Site sampleSite() {
        Site s = new Site();
        s.setId(1L);
        s.setContext("hashtagcms");
        return s;
    }

    @Test
    void submitContactSuccess() {
        when(siteRepository.findByContext("hashtagcms")).thenReturn(sampleSite());
        ResponseEntity<?> r = controller.contact("Alice", "alice@example.com", "1234567890", "Hello!", null, "hashtagcms", null, null, null);
        assertThat(r.getStatusCode().value()).isEqualTo(200);
        verify(contactRepository).save(any(Contact.class));
    }

    @Test
    void submitContactMissingFieldsIs400() {
        ResponseEntity<?> r = controller.contact("", "", null, "", null, null, null, null, null);
        assertThat(r.getStatusCode().value()).isEqualTo(400);
        verify(contactRepository, never()).save(any());
    }

    @Test
    void subscribeNewEmailSuccess() {
        when(siteRepository.findByContext("hashtagcms")).thenReturn(sampleSite());
        when(subscriberRepository.countByEmailAndSiteIdAndDeletedAtIsNull("news@example.com", 1L)).thenReturn(0L);

        ResponseEntity<?> r = controller.subscribe("news@example.com", 1L, null, null, null, null);
        assertThat(r.getStatusCode().value()).isEqualTo(200);
        verify(subscriberRepository).save(any(Subscriber.class));
    }

    @Test
    void subscribeExistingEmailAnswersLikeANewOne() {
        when(siteRepository.findByContext("hashtagcms")).thenReturn(sampleSite());
        when(subscriberRepository.countByEmailAndSiteIdAndDeletedAtIsNull("news@example.com", 1L)).thenReturn(1L);

        ResponseEntity<?> r = controller.subscribe("news@example.com", 1L, null, null, null, null);
        assertThat(r.getStatusCode().value()).isEqualTo(200);
        @SuppressWarnings("unchecked")
        Map<String, Object> body = (Map<String, Object>) r.getBody();
        // The same answer as a new subscription, so nobody can tell which emails are on the list.
        assertThat(body.get("message")).isEqualTo("Thank you.");
        verify(subscriberRepository, never()).save(any());
    }

    @Test
    void publishAnalyticsDispatchesEvents() {
        ResponseEntity<?> r = controller.publishAnalytics("10", "20", null);
        assertThat(r.getStatusCode().value()).isEqualTo(200);
        verify(eventPublisher, times(2)).publishEvent(any(UserVisitEvent.class));
    }

    @Test
    void healthCheckReturnsOkay() {
        ResponseEntity<Map<String, Object>> r = controller.healthCheck();
        assertThat(r.getStatusCode().value()).isEqualTo(200);
        assertThat(r.getBody()).containsEntry("result", "okay");
    }

    @Test
    void loadModuleAndHookNeedAName() throws Exception {
        ResponseEntity<?> mod = controller.loadModule(null, null, null, null);
        assertThat(mod.getStatusCode().value()).isEqualTo(400);
        assertThat(((Map<?, ?>) mod.getBody()).get("message")).isEqualTo("Module alias is missing");

        ResponseEntity<?> hook = controller.loadHook(null, null, " ", null);
        assertThat(hook.getStatusCode().value()).isEqualTo(400);
        assertThat(((Map<?, ?>) hook.getBody()).get("message")).isEqualTo("Hook alias is missing");
    }

    @Test
    void contactWithBadEmailOrTooLongFieldsIs400() {
        when(siteRepository.findByContext("hashtagcms")).thenReturn(sampleSite());
        assertThat(controller.contact("Alice", "not-an-email", null, "Hi", null, "hashtagcms", null, null, null)
                .getStatusCode().value()).isEqualTo(400);
        assertThat(controller.contact("x".repeat(256), "alice@example.com", null, "Hi", null, "hashtagcms", null, null, null)
                .getStatusCode().value()).isEqualTo(400);
        assertThat(controller.contact("Alice", "alice@example.com", "1".repeat(17), "Hi", null, "hashtagcms", null, null, null)
                .getStatusCode().value()).isEqualTo(400);
        verify(contactRepository, never()).save(any());
    }

    @Test
    void contactCommentHasScriptBlocksRemoved() {
        when(siteRepository.findByContext("hashtagcms")).thenReturn(sampleSite());
        controller.contact("Alice", "alice@example.com", null, "Hello <script>alert(1)</script> there", null, "hashtagcms", null, null, null);
        org.mockito.ArgumentCaptor<Contact> saved = org.mockito.ArgumentCaptor.forClass(Contact.class);
        verify(contactRepository).save(saved.capture());
        assertThat(saved.getValue().getComment()).doesNotContain("script").contains("Hello").contains("there");
    }

    @Test
    void contactFieldsKeepPlainTextOnly() {
        // The admin contacts list shows these values as HTML: a link in the name covered the whole admin page.
        when(siteRepository.findByContext("hashtagcms")).thenReturn(sampleSite());
        controller.contact("<a href=\"https://evil.example\" style=\"position:fixed;inset:0\">Session expired</a>",
                "alice@example.com", null, "Hi <img src=x onerror=\"alert(1)\">there", null, "hashtagcms", null, null, null);
        org.mockito.ArgumentCaptor<Contact> saved = org.mockito.ArgumentCaptor.forClass(Contact.class);
        verify(contactRepository).save(saved.capture());
        assertThat(saved.getValue().getName()).isEqualTo("Session expired");
        assertThat(saved.getValue().getComment()).isEqualTo("Hi there");
    }

    @Test
    void withoutASiteIs400InsteadOfTheFirstSite() {
        when(siteRepository.findAll()).thenReturn(List.of(sampleSite()));
        assertThat(controller.contact("Alice", "alice@example.com", null, "Hi", null, null, null, null, null)
                .getStatusCode().value()).isEqualTo(400);
        assertThat(controller.subscribe("news@example.com", null, null, null, null, null).getStatusCode().value()).isEqualTo(400);
        assertThat(controller.subscribe("news@example.com", null, "unknown-site", null, null, null).getStatusCode().value()).isEqualTo(400);
        verify(contactRepository, never()).save(any());
        verify(subscriberRepository, never()).save(any());
    }

    @Test
    void subscribeWithBadEmailIs400() {
        assertThat(controller.subscribe("a@b", 1L, null, null, null, null).getStatusCode().value()).isEqualTo(400);
        assertThat(controller.subscribe("@example.com", 1L, null, null, null, null).getStatusCode().value()).isEqualTo(400);
        verify(subscriberRepository, never()).save(any());
    }

    @Test
    void publishAnalyticsWithNonIntegerIdsIs422() {
        assertThat(controller.publishAnalytics("abc", null, null).getStatusCode().value()).isEqualTo(422);
        assertThat(controller.publishAnalytics(null, null, Map.of("pageId", "1.5")).getStatusCode().value()).isEqualTo(422);
        assertThat(controller.publishAnalytics(null, null, Map.of("pageId", 7)).getStatusCode().value()).isEqualTo(200);
        verify(eventPublisher, times(1)).publishEvent(any(UserVisitEvent.class));
    }
}
