package org.hashtagcms.app.install;

import org.hashtagcms.core.config.UserType;
import org.hashtagcms.core.model.User;
import org.hashtagcms.core.repo.jparepos.UserRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.security.SecureRandom;
import java.util.Optional;

/**
 * Creates (or resets) the first administrator during install, for both the HTTP installer
 * and {@code cms:install}.
 *
 * <p>The bundled seed data carries no user accounts, so a fresh install has no login until
 * this runs. When no password is given, a random one is generated and returned once, so an
 * install never ends up with a password that is published in the source or the docs. The
 * account is a Staff user with the super-admin role (role id 1), so it can manage the whole
 * CMS straight away.</p>
 */
public final class AdminAccountProvisioner {

    /** Role id of the seeded "super-admin" role. */
    public static final long SUPER_ADMIN_ROLE_ID = 1L;

    static final int GENERATED_PASSWORD_LENGTH = 20;
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    /**
     * Outcome of {@link #provision}.
     *
     * @param created           true when a new account was created, false when an existing one was reset
     * @param email             the admin's email
     * @param generatedPassword the generated password, or null when the caller supplied one
     */
    public record Result(boolean created, String email, String generatedPassword) {
    }

    private AdminAccountProvisioner() {
    }

    /**
     * Creates or resets the admin and makes sure it holds the super-admin role.
     *
     * @param password the password to set; blank or null generates a random one
     */
    public static Result provision(UserRepository userRepository, JdbcTemplate jdbcTemplate,
                                   PasswordEncoder passwordEncoder, String email, String password) {
        return provision(userRepository, jdbcTemplate, passwordEncoder, null, email, password);
    }

    /**
     * As {@link #provision(UserRepository, JdbcTemplate, PasswordEncoder, String, String)}, also
     * setting the admin's display name when {@code name} is not blank.
     */
    public static Result provision(UserRepository userRepository, JdbcTemplate jdbcTemplate,
                                   PasswordEncoder passwordEncoder, String name, String email, String password) {
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("An admin email is required");
        }
        String cleanEmail = email.trim();
        String generated = (password == null || password.isBlank()) ? generatePassword() : null;
        String plain = generated != null ? generated : password;

        Optional<User> existing = userRepository.getUserByEmail(cleanEmail);
        User user = existing.orElseGet(() -> User.builder()
                .name("Administrator")
                .email(cleanEmail)
                .userType(UserType.Staff)
                .build());
        if (name != null && !name.isBlank()) {
            user.setName(name.trim());
        }
        user.setUserType(UserType.Staff);
        user.setPassword(passwordEncoder.encode(plain));
        User saved = userRepository.save(user);

        Long userId = saved != null ? saved.getId() : user.getId();
        if (userId != null) {
            jdbcTemplate.update(
                    "INSERT INTO role_user (role_id, user_id) SELECT r.id, ? FROM roles r WHERE r.id = ? "
                            + "AND NOT EXISTS (SELECT 1 FROM role_user ru WHERE ru.role_id = r.id AND ru.user_id = ?)",
                    userId, SUPER_ADMIN_ROLE_ID, userId);
        }
        return new Result(existing.isEmpty(), cleanEmail, generated);
    }

    /** A random password from an unambiguous alphabet. */
    static String generatePassword() {
        StringBuilder sb = new StringBuilder(GENERATED_PASSWORD_LENGTH);
        for (int i = 0; i < GENERATED_PASSWORD_LENGTH; i++) {
            sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }
}
