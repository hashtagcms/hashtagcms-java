package org.hashtagcms.frontend.controller;

import org.hashtagcms.api.gateway.InteractionGateway;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * FrontendFormController.saveComment: the post-save redirect must stay same-origin.
 * The Referer header is attacker-controlled on a cross-site form POST, so trusting it
 * unchecked is an open redirect.
 */
class FrontendFormControllerRedirectTest {

    private FrontendFormController controller() {
        InteractionGateway gateway = mock(InteractionGateway.class);
        org.mockito.Mockito.when(gateway.saveComment(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any())).thenReturn(new InteractionGateway.CommentResult(1L, null, 1L));
        return new FrontendFormController(gateway, new org.hashtagcms.frontend.web.SiteResolver(mock(org.hashtagcms.api.gateway.ContentGateway.class), "", ""));
    }

    private static MockHttpServletRequest request(String referer) {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setScheme("https");
        req.setServerName("example.com");
        req.setServerPort(443);
        if (referer != null) {
            req.addHeader("referer", referer);
        }
        return req;
    }

    @Test
    void sameOriginRefererIsHonored() {
        Object view = controller().saveComment("n", "e@x.com", "hi", 1L, null, null, request("https://example.com/blog/post-1"), new org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap());
        assertThat(view).isEqualTo("redirect:https://example.com/blog/post-1");
    }

    @Test
    void crossOriginRefererFallsBackToHome() {
        Object view = controller().saveComment("n", "e@x.com", "hi", 1L, null, null, request("https://evil.example/phishing"), new org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap());
        assertThat(view).isEqualTo("redirect:/");
    }

    @Test
    void missingRefererFallsBackToHome() {
        Object view = controller().saveComment("n", "e@x.com", "hi", 1L, null, null, request(null), new org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap());
        assertThat(view).isEqualTo("redirect:/");
    }

    @Test
    void differentPortIsTreatedAsCrossOrigin() {
        Object view = controller().saveComment("n", "e@x.com", "hi", 1L, null, null, request("https://example.com:8443/somewhere"), new org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap());
        assertThat(view).isEqualTo("redirect:/");
    }

    @Test
    @SuppressWarnings("unchecked")
    void ajaxCommentGetsJsonAndInvalidIs400() {
        MockHttpServletRequest req = request(null);
        req.addHeader("X-Requested-With", "XMLHttpRequest");
        Object ok = controller().saveComment("n", "e@x.com", "hi", 1L, 2L, null, req,
                new org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap());
        org.springframework.http.ResponseEntity<?> r = (org.springframework.http.ResponseEntity<?>) ok;
        assertThat(r.getStatusCode().value()).isEqualTo(200);
        assertThat((java.util.Map<String, Object>) r.getBody()).containsKeys("success", "message", "data", "count")
                .containsEntry("message", "Comment has been posted.");

        r = (org.springframework.http.ResponseEntity<?>) controller().saveComment("", "bad", "", 1L, 2L, null, req,
                new org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap());
        assertThat(r.getStatusCode().value()).isEqualTo(400);
        assertThat((java.util.Map<String, Object>) r.getBody()).containsEntry("success", false).containsKey("errors");
    }
}
