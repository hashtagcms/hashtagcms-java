package org.hashtagcms.core.security;

import org.hashtagcms.api.gateway.UserGateway.PasswordResetResult;
import org.hashtagcms.core.model.User;
import org.hashtagcms.core.repo.jparepos.UserRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Optional;

/**
 * Password reset tokens in the {@code password_reset_tokens} table (Laravel's password broker): one token per
 * e-mail, stored as a BCrypt hash, valid for {@code htcms.security.password-reset.expire-minutes}. Shared by the
 * frontend and API ({@code DatabaseUserGateway}) and the admin panel's own reset pages.
 */
public class PasswordResetTokens {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final JdbcTemplate jdbcTemplate;
    private final PasswordEncoder passwordEncoder;
    private final long expireMinutes;

    public PasswordResetTokens(UserRepository userRepository, JdbcTemplate jdbcTemplate,
                               PasswordEncoder passwordEncoder, long expireMinutes) {
        this.userRepository = userRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.passwordEncoder = passwordEncoder;
        this.expireMinutes = expireMinutes;
    }

    /** A new token for {@code user}, replacing any earlier one for the same e-mail. */
    public String create(User user) {
        String email = user.getEmail();
        String token = randomToken(48);
        // One active token per email (the primary key is the email): replace any earlier row.
        jdbcTemplate.update("DELETE FROM password_reset_tokens WHERE email = ?", email);
        jdbcTemplate.update("INSERT INTO password_reset_tokens (email, token, created_at) VALUES (?, ?, ?)",
                email, passwordEncoder.encode(token), Timestamp.valueOf(LocalDateTime.now()));
        return token;
    }

    /** A new token for the account that uses {@code email}, or empty when none does. */
    public Optional<String> create(String email) {
        if (email == null || email.isBlank()) return Optional.empty();
        return userRepository.getUserByEmail(email).map(this::create);
    }

    /**
     * Checks the token for {@code email} and, when it is valid and not expired, sets the new password, removes the
     * token and ends the user's other sign-ins (API tokens and the remember-me cookie, as PHP does).
     */
    public PasswordResetResult reset(String email, String token, String newPassword) {
        if (email == null || token == null) return PasswordResetResult.INVALID_TOKEN;
        Optional<User> userOpt = userRepository.getUserByEmail(email);
        if (userOpt.isEmpty()) return PasswordResetResult.INVALID_USER;

        var rows = jdbcTemplate.query(
                "SELECT token, created_at FROM password_reset_tokens WHERE email = ?",
                (rs, n) -> new Object[]{rs.getString("token"), rs.getTimestamp("created_at")}, email);
        if (rows.isEmpty()) return PasswordResetResult.INVALID_TOKEN;

        String storedHash = (String) rows.get(0)[0];
        Timestamp createdAt = (Timestamp) rows.get(0)[1];
        // The token first: only its holder learns that it expired, so a guess never tells a stranger that the
        // account asked for a reset.
        if (storedHash == null || !passwordEncoder.matches(token, storedHash)) {
            return PasswordResetResult.INVALID_TOKEN;
        }
        if (createdAt != null && createdAt.toLocalDateTime().plusMinutes(expireMinutes).isBefore(LocalDateTime.now())) {
            jdbcTemplate.update("DELETE FROM password_reset_tokens WHERE email = ?", email);
            return PasswordResetResult.EXPIRED;
        }

        User user = userOpt.get();
        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);
        jdbcTemplate.update("DELETE FROM password_reset_tokens WHERE email = ?", email);
        // By tokenable_id alone, as ApiTokenService resolves a token to a user by that column alone.
        jdbcTemplate.update("DELETE FROM personal_access_tokens WHERE tokenable_id = ?", user.getId());
        jdbcTemplate.update("UPDATE users SET remember_token = ? WHERE id = ?", randomToken(45), user.getId());
        return PasswordResetResult.SUCCESS;
    }

    private static String randomToken(int bytes) {
        byte[] buf = new byte[bytes];
        RANDOM.nextBytes(buf);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(buf);
    }
}
