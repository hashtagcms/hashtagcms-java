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
 * <p>The link is delivered by e-mail when a {@link JavaMailSender} is available ({@code spring.mail.host} is set);
 * otherwise it is logged, so the flow can be tried in development without an SMTP server.</p>
 */
@Slf4j
@Component
public class PasswordResetMailer {

    private final ObjectProvider<JavaMailSender> mailSender;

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
    public boolean send(String email, String token, String requestBaseUrl) {
        String base = resolveBase(requestBaseUrl);
        if (base == null) {
            log.error("Password reset link for {} NOT sent: set htcms.security.password-reset.base-url "
                    + "(HTCMS_SECURITY_PASSWORD_RESET_BASE_URL) to the site's public URL. The request host is "
                    + "only trusted for localhost.", email);
            return false;
        }
        String link = base + "/password/reset/" + token + "?email="
                + java.net.URLEncoder.encode(email, java.nio.charset.StandardCharsets.UTF_8);

        JavaMailSender sender = mailSender.getIfAvailable();
        if (sender != null) {
            try {
                SimpleMailMessage msg = new SimpleMailMessage();
                msg.setFrom(fromAddress);
                msg.setTo(email);
                msg.setSubject("Reset your password");
                msg.setText("You requested a password reset.\n\nReset your password using the link below "
                        + "(valid for " + expireMinutes + " minutes):\n\n" + link
                        + "\n\nIf you did not request this, you can ignore this e-mail.");
                sender.send(msg);
                log.info("Password reset e-mail sent to {}", email);
                return true;
            } catch (Exception e) {
                log.error("Failed to send password reset e-mail to {}: {}", email, e.getMessage());
            }
        }
        // Dev fallback: no mail sender configured (or send failed).
        log.warn("Password reset link for {} (no mail sender configured): {}", email, link);
        return true;
    }

    /** The configured base URL, else the request's base URL when it is a loopback host, else null. */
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
