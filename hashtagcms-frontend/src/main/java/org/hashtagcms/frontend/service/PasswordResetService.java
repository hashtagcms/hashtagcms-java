package org.hashtagcms.frontend.service;

import org.hashtagcms.api.gateway.UserGateway;
import org.hashtagcms.support.mail.PasswordResetMailer;
import org.springframework.stereotype.Service;


/**
 * Password-reset flow — Java counterpart of the Laravel {@code Password} broker used by
 * the PHP {@code PasswordController}. The {@link UserGateway} stores the tokens (bcrypt-hashed,
 * like Laravel) and checks them: in {@code database} mode in {@code password_reset_tokens}, in
 * {@code api} mode through the API's {@code password/forgot} and {@code password/reset}.
 *
 * <p>The frontend sends the e-mail itself with {@link PasswordResetMailer}, so the link points at
 * this frontend's own address ({@code htcms.security.password-reset.base-url}).</p>
 */
@Service
public class PasswordResetService {

    private final UserGateway userGateway;
    private final PasswordResetMailer mailer;

    public PasswordResetService(UserGateway userGateway, PasswordResetMailer mailer) {
        this.userGateway = userGateway;
        this.mailer = mailer;
    }

    /** A new reset token for the email, replacing any earlier one; {@code null} when no account uses the email. */
    public String createToken(String email) {
        return userGateway.createPasswordResetToken(email).orElse(null);
    }

    public void sendResetLink(String email, String token, String requestBaseUrl) {
        mailer.sendLater(email, token, requestBaseUrl);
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
