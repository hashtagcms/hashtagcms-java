package org.hashtagcms.frontend.service;

import org.hashtagcms.api.gateway.UserGateway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * The password-reset service: it hands tokens and resets to the user gateway (tested in DatabaseUserGatewayTest)
 * and builds the reset link only from a trusted base URL.
 */
class PasswordResetServiceTest {

    private UserGateway userGateway;
    private PasswordResetService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        userGateway = mock(UserGateway.class);
        ObjectProvider<JavaMailSender> mailProvider = mock(ObjectProvider.class);
        when(mailProvider.getIfAvailable()).thenReturn(null); // dev fallback (logs link)
        service = new PasswordResetService(userGateway, mailProvider);
        ReflectionTestUtils.setField(service, "expireMinutes", 60L);
        ReflectionTestUtils.setField(service, "fromAddress", "no-reply@test");
        ReflectionTestUtils.setField(service, "baseUrl", "");
    }

    @Test
    void tokensAndResetsGoThroughTheUserGateway() {
        when(userGateway.createPasswordResetToken("u@test.com")).thenReturn(Optional.of("tok"));
        when(userGateway.resetPassword("u@test.com", "tok", "newSecret")).thenReturn(UserGateway.PasswordResetResult.EXPIRED);
        assertThat(service.createToken("u@test.com")).isEqualTo("tok");
        assertThat(service.createToken("nobody@test.com")).isNull();
        assertThat(service.reset("u@test.com", "tok", "newSecret")).isEqualTo(PasswordResetService.ResetResult.EXPIRED);
    }

    // ── Host header poisoning (reset link must not follow an attacker's Host header) ──

    @Test
    @SuppressWarnings("unchecked")
    void resetLinkIsNotSentToAnUntrustedRequestHostWhenBaseUrlIsUnset() {
        JavaMailSender sender = mock(JavaMailSender.class);
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(sender);
        PasswordResetService s = new PasswordResetService(userGateway, provider);
        ReflectionTestUtils.setField(s, "expireMinutes", 60L);
        ReflectionTestUtils.setField(s, "fromAddress", "no-reply@test");
        ReflectionTestUtils.setField(s, "baseUrl", "");

        s.sendResetLink("admin@test.com", "tok", "https://evil.example");

        verifyNoInteractions(sender);
    }

    @Test
    @SuppressWarnings("unchecked")
    void resetLinkUsesConfiguredBaseUrlNotTheRequestHost() {
        JavaMailSender sender = mock(JavaMailSender.class);
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(sender);
        PasswordResetService s = new PasswordResetService(userGateway, provider);
        ReflectionTestUtils.setField(s, "expireMinutes", 60L);
        ReflectionTestUtils.setField(s, "fromAddress", "no-reply@test");
        ReflectionTestUtils.setField(s, "baseUrl", "https://www.site.test/cms/");

        s.sendResetLink("admin@test.com", "tok", "https://evil.example");

        verify(sender).send(argThat((org.springframework.mail.SimpleMailMessage m) ->
                m.getText().contains("https://www.site.test/cms/password/reset/tok")
                        && !m.getText().contains("evil.example")));
    }

    @Test
    void requestHostIsTrustedOnlyForLocalhost() {
        assertThat(service.resolveBase("http://localhost:8082/hashtag-cms")).isEqualTo("http://localhost:8082/hashtag-cms");
        assertThat(service.resolveBase("http://127.0.0.1:8082")).isEqualTo("http://127.0.0.1:8082");
        assertThat(service.resolveBase("https://evil.example")).isNull();
        assertThat(service.resolveBase("https://localhost.evil.example")).isNull();
    }
}
