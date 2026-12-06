package org.hashtagcms.api.gateway;

import org.hashtagcms.core.config.UserType;
import org.hashtagcms.core.model.User;
import org.hashtagcms.core.model.UserProfile;
import org.hashtagcms.core.repo.jparepos.UserProfileRepository;
import org.hashtagcms.core.repo.jparepos.UserRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * {@link UserGateway} for a frontend in the same process as the API: the users, user_profiles and
 * password_reset_tokens tables.
 */
public class DatabaseUserGateway implements UserGateway {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final List<String> GENDERS = List.of("Male", "Female", "Other");

    private final UserRepository userRepository;
    private final UserProfileRepository userProfileRepository;
    private final JdbcTemplate jdbcTemplate;
    private final PasswordEncoder passwordEncoder;
    private final long expireMinutes;

    /** @param expireMinutes how long a password reset token is valid ({@code htcms.security.password-reset.expire-minutes}) */
    public DatabaseUserGateway(UserRepository userRepository, UserProfileRepository userProfileRepository,
                               JdbcTemplate jdbcTemplate, PasswordEncoder passwordEncoder, long expireMinutes) {
        this.userRepository = userRepository;
        this.userProfileRepository = userProfileRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.passwordEncoder = passwordEncoder;
        this.expireMinutes = expireMinutes;
    }

    /** The same check as the form login: the stored BCrypt hash. No API token in this mode. */
    @Override
    public Optional<SignedIn> login(String email, String rawPassword) {
        if (email == null || rawPassword == null) return Optional.empty();
        return userRepository.getUserByEmail(email.trim())
                .filter(u -> u.getPassword() != null && passwordEncoder.matches(rawPassword, u.getPassword()))
                .map(u -> new SignedIn(new UserAccount(u.getId(), u.getName(), u.getEmail()),
                        u.getUserType() != null ? u.getUserType().name() : null, null));
    }

    /** Nothing to end: sessions are the frontend's own in this mode. */
    @Override
    public void logout(UserSession session) {
    }

    @Override
    public boolean emailExists(String email) {
        return email != null && userRepository.getUserByEmail(email).isPresent();
    }

    @Override
    public UserAccount register(String name, String email, String rawPassword) {
        if (emailExists(email)) throw new IllegalStateException("That email is already registered.");
        User user = userRepository.save(User.builder()
                .name(name).email(email).password(passwordEncoder.encode(rawPassword)).userType(UserType.Visitor)
                .build());
        return new UserAccount(user.getId(), user.getName(), user.getEmail());
    }

    @Override
    public Map<String, Object> profile(UserSession session) {
        Long userId = session.userId();
        List<Map<String, Object>> users = jdbcTemplate.queryForList("SELECT id, name, email FROM users WHERE id = ?", userId);
        List<Map<String, Object>> profiles = jdbcTemplate.queryForList(
                "SELECT father_name, mother_name, mobile, date_of_birth, gender FROM user_profiles "
                        + "WHERE user_id = ? AND deleted_at IS NULL LIMIT 1", userId);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("user", users.isEmpty() ? Map.of() : users.get(0));
        out.put("profile", profiles.isEmpty()
                ? Map.of("father_name", "", "mother_name", "", "mobile", "", "date_of_birth", "", "gender", "")
                : profiles.get(0));
        out.put("genders", GENDERS);
        return out;
    }

    @Override
    public void saveProfile(UserSession session, ProfileInput in) {
        Long userId = session.userId();
        UserProfile profile = userProfileRepository.findByUserIdAndDeletedAtIsNull(userId)
                .orElse(UserProfile.builder().userId(userId).build());
        profile.setFatherName(in.fatherName());
        profile.setMotherName(in.motherName());
        profile.setMobile(in.mobile());
        profile.setDateOfBirth(parseDate(in.dateOfBirth()));
        profile.setGender(in.gender());
        userProfileRepository.save(profile);
        jdbcTemplate.update("UPDATE users SET name = ? WHERE id = ?", in.name(), userId);
    }

    @Override
    public Optional<String> createPasswordResetToken(String email) {
        if (!emailExists(email)) return Optional.empty();
        byte[] buf = new byte[48];
        RANDOM.nextBytes(buf);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(buf);
        // One active token per email (the primary key is the email): replace any earlier row.
        jdbcTemplate.update("DELETE FROM password_reset_tokens WHERE email = ?", email);
        jdbcTemplate.update("INSERT INTO password_reset_tokens (email, token, created_at) VALUES (?, ?, ?)",
                email, passwordEncoder.encode(token), Timestamp.valueOf(LocalDateTime.now()));
        return Optional.of(token);
    }

    @Override
    public PasswordResetResult resetPassword(String email, String token, String newPassword) {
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
        // A new password ends every other sign-in: the user's API tokens and remember-me cookie (as PHP does).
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

    static LocalDate parseDate(String s) {
        if (s == null || s.isBlank()) return null;
        try {
            return LocalDate.parse(s.trim());
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
