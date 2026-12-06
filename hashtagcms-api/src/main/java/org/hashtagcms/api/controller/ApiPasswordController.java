package org.hashtagcms.api.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.hashtagcms.api.gateway.DatabaseUserGateway;
import org.hashtagcms.api.gateway.UserGateway;
import org.hashtagcms.support.mail.PasswordResetMailer;
import org.hashtagcms.core.repo.jparepos.UserProfileRepository;
import org.hashtagcms.core.repo.jparepos.UserRepository;
import org.hashtagcms.support.security.InternalKey;
import org.hashtagcms.support.util.PublicFormRules;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Password reset over the API, the counterpart of the frontend's forgot-password and reset forms (PHP has the same
 * two endpoints, on Laravel's password broker).
 *
 * <ul>
 *   <li>{@code POST .../public/user/v1/password/forgot} with {@code email}: stores a new reset token and e-mails the
 *       link, built from {@code htcms.security.password-reset.base-url}. A caller that sends the internal key (a
 *       frontend in {@code api} mode) gets the token back as {@code token} instead and sends the e-mail itself, so
 *       the link points at that frontend; it alone is told (422) when no account uses the e-mail. Any other caller
 *       gets the same 200 answer whether or not the e-mail is registered, so the API does not reveal which e-mails
 *       have accounts.</li>
 *   <li>{@code POST .../public/user/v1/password/reset} with {@code email}, {@code token}, {@code password} and
 *       {@code password_confirmation}: sets the new password when the token matches and has not expired. 422 with
 *       {@code status} ({@code INVALID_TOKEN}, {@code EXPIRED}; {@code INVALID_USER} only for a caller with the
 *       internal key) otherwise.</li>
 * </ul>
 *
 * <p>Both are rate limited as {@code password-reset}.</p>
 */
@RestController
@RequestMapping({"/auth", "/public/user", "/user"})
public class ApiPasswordController {

    static final String NO_USER = "We can't find a user with that e-mail address.";

    /** The answer to a reset request from anyone but a trusted frontend, as in PHP. */
    static final String MAYBE_SENT = "If that e-mail address is registered, we have e-mailed a password reset link.";

    private final UserGateway users;
    private final PasswordResetMailer mailer;

    @Value("${htcms.api.internal-key:${HTCMS_API_INTERNAL_KEY:}}")
    private String internalKey = "";

    @Autowired
    public ApiPasswordController(UserRepository userRepository, UserProfileRepository userProfileRepository,
                                 JdbcTemplate jdbcTemplate, PasswordEncoder passwordEncoder, PasswordResetMailer mailer,
                                 @Value("${htcms.security.password-reset.expire-minutes:60}") long expireMinutes) {
        // The same token store as a bundled frontend; not the UserGateway bean, which in api mode is the frontend's
        // HTTP gateway.
        this.users = new DatabaseUserGateway(userRepository, userProfileRepository, jdbcTemplate, passwordEncoder, expireMinutes);
        this.mailer = mailer;
    }

    ApiPasswordController(UserGateway users, PasswordResetMailer mailer, String internalKey) {
        this.users = users;
        this.mailer = mailer;
        this.internalKey = internalKey;
    }

    @PostMapping({"/password/forgot", "/v1/password/forgot"})
    public ResponseEntity<?> forgot(@RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        String email = param("email", body, request);
        if (!PublicFormRules.isValidEmail(email)) {
            return ResponseEntity.status(422).body(Map.of("message", "The email must be a valid email address.",
                    "errors", Map.of("email", List.of("The email must be a valid email address."))));
        }
        boolean internal = InternalKey.matches(request, internalKey);
        Optional<String> token = users.createPasswordResetToken(email);
        if (token.isEmpty()) {
            if (!internal) {
                return ResponseEntity.ok(Map.of("success", true, "message", MAYBE_SENT));
            }
            return ResponseEntity.status(422).body(Map.of("message", NO_USER, "errors", Map.of("email", List.of(NO_USER))));
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("success", true);
        if (internal) {
            out.put("message", "Reset token created.");
            out.put("token", token.get());
        } else {
            // The same answer when the mail could not be sent (only a real account gets this far), so a stranger
            // cannot tell which e-mails are registered. The mailer logs the failure for the site owner.
            mailer.send(email, token.get(), null);
            out.put("message", MAYBE_SENT);
        }
        return ResponseEntity.ok(out);
    }

    @PostMapping({"/password/reset", "/v1/password/reset"})
    public ResponseEntity<?> reset(@RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        String email = param("email", body, request);
        String token = param("token", body, request);
        String password = rawParam("password", body, request);
        String confirmation = rawParam("password_confirmation", body, request);
        Map<String, List<String>> errors = new LinkedHashMap<>();
        if (token == null) errors.put("token", List.of("The token field is required."));
        if (!PublicFormRules.isValidEmail(email)) errors.put("email", List.of("The email must be a valid email address."));
        if (password == null || password.length() < 6) {
            errors.put("password", List.of("The password must be at least 6 characters."));
        } else if (!password.equals(confirmation)) {
            errors.put("password", List.of("The password confirmation does not match."));
        }
        if (!errors.isEmpty()) {
            return ResponseEntity.status(422).body(Map.of("message", errors.values().iterator().next().get(0), "errors", errors));
        }
        UserGateway.PasswordResetResult result = users.resetPassword(email, token, password);
        if (result == UserGateway.PasswordResetResult.SUCCESS) {
            return ResponseEntity.ok(Map.of("success", true, "message", "Your password has been reset!",
                    "status", result.name()));
        }
        // Only a caller with the internal key is told that no account uses the e-mail.
        if (result == UserGateway.PasswordResetResult.INVALID_USER && !InternalKey.matches(request, internalKey)) {
            result = UserGateway.PasswordResetResult.INVALID_TOKEN;
        }
        String message = switch (result) {
            case INVALID_USER -> NO_USER;
            case EXPIRED -> "This password reset link has expired.";
            default -> "This password reset token is invalid.";
        };
        return ResponseEntity.status(422).body(Map.of("success", false, "message", message, "status", result.name()));
    }

    private static String param(String key, Map<String, Object> body, HttpServletRequest request) {
        String v = rawParam(key, body, request);
        return v == null || v.isBlank() ? null : v.trim();
    }

    /** As sent, not trimmed: a password may start or end with a space. */
    private static String rawParam(String key, Map<String, Object> body, HttpServletRequest request) {
        String v = request.getParameter(key);
        if (v == null && body != null && body.get(key) != null) {
            v = String.valueOf(body.get(key));
        }
        return v;
    }
}
