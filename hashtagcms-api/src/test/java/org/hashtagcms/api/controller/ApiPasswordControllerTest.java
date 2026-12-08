package org.hashtagcms.api.controller;

import org.hashtagcms.api.gateway.UserGateway;
import org.hashtagcms.support.mail.PasswordResetMailer;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** password/forgot hands the token only to a trusted frontend; otherwise the API e-mails the link itself. */
class ApiPasswordControllerTest {

    private final UserGateway users = mock(UserGateway.class);
    private final PasswordResetMailer mailer = mock(PasswordResetMailer.class);
    private final ApiPasswordController controller = new ApiPasswordController(users, mailer, "secret");

    private static MockHttpServletRequest trusted() {
        MockHttpServletRequest r = new MockHttpServletRequest();
        r.addHeader("X-Htcms-Internal-Key", "secret");
        return r;
    }

    @Test
    void aTrustedFrontendGetsTheTokenAndNoMailIsSent() {
        when(users.createPasswordResetToken("u@test.com")).thenReturn(Optional.of("tok"));
        ResponseEntity<?> r = controller.forgot(Map.of("email", "u@test.com"), trusted());
        assertThat(r.getStatusCode().value()).isEqualTo(200);
        assertThat(body(r)).containsEntry("token", "tok");
        verifyNoInteractions(mailer);
    }

    @Test
    void anyOtherCallerGetsTheLinkByMailAndNeverTheToken() {
        when(users.createPasswordResetToken("u@test.com")).thenReturn(Optional.of("tok"));
        when(mailer.send("u@test.com", "tok", null)).thenReturn(true);
        MockHttpServletRequest wrongKey = new MockHttpServletRequest();
        wrongKey.addHeader("X-Htcms-Internal-Key", "guess");
        ResponseEntity<?> r = controller.forgot(Map.of("email", "u@test.com"), wrongKey);
        assertThat(r.getStatusCode().value()).isEqualTo(200);
        assertThat(body(r)).doesNotContainKey("token");
        verify(mailer).sendLater("u@test.com", "tok", null);
    }

    @Test
    void aStrangerGetsTheSameAnswerForARegisteredAndAnUnknownEmail() {
        when(users.createPasswordResetToken("u@test.com")).thenReturn(Optional.of("tok"));
        when(users.createPasswordResetToken("nobody@test.com")).thenReturn(Optional.empty());
        when(mailer.send("u@test.com", "tok", null)).thenReturn(true);
        ResponseEntity<?> known = controller.forgot(Map.of("email", "u@test.com"), new MockHttpServletRequest());
        ResponseEntity<?> unknown = controller.forgot(Map.of("email", "nobody@test.com"), new MockHttpServletRequest());
        assertThat(unknown.getStatusCode().value()).isEqualTo(200);
        assertThat(body(unknown)).isEqualTo(body(known)).containsEntry("message", ApiPasswordController.MAYBE_SENT);

        when(users.resetPassword("nobody@test.com", "t", "secret1")).thenReturn(UserGateway.PasswordResetResult.INVALID_USER);
        Map<String, Object> reset = Map.of("email", "nobody@test.com", "token", "t", "password", "secret1", "password_confirmation", "secret1");
        assertThat(body(controller.reset(reset, new MockHttpServletRequest()))).containsEntry("status", "INVALID_TOKEN");
        assertThat(body(controller.reset(reset, trusted()))).containsEntry("status", "INVALID_USER");
    }

    @Test
    void aTrustedFrontendIsToldAboutNoAccountAndABadEmailIs422() {
        when(users.createPasswordResetToken(any())).thenReturn(Optional.empty());
        assertThat(controller.forgot(Map.of("email", "nobody@test.com"), trusted()).getStatusCode().value()).isEqualTo(422);
        assertThat(controller.forgot(Map.of("email", "not-an-email"), trusted()).getStatusCode().value()).isEqualTo(422);
        assertThat(controller.forgot(null, trusted()).getStatusCode().value()).isEqualTo(422);
    }

    @Test
    void aMailFailureGetsTheSameAnswerAsAnUnknownEmail() {
        when(users.createPasswordResetToken("u@test.com")).thenReturn(Optional.of("tok"));
        when(users.createPasswordResetToken("nobody@test.com")).thenReturn(Optional.empty());
        when(mailer.send(any(), any(), any())).thenReturn(false);
        ResponseEntity<?> known = controller.forgot(Map.of("email", "u@test.com"), new MockHttpServletRequest());
        ResponseEntity<?> unknown = controller.forgot(Map.of("email", "nobody@test.com"), new MockHttpServletRequest());
        assertThat(known.getStatusCode().value()).isEqualTo(200);
        assertThat(known.getBody()).isEqualTo(unknown.getBody());
    }

    @Test
    void resetSetsThePasswordOrSaysWhy() {
        when(users.resetPassword("u@test.com", "tok", "secret1")).thenReturn(UserGateway.PasswordResetResult.SUCCESS);
        when(users.resetPassword("u@test.com", "old", "secret1")).thenReturn(UserGateway.PasswordResetResult.EXPIRED);
        Map<String, Object> ok = Map.of("email", "u@test.com", "token", "tok", "password", "secret1", "password_confirmation", "secret1");
        assertThat(controller.reset(ok, new MockHttpServletRequest()).getStatusCode().value()).isEqualTo(200);

        ResponseEntity<?> expired = controller.reset(Map.of("email", "u@test.com", "token", "old", "password", "secret1",
                "password_confirmation", "secret1"), new MockHttpServletRequest());
        assertThat(expired.getStatusCode().value()).isEqualTo(422);
        assertThat(body(expired)).containsEntry("status", "EXPIRED");

        ResponseEntity<?> mismatch = controller.reset(Map.of("email", "u@test.com", "token", "tok", "password", "secret1",
                "password_confirmation", "other1"), new MockHttpServletRequest());
        assertThat(mismatch.getStatusCode().value()).isEqualTo(422);
        verify(users, times(2)).resetPassword(any(), any(), any());
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> body(ResponseEntity<?> r) {
        return (Map<String, Object>) r.getBody();
    }
}
