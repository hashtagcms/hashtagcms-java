package org.hashtagcms.support.mail;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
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
        m.setSendmail(new SendmailSender("/nonexistent/sendmail"));
        return m;
    }

    @Test
    void aFailedSendIsReportedAndFallsBackToSendmail() {
        doThrow(new org.springframework.mail.MailSendException("SMTP down")).when(sender).send(any(SimpleMailMessage.class));
        PasswordResetMailer m = mailer("https://www.site.test");
        assertThat(m.send("u@test.com", "tok", null)).isFalse();

        SendmailSender sendmail = mock(SendmailSender.class);
        when(sendmail.send(any())).thenReturn(true);
        m.setSendmail(sendmail);
        assertThat(m.send("u@test.com", "tok", null)).isTrue();
        verify(sendmail).send(argThat(msg -> msg.getText().contains("https://www.site.test/password/reset/tok")));
    }

    @Test
    @SuppressWarnings("unchecked")
    void withoutSmtpTheLinkIsNeverInTheShippedLog() {
        ObjectProvider<JavaMailSender> none = mock(ObjectProvider.class);
        PasswordResetMailer m = new PasswordResetMailer(none);
        m.setBaseUrl("https://www.site.test");
        m.setSendmail(new SendmailSender("/nonexistent/sendmail"));

        ch.qos.logback.classic.Logger shipped = (ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger(PasswordResetMailer.class);
        ch.qos.logback.core.read.ListAppender<ch.qos.logback.classic.spi.ILoggingEvent> seen = new ch.qos.logback.core.read.ListAppender<>();
        seen.start();
        shipped.addAppender(seen);
        try {
            assertThat(m.send("u@test.com", "secret-token", null)).isFalse();
        } finally {
            shipped.detachAppender(seen);
        }
        assertThat(seen.list).isNotEmpty().noneMatch(e -> e.getFormattedMessage().contains("secret-token"));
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

    @Test
    void sendLaterAnswersAtOnceAndSendsOnAnotherThread() throws Exception {
        java.util.concurrent.CountDownLatch release = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch sent = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.atomic.AtomicReference<Thread> on = new java.util.concurrent.atomic.AtomicReference<>();
        doAnswer(inv -> {
            on.set(Thread.currentThread());
            release.await(); // a slow SMTP server
            sent.countDown();
            return null;
        }).when(sender).send(any(SimpleMailMessage.class));
        PasswordResetMailer m = mailer("https://www.site.test");

        long started = System.nanoTime();
        m.sendLater("u@test.com", "tok", null);
        assertThat(java.time.Duration.ofNanos(System.nanoTime() - started)).isLessThan(java.time.Duration.ofSeconds(2));
        release.countDown();
        assertThat(sent.await(5, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
        assertThat(on.get()).isNotSameAs(Thread.currentThread());
        assertThat(on.get().isVirtual()).isTrue();
    }

    @Test
    void sendLaterSendsInlineWhenAsyncIsOff() {
        PasswordResetMailer m = mailer("https://www.site.test");
        m.setAsync(false);
        m.sendLater("u@test.com", "tok", null);
        verify(sender).send(any(SimpleMailMessage.class));
    }
}
