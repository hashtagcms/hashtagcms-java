package org.hashtagcms.frontend.service;

import org.hashtagcms.core.model.User;
import org.hashtagcms.core.repo.jparepos.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Optional;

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

    private final JdbcTemplate jdbcTemplate;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final ObjectProvider<JavaMailSender> mailSender;

    /** Token lifetime in minutes (Laravel default: 60). */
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

    private static final SecureRandom RANDOM = new SecureRandom();

    public PasswordResetService(JdbcTemplate jdbcTemplate,
                                UserRepository userRepository,
                                PasswordEncoder passwordEncoder,
                                ObjectProvider<JavaMailSender> mailSender) {
        this.jdbcTemplate = jdbcTemplate;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.mailSender = mailSender;
    }

    /** Whether a user exists for this email (broker's "we can't find that user" check). */
    public boolean userExists(String email) {
        return email != null && userRepository.getUserByEmail(email).isPresent();
    }

    /**
     * Creates (or replaces) a reset token for {@code email}, persists its bcrypt hash,
     * and returns the plain token to embed in the e-mailed link.
     */
    public String createToken(String email) {
        byte[] buf = new byte[48];
        RANDOM.nextBytes(buf);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(buf);
        String hashed = passwordEncoder.encode(token);
        // One active token per email (PK is email): replace any existing row.
        jdbcTemplate.update("DELETE FROM password_reset_tokens WHERE email = ?", email);
        jdbcTemplate.update("INSERT INTO password_reset_tokens (email, token, created_at) VALUES (?, ?, ?)",
                email, hashed, Timestamp.valueOf(LocalDateTime.now()));
        return token;
    }

    /** Builds the reset URL and delivers it (e-mail if configured, else logs it). */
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
        if (email == null || token == null) return ResetResult.INVALID_TOKEN;
        Optional<User> userOpt = userRepository.getUserByEmail(email);
        if (userOpt.isEmpty()) return ResetResult.INVALID_USER;

        var rows = jdbcTemplate.query(
                "SELECT token, created_at FROM password_reset_tokens WHERE email = ?",
                (rs, n) -> new Object[]{rs.getString("token"), rs.getTimestamp("created_at")}, email);
        if (rows.isEmpty()) return ResetResult.INVALID_TOKEN;

        String storedHash = (String) rows.get(0)[0];
        Timestamp createdAt = (Timestamp) rows.get(0)[1];
        if (createdAt != null && createdAt.toLocalDateTime().plusMinutes(expireMinutes).isBefore(LocalDateTime.now())) {
            jdbcTemplate.update("DELETE FROM password_reset_tokens WHERE email = ?", email);
            return ResetResult.EXPIRED;
        }
        if (storedHash == null || !passwordEncoder.matches(token, storedHash)) {
            return ResetResult.INVALID_TOKEN;
        }

        User user = userOpt.get();
        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);
        jdbcTemplate.update("DELETE FROM password_reset_tokens WHERE email = ?", email);
        return ResetResult.SUCCESS;
    }

    public enum ResetResult { SUCCESS, INVALID_USER, INVALID_TOKEN, EXPIRED }
}
