package org.hashtagcms.frontend.service;

import org.hashtagcms.api.gateway.UserGateway;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;


/**
 * Password-reset flow — Java counterpart of the Laravel {@code Password} broker used by
 * the PHP {@code PasswordController}. Tokens are stored (bcrypt-hashed, like Laravel)
 * in {@code password_reset_tokens} keyed by email, expire after a configurable window,
 * and are single-use.
 *
 * <p>The reset link is delivered by e-mail when a {@link JavaMailSender} is available
 * (i.e. {@code spring.mail.host} is configured); otherwise it is logged, so the flow is
 * still exercisable in development without an SMTP server.</p>
 */
@Slf4j
@Service
public class PasswordResetService {

    private final UserGateway userGateway;
    private final ObjectProvider<JavaMailSender> mailSender;

    /** Token lifetime in minutes (Laravel default: 60), for the e-mail text; the user gateway enforces it. */
    @Value("${htcms.security.password-reset.expire-minutes:60}")
    private long expireMinutes;

    /** From-address for the reset e-mail. */
    @Value("${htcms.security.password-reset.from:no-reply@hashtagcms.local}")
    private String fromAddress;

    /**
     * Absolute base URL for building the reset link (e.g. {@code https://www.example.com/hashtag-cms}).
     * Must be set in production. When blank, the request's own host is used only for
     * localhost (development); for any other host no link is sent, because the Host header is
     * attacker-controlled and would let anyone send a real reset link that points to their site.
     */
    @Value("${htcms.security.password-reset.base-url:}")
    private String baseUrl;

    public PasswordResetService(UserGateway userGateway, ObjectProvider<JavaMailSender> mailSender) {
        this.userGateway = userGateway;
        this.mailSender = mailSender;
    }

    public boolean userExists(String email) {
        return userGateway.emailExists(email);
    }

    /** A new reset token for the email, replacing any earlier one; {@code null} when no account uses the email. */
    public String createToken(String email) {
        return userGateway.createPasswordResetToken(email).orElse(null);
    }

    public void sendResetLink(String email, String token, String requestBaseUrl) {
        String base = resolveBase(requestBaseUrl);
        if (base == null) {
            log.error("Password reset link for {} NOT sent: set htcms.security.password-reset.base-url "
                    + "(HTCMS_SECURITY_PASSWORD_RESET_BASE_URL) to the site's public URL. The request host is "
                    + "only trusted for localhost.", email);
            return;
        }
        String link = base + "/password/reset/" + token + "?email=" +
                java.net.URLEncoder.encode(email, java.nio.charset.StandardCharsets.UTF_8);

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
                return;
            } catch (Exception e) {
                log.error("Failed to send password reset e-mail to {}: {}", email, e.getMessage());
            }
        }
        // Dev fallback: no mail sender configured (or send failed).
        log.warn("Password reset link for {} (no mail sender configured): {}", email, link);
    }

    /** The configured base URL, else the request's base URL when it is a loopback host, else null. */
    String resolveBase(String requestBaseUrl) {
        if (baseUrl != null && !baseUrl.isBlank()) {
            return baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        }
        return isLoopback(requestBaseUrl) ? requestBaseUrl : null;
    }

    static boolean isLoopback(String url) {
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

    /**
     * Verifies the token for {@code email} and, if valid and unexpired, sets the new
     * password and consumes the token. Returns a result flag mirroring Laravel's broker
     * outcomes.
     */
    public ResetResult reset(String email, String token, String newPassword) {
        return ResetResult.valueOf(userGateway.resetPassword(email, token, newPassword).name());
    }

    public enum ResetResult { SUCCESS, INVALID_USER, INVALID_TOKEN, EXPIRED }
}
