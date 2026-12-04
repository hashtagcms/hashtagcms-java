package org.hashtagcms.frontend.controller;

import org.hashtagcms.core.repo.jparepos.CommentRepository;
import org.hashtagcms.core.repo.jparepos.ContactRepository;
import org.hashtagcms.core.repo.jparepos.SiteRepository;
import org.hashtagcms.core.repo.jparepos.SubscriberRepository;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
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
        return new FrontendFormController(
                mock(ContactRepository.class), mock(SubscriberRepository.class),
                mock(CommentRepository.class), mock(SiteRepository.class), mock(JdbcTemplate.class));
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
        String view = controller().saveComment("n", "e@x.com", "hi", 1L, null,
                request("https://example.com/blog/post-1"));
        assertThat(view).isEqualTo("redirect:https://example.com/blog/post-1");
    }

    @Test
    void crossOriginRefererFallsBackToHome() {
        String view = controller().saveComment("n", "e@x.com", "hi", 1L, null,
                request("https://evil.example/phishing"));
        assertThat(view).isEqualTo("redirect:/");
    }

    @Test
    void missingRefererFallsBackToHome() {
        String view = controller().saveComment("n", "e@x.com", "hi", 1L, null, request(null));
        assertThat(view).isEqualTo("redirect:/");
    }

    @Test
    void differentPortIsTreatedAsCrossOrigin() {
        String view = controller().saveComment("n", "e@x.com", "hi", 1L, null,
                request("https://example.com:8443/somewhere"));
        assertThat(view).isEqualTo("redirect:/");
    }
}
