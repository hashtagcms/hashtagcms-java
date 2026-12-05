package org.hashtagcms.support.mail;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

/** The reset link is built only from a trusted base URL, never from an attacker's Host header. */
class PasswordResetMailerTest {

    private final JavaMailSender sender = mock(JavaMailSender.class);

    @SuppressWarnings("unchecked")
    private PasswordResetMailer mailer(String baseUrl) {
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(sender);
        PasswordResetMailer m = new PasswordResetMailer(provider);
        m.setBaseUrl(baseUrl);
        return m;
    }

    @Test
    void noLinkIsSentToAnUntrustedRequestHostWhenBaseUrlIsUnset() {
        assertThat(mailer("").send("admin@test.com", "tok", "https://evil.example")).isFalse();
        verifyNoInteractions(sender);
    }

    @Test
    void theLinkUsesTheConfiguredBaseUrlNotTheRequestHost() {
        assertThat(mailer("https://www.site.test/cms/").send("admin@test.com", "tok", "https://evil.example")).isTrue();
        verify(sender).send(argThat((SimpleMailMessage m) ->
                m.getText().contains("https://www.site.test/cms/password/reset/tok?email=admin%40test.com")
                        && !m.getText().contains("evil.example")));
    }

    @Test
    void theRequestHostIsTrustedOnlyForLocalhost() {
        PasswordResetMailer m = mailer("");
        assertThat(m.resolveBase("http://localhost:8082/hashtag-cms")).isEqualTo("http://localhost:8082/hashtag-cms");
        assertThat(m.resolveBase("http://127.0.0.1:8082")).isEqualTo("http://127.0.0.1:8082");
        assertThat(m.resolveBase("https://evil.example")).isNull();
        assertThat(m.resolveBase("https://localhost.evil.example")).isNull();
        assertThat(m.resolveBase(null)).isNull();
    }
}
