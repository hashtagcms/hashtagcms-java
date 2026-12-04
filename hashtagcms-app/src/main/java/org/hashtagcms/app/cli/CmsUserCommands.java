package org.hashtagcms.app.cli;

import org.hashtagcms.core.model.User;
import org.hashtagcms.core.repo.jparepos.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.shell.core.command.annotation.Argument;
import org.springframework.shell.core.command.annotation.Command;
import org.springframework.shell.core.command.annotation.Option;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * User CLI commands. {@code cms:user-password} is the Java equivalent of the
 * Laravel {@code tinker} one-liner for resetting a password (there is no shipped
 * artisan command for it). Uses the same BCrypt ({@code $2y}, {@code BCRYPT_ROUNDS}
 * default 12) encoding as the web security config and the PHP counterpart, so the
 * updated hash verifies at login.
 *
 * <p>Example: {@code ./htcms cms:user-password admin@admin.com 'S3cret!'}</p>
 */
@Component
public class CmsUserCommands {

    private final UserRepository userRepository;

    // BCrypt rounds mirror the PHP counterpart's BCRYPT_ROUNDS (default 12).
    @Value("${htcms.security.bcrypt-rounds:${BCRYPT_ROUNDS:12}}")
    private int bcryptRounds;

    public CmsUserCommands(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    // Built on demand (not injected) so it works in CLI mode, where the web-only
    // security config that defines the PasswordEncoder bean is not loaded. Uses the
    // $2y format + configured rounds so hashes match the web app and the PHP edition.
    private PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(BCryptPasswordEncoder.BCryptVersion.$2Y, bcryptRounds);
    }

    @Command(name = "cms:user-password", description = "[#CMS]: Set (reset) a user's password by email", group = "HashtagCMS")
    public String userPassword(
            @Argument(index = 0, description = "The user's email address") String email,
            @Argument(index = 1, description = "The new plain-text password") String password) {
        if (email == null || email.isBlank() || password == null || password.isBlank()) {
            return "Usage: ./htcms cms:user-password <email> <password>";
        }

        Optional<User> found = userRepository.getUserByEmail(email);
        if (found.isEmpty()) {
            return "No user found with email: " + email;
        }
        User user = found.get();
        user.setPassword(passwordEncoder().encode(password));
        userRepository.save(user);
        return "Password updated for " + email + " (user id " + user.getId() + ").";
    }
}
