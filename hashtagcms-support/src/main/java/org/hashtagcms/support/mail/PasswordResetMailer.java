package org.hashtagcms.support.mail;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/**
 * Sends the password-reset e-mail with its link, {@code <base>/password/reset/<token>?email=<email>}. Used by the
 * frontend's password reset and by the API's {@code password/forgot} endpoint.
 *
 * <p>Sent over SMTP when a {@link JavaMailSender} is set up ({@code spring.mail.host}); when there is none, or SMTP
 * fails, through the server's sendmail ({@code htcms.mail.sendmail-path}, default {@code /usr/sbin/sendmail}), as
 * PHP's mail() does. The link is never written to the normal log, which may be shipped: only on a localhost site,
 * and only to the local-only logger, when no mail could be sent.</p>
 */
@Slf4j
@Component
public class PasswordResetMailer {

    /** Not shipped to Graylog/Last9 (same name as LogShipper.LOCAL_ONLY_LOGGER in core). */
    private static final org.slf4j.Logger LOCAL_ONLY = org.slf4j.LoggerFactory.getLogger("org.hashtagcms.localonly.mail");

    private final ObjectProvider<JavaMailSender> mailSender;

    private SendmailSender sendmail = new SendmailSender(SendmailSender.DEFAULT_PATH);

    @Value("${htcms.mail.sendmail-path:" + SendmailSender.DEFAULT_PATH + "}")
    void setSendmailPath(String path) {
        this.sendmail = new SendmailSender(path);
    }

    void setSendmail(SendmailSender sendmail) {
        this.sendmail = sendmail;
    }

    /** Token lifetime in minutes (Laravel default: 60), for the e-mail text. */
    @Value("${htcms.security.password-reset.expire-minutes:60}")
    private long expireMinutes = 60;

    /** From-address for the reset e-mail. */
    @Value("${htcms.security.password-reset.from:no-reply@hashtagcms.local}")
    private String fromAddress = "no-reply@hashtagcms.local";

    /**
     * Absolute base URL for building the reset link (e.g. {@code https://www.example.com/hashtag-cms}). Must be set
     * in production. When blank, the caller's own base URL is used only when it is localhost (development); for any
     * other host no link is sent, because the Host header is attacker-controlled and would let anyone send a real
     * reset link that points to their site.
     */
    @Value("${htcms.security.password-reset.base-url:}")
    private String baseUrl = "";

    /**
     * {@code htcms.mail.async} (default true): {@link #sendLater} hands the e-mail to a virtual
     * thread and the request answers at once, without waiting for SMTP or sendmail. It also
     * makes "a real account" and "no such account" take the same time to answer.
     */
    @Value("${htcms.mail.async:true}")
    private boolean async = true;

    private final java.util.concurrent.ExecutorService mailThreads =
            java.util.concurrent.Executors.newThreadPerTaskExecutor(Thread.ofVirtual().name("htcms-mail-", 0).factory());

    public PasswordResetMailer(ObjectProvider<JavaMailSender> mailSender) {
        this.mailSender = mailSender;
    }

    void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    /**
     * Sends the link for {@code token} to {@code email}.
     *
     * @param requestBaseUrl the caller's own base URL, used only when no base URL is configured and it is localhost;
     *                       may be null
     * @return false when no link could be built (no base URL configured)
     */
    void setAsync(boolean async) {
        this.async = async;
    }

    /**
     * Sends the reset e-mail without making the caller wait (when {@code htcms.mail.async} is on);
     * the outcome is logged as with {@link #send}. Only plain values go to the mail thread, never
     * the request, so it is safe after the response has been sent.
     */
    public void sendLater(String email, String token, String requestBaseUrl) {
        sendLater(email, token, requestBaseUrl, DEFAULT_RESET_PATH);
    }

