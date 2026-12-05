package org.hashtagcms.api.gateway;

import java.io.Serializable;
import java.util.Map;
import java.util.Optional;

/**
 * Visitor accounts: signing in and out, registering, the profile, and password reset.
 *
 * <p>In {@code database} mode Spring Security checks passwords against the database itself, and {@link #login} is
 * there for callers that want the same check. In {@code api} mode the frontend signs visitors in with {@link #login},
 * which returns the API token that the profile and other calls then send.</p>
 *
 * <p>A signed-in visitor is passed as a {@link UserSession}: in {@code database} mode its id is enough; in {@code api}
 * mode the call also sends its API token.</p>
 */
public interface UserGateway {

    /**
     * Checks the email and password. Empty when they don't match an account.
     *
     * @return the account, its user type, and in {@code api} mode the API token for later calls
     */
    Optional<SignedIn> login(String email, String rawPassword);

    /** Ends the visitor's API token, where there is one. Does nothing in {@code database} mode. */
    void logout(UserSession session);

    /** Whether an account uses this email. */
    boolean emailExists(String email);

    /**
     * Creates a visitor account. The password is sent as typed and hashed by the side that stores it.
     *
     * @throws IllegalStateException when the email is already registered
     */
    UserAccount register(String name, String email, String rawPassword);

    /**
     * The visitor's account and profile, with the keys {@code user} ({@code id}, {@code name}, {@code email}),
     * {@code profile} ({@code father_name}, {@code mother_name}, {@code mobile}, {@code date_of_birth},
     * {@code gender}; empty strings when there is no profile yet) and {@code genders}. This is the body of the
     * frontend's {@code GET /profile/me}.
     */
    Map<String, Object> profile(UserSession session);

    /** Saves the visitor's name and profile. */
    void saveProfile(UserSession session, ProfileInput profile);

    /**
     * Starts a password reset for the email: stores a new token, replacing any earlier one, and returns it so the
     * caller can send the link. Empty when no account uses the email.
     */
    Optional<String> createPasswordResetToken(String email);

    /** Sets a new password when the token matches and has not expired. */
    PasswordResetResult resetPassword(String email, String token, String newPassword);

    /** An account, without its password. */
    record UserAccount(Long id, String name, String email) implements Serializable {
    }

    /**
     * A successful {@link #login}: the account, its user type ({@code Visitor}, {@code Staff}, or null when unknown)
     * and the API token ({@code null} in {@code database} mode).
     */
    record SignedIn(UserAccount account, String userType, String apiToken) implements Serializable {
    }

    /** The signed-in visitor: the account id, and the API token in {@code api} mode ({@code null} otherwise). */
    record UserSession(Long userId, String apiToken) implements Serializable {
    }

    /** Profile fields as the visitor sent them; {@code dateOfBirth} is {@code yyyy-MM-dd} (the frontend reads the formats it accepts) or {@code null}. */
    record ProfileInput(String name, String fatherName, String motherName, String mobile, String dateOfBirth, String gender) {
    }

    /** The outcome of {@link #resetPassword}. */
    enum PasswordResetResult { SUCCESS, INVALID_USER, INVALID_TOKEN, EXPIRED }
}
