package org.hashtagcms.frontend.service;

import org.hashtagcms.api.gateway.UserGateway;
import org.hashtagcms.support.mail.PasswordResetMailer;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/**
 * The password-reset service hands tokens and resets to the user gateway (tested in DatabaseUserGatewayTest) and the
 * e-mail to the mailer (tested in PasswordResetMailerTest).
 */
class PasswordResetServiceTest {

    private final UserGateway userGateway = mock(UserGateway.class);
    private final PasswordResetMailer mailer = mock(PasswordResetMailer.class);
    private final PasswordResetService service = new PasswordResetService(userGateway, mailer);

    @Test
    void tokensAndResetsGoThroughTheUserGateway() {
        when(userGateway.createPasswordResetToken("u@test.com")).thenReturn(Optional.of("tok"));
        when(userGateway.createPasswordResetToken("nobody@test.com")).thenReturn(Optional.empty());
        when(userGateway.resetPassword("u@test.com", "tok", "newSecret")).thenReturn(UserGateway.PasswordResetResult.EXPIRED);
        assertThat(service.createToken("u@test.com")).isEqualTo("tok");
        assertThat(service.createToken("nobody@test.com")).isNull();
        assertThat(service.reset("u@test.com", "tok", "newSecret")).isEqualTo(PasswordResetService.ResetResult.EXPIRED);
    }

    @Test
    void theLinkIsSentByTheMailer() {
        service.sendResetLink("u@test.com", "tok", "http://localhost:8082");
        verify(mailer).sendLater("u@test.com", "tok", "http://localhost:8082");
    }
}
