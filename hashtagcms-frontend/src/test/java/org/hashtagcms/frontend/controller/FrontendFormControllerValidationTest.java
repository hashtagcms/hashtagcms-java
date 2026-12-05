package org.hashtagcms.frontend.controller;

import org.hashtagcms.api.gateway.InteractionGateway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.ResponseEntity;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Contact and newsletter forms validate like PHP CommonLogic and remove script blocks before storing. */
class FrontendFormControllerValidationTest {

    private InteractionGateway gateway;
    private FrontendFormController controller;

    @BeforeEach
    void setUp() {
        gateway = mock(InteractionGateway.class);
        controller = new FrontendFormController(gateway, new org.hashtagcms.frontend.web.SiteResolver(mock(org.hashtagcms.api.gateway.ContentGateway.class), "", ""));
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
        verify(gateway, never()).saveContact(any(), any(), any(), any(), any());
    }

    @Test
    void validContactIsSavedWithoutScriptBlocks() {
        ResponseEntity<?> r = controller.contact("Alice", "alice@example.com", null, "Hi <script>alert(1)</script>!");
        assertThat(r.getStatusCode().value()).isEqualTo(200);
        assertThat(body(r)).containsEntry("success", true);
        ArgumentCaptor<String> comment = ArgumentCaptor.forClass(String.class);
        verify(gateway).saveContact(any(), eq("Alice"), eq("alice@example.com"), any(), comment.capture());
        assertThat(comment.getValue()).doesNotContain("script").startsWith("Hi");
    }

    @Test
    void invalidNewsletterEmailIs422() {
        assertThat(controller.newsletter("not-an-email").getStatusCode().value()).isEqualTo(422);
        assertThat(controller.subscribe(null).getStatusCode().value()).isEqualTo(422);
        verify(gateway, never()).subscribe(any(), any());
    }

    @Test
    void newsletterAnswersLikeANewSignUp() {
        // A repeat sign-up is not an error for the gateway, so the answer is the same (see DatabaseInteractionGatewayTest).
        ResponseEntity<?> r = controller.newsletter("news@example.com");
        assertThat(r.getStatusCode().value()).isEqualTo(200);
        // PHP replaces "already subscribed" with the thank-you, so the form does not reveal who is subscribed.
        assertThat(body(r)).containsEntry("success", true).containsEntry("status", 200)
                .containsEntry("message", "Thank you! You have been subscribed to our newsletter.");
        verify(gateway).subscribe(any(), eq("news@example.com"));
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
