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
import org.springframework.test.util.ReflectionTestUtils;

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
        ReflectionTestUtils.setField(controller, "defaultSiteContext", "hashtagcms");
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
    void subscribeExistingEmailReturnsFriendlyMessage() {
        when(siteRepository.findByContext("hashtagcms")).thenReturn(sampleSite());
        when(subscriberRepository.countByEmailAndSiteIdAndDeletedAtIsNull("news@example.com", 1L)).thenReturn(1L);

        ResponseEntity<?> r = controller.subscribe("news@example.com", 1L, null, null, null, null);
        assertThat(r.getStatusCode().value()).isEqualTo(200);
        @SuppressWarnings("unchecked")
        Map<String, Object> body = (Map<String, Object>) r.getBody();
        assertThat(body.get("message").toString()).contains("already subscribed");
        verify(subscriberRepository, never()).save(any());
    }

    @Test
    void publishAnalyticsDispatchesEvents() {
        ResponseEntity<?> r = controller.publishAnalytics(10L, 20L, null);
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
    void serviceStubsReturnExpectedMessage() {
        ResponseEntity<Map<String, Object>> mod = controller.loadModule();
        assertThat(mod.getStatusCode().value()).isEqualTo(200);
        assertThat(mod.getBody().get("result").toString()).contains("will be available");

        ResponseEntity<Map<String, Object>> hook = controller.loadHook();
        assertThat(hook.getStatusCode().value()).isEqualTo(200);
        assertThat(hook.getBody().get("result").toString()).contains("will be available");
    }
}