    /**
     * As {@link #sendLater(String, String, String)}, with the link's path before the token: {@code /password/reset/}
     * for the website, {@code <admin prefix>/password/reset/} for the admin panel.
     */
    public void sendLater(String email, String token, String requestBaseUrl, String resetPath) {
        if (async) {
            try {
                mailThreads.execute(() -> {
                    try {
                        send(email, token, requestBaseUrl, resetPath);
                    } catch (RuntimeException e) {
                        log.error("Password reset e-mail to {} failed: {}", email, e.getMessage());
                    }
                });
                return;
            } catch (java.util.concurrent.RejectedExecutionException shuttingDown) {
                // fall through: send it now
            }
        }
        send(email, token, requestBaseUrl, resetPath);
    }

    /** Lets e-mails already handed over finish (up to 10 seconds) when the application stops. */
    @jakarta.annotation.PreDestroy
    void finishPendingMail() throws InterruptedException {
        mailThreads.shutdown();
        if (!mailThreads.awaitTermination(10, java.util.concurrent.TimeUnit.SECONDS)) {
            log.warn("Stopping with password reset e-mails still being sent.");
        }
    }

    public boolean send(String email, String token, String requestBaseUrl) {
        return send(email, token, requestBaseUrl, DEFAULT_RESET_PATH);
    }

    /** The website's reset page; the admin panel passes its own. */
    public static final String DEFAULT_RESET_PATH = "/password/reset/";

    public boolean send(String email, String token, String requestBaseUrl, String resetPath) {
        String base = resolveBase(requestBaseUrl);
        if (base == null) {
            log.error("Password reset link for {} NOT sent: set htcms.security.password-reset.base-url "
                    + "(HTCMS_SECURITY_PASSWORD_RESET_BASE_URL) to the site's public URL. The request host is "
                    + "only trusted for localhost.", email);
            return false;
        }
        String link = base + resetPath + token + "?email="
                + java.net.URLEncoder.encode(email, java.nio.charset.StandardCharsets.UTF_8);
        SimpleMailMessage msg = new SimpleMailMessage();
        msg.setFrom(fromAddress);
        msg.setTo(email);
        msg.setSubject("Reset your password");
        msg.setText("You requested a password reset.\n\nReset your password using the link below "
                + "(valid for " + expireMinutes + " minutes):\n\n" + link
                + "\n\nIf you did not request this, you can ignore this e-mail.");

        // 1. SMTP (spring.mail.*), when it is set up.
        JavaMailSender sender = mailSender.getIfAvailable();
        if (sender != null) {
            try {
                sender.send(msg);
                log.info("Password reset e-mail sent to {}", email);
                return true;
            } catch (Exception e) {
                log.error("Password reset e-mail to {} could not be sent over SMTP: {}", email, e.getMessage());
            }
        }
        // 2. The server's sendmail, as PHP's mail() does when SMTP is not set up.
        if (sendmail.send(msg)) {
            log.info("Password reset e-mail sent to {} through {}", email, sendmail.path());
            return true;
        }
        // 3. Not sent. The link is a key to the account, so it never goes into the normal (shipped) log. On a
        // localhost site only, a developer without mail can read it from the local-only log.
        if (isLoopback(base)) {
            LOCAL_ONLY.warn("Password reset link for {} (no mail could be sent, localhost only): {}", email, link);
        }
        log.error("Password reset e-mail to {} NOT sent: set spring.mail.host (SPRING_MAIL_HOST) or install sendmail "
                + "({}).", email, sendmail.path());
        return false;
    }

    public String resolveBase(String requestBaseUrl) {
        if (baseUrl != null && !baseUrl.isBlank()) {
            return baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        }
        return isLoopback(requestBaseUrl) ? requestBaseUrl : null;
    }

    public static boolean isLoopback(String url) {
        if (url == null || url.isBlank()) {
            return false;
        }
        try {
            String host = java.net.URI.create(url).getHost();
            return host != null && (host.equalsIgnoreCase("localhost") || host.equals("127.0.0.1")
                    || host.equals("[::1]") || host.equals("::1"));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
