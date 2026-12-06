package org.hashtagcms.frontend.remote;

import org.hashtagcms.api.gateway.UserGateway;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * {@link UserGateway} for a frontend in {@code api} mode: the API's {@code /public/user/v1/*} and {@code /user/v1/*}
 * endpoints.
 *
 * <ul>
 *   <li>{@link #login} signs in through the API and returns its token. The profile calls send it
 *       ({@link UserSession#apiToken()}); a session without one is refused.</li>
 *   <li>A password reset asks the API for a token ({@code password/forgot}), which it returns only to a caller with
 *       the internal key; the frontend then sends the e-mail itself, so the link points at this frontend.</li>
 * </ul>
 */
@lombok.extern.slf4j.Slf4j
public class HttpUserGateway implements UserGateway {

    static final String EMAIL_TAKEN = "That email is already registered.";
    private static final List<String> GENDERS = List.of("Male", "Female", "Other");

    private final ApiClient api;

    public HttpUserGateway(ApiClient api) {
        this.api = api;
    }

    /**
     * {@code POST /public/user/v1/login}. Both APIs answer {@code {user: {id, name, email, userType}, token:
     * {access_token, ...}}}, or 422 for a wrong email or password.
     */
    @Override
    public Optional<SignedIn> login(String email, String rawPassword) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("email", email);
        body.put("password", rawPassword);
        ApiClient.Response response = api.post(ApiClient.LOGIN, body, null);
        if (response.status() == 422 || response.status() == 401) return Optional.empty();
        expectOk(response, "the login");
        Map<?, ?> answer = map(response);
        if (answer.get("data") instanceof Map<?, ?> data && !answer.containsKey("user")) {
            answer = data; // a wrapped answer
        }
        Map<?, ?> user = answer.get("user") instanceof Map<?, ?> u ? u : Map.of();
        Object token = answer.get("token") instanceof Map<?, ?> t ? t.get("access_token") : answer.get("token");
        if (token == null || String.valueOf(token).isBlank() || number(user.get("id")) == null) {
            throw new IllegalStateException("The API's login answer has no user or token.");
        }
        Object type = user.get("userType") != null ? user.get("userType") : user.get("user_type");
        return Optional.of(new SignedIn(new UserAccount(number(user.get("id")), str(user.get("name")), str(user.get("email"))),
                str(type), String.valueOf(token)));
    }

    /** {@code POST /user/v1/logout}, which ends the token. A failure is logged: the session ends anyway. */
    @Override
    public void logout(UserSession session) {
        if (session == null || session.apiToken() == null || session.apiToken().isBlank()) return;
        try {
            ApiClient.Response response = api.post(ApiClient.LOGOUT, Map.of(), session.apiToken());
            if (!response.ok()) {
                log.warn("[frontend] the API answered {} for the logout", response.status());
            }
        } catch (RuntimeException e) {
            log.warn("[frontend] logout not sent to the API: {}", e.getMessage());
        }
    }

    /** Always false: the API checks the email when registering, and {@link #register} reports a taken one. */
    @Override
    public boolean emailExists(String email) {
        return false;
    }

    @Override
    public UserAccount register(String name, String email, String rawPassword) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("email", email);
        body.put("password", rawPassword);
        body.put("password_confirmation", rawPassword);
        ApiClient.Response response = api.post(ApiClient.REGISTER, body, null);
        Map<?, ?> answer = map(response);
        if (!response.ok()) {
            if (response.status() == 422 && answer.get("email") instanceof List<?> errors && !errors.isEmpty()
                    && String.valueOf(errors.get(0)).contains("taken")) {
                throw new IllegalStateException(EMAIL_TAKEN);
            }
            throw new IllegalArgumentException(firstMessage(answer, "Registration failed (" + response.status() + ")."));
        }
        // The API signs the new user in and returns a token; the frontend signs in again itself (as in database
        // mode), so this one is revoked rather than left in the table until it expires.
        Object token = answer.get("token") instanceof Map<?, ?> t ? t.get("access_token") : answer.get("token");
        if (token != null && !token.toString().isBlank()) {
            try {
                api.post(ApiClient.LOGOUT, Map.of(), token.toString());
            } catch (RuntimeException e) {
                log.debug("[frontend] the registration's token was not revoked: {}", e.getMessage());
            }
        }
        Map<?, ?> user = answer.get("user") instanceof Map<?, ?> u ? u : Map.of();
        return new UserAccount(number(user.get("id")), str(user.get("name")), str(user.get("email")));
    }

    @Override
    public Map<String, Object> profile(UserSession session) {
        ApiClient.Response response = api.get(ApiClient.ME, null, token(session));
        expectOk(response, "the profile");
        Map<?, ?> data = map(response).get("data") instanceof Map<?, ?> d ? d : Map.of();
        Map<?, ?> p = data.get("profile") instanceof Map<?, ?> pm ? pm : Map.of();
        Map<String, Object> user = new LinkedHashMap<>();
        user.put("id", data.get("id"));
        user.put("name", data.get("name"));
        user.put("email", data.get("email"));
        // As in database mode: empty strings when there is no profile yet, else the stored values (nulls included).
        boolean none = p.isEmpty();
        Map<String, Object> profile = new LinkedHashMap<>();
        profile.put("father_name", none ? "" : p.get("fatherName"));
        profile.put("mother_name", none ? "" : p.get("motherName"));
        profile.put("mobile", none ? "" : p.get("mobile"));
        profile.put("date_of_birth", none ? "" : p.get("dateOfBirth"));
        profile.put("gender", none ? "" : p.get("gender"));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("user", user);
        out.put("profile", profile);
        out.put("genders", GENDERS);
        return out;
    }

    @Override
    public void saveProfile(UserSession session, ProfileInput in) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", in.name());
        body.put("father_name", in.fatherName());
        body.put("mother_name", in.motherName());
        body.put("mobile", in.mobile());
        body.put("date_of_birth", in.dateOfBirth());
        body.put("gender", in.gender());
        expectOk(api.post(ApiClient.PROFILE, body, token(session)), "the profile update");
    }

    @Override
    public Optional<String> createPasswordResetToken(String email) {
        ApiClient.Response response = api.post(ApiClient.PASSWORD_FORGOT, Map.of("email", email), null);
        if (response.status() == 422) return Optional.empty();
        expectOk(response, "the password reset");
        Object token = map(response).get("token");
        if (token == null || String.valueOf(token).isBlank()) {
            throw new IllegalStateException("The API sent no reset token. It returns one only to a frontend that "
                    + "sends its internal key: set htcms.api.internal-key to the API's key.");
        }
        return Optional.of(String.valueOf(token));
    }

    @Override
    public PasswordResetResult resetPassword(String email, String token, String newPassword) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("email", email);
        body.put("token", token);
        body.put("password", newPassword);
        body.put("password_confirmation", newPassword);
        ApiClient.Response response = api.post(ApiClient.PASSWORD_RESET, body, null);
        if (response.ok()) return PasswordResetResult.SUCCESS;
        if (response.status() == 422 && map(response).get("status") instanceof String status) {
            try {
                return PasswordResetResult.valueOf(status);
            } catch (IllegalArgumentException ignored) {
                // fall through
            }
        }
        if (response.status() == 422) return PasswordResetResult.INVALID_TOKEN;
        throw new IllegalStateException("The API answered " + response.status() + " for the password reset: " + response.body());
    }

    private static String token(UserSession session) {
        if (session == null || session.apiToken() == null || session.apiToken().isBlank()) {
            throw new IllegalStateException("This visitor has no API token. In api mode visitors sign in through "
                    + "the API; sign in again.");
        }
        return session.apiToken();
    }

    private void expectOk(ApiClient.Response response, String what) {
        if (!response.ok()) {
            throw new IllegalStateException("The API answered " + response.status() + " for " + what + ": "
                    + firstMessage(map(response), response.body()));
        }
    }

    private Map<?, ?> map(ApiClient.Response response) {
        try {
            return api.readTree(response) instanceof Map<?, ?> m ? m : Map.of();
        } catch (RuntimeException e) {
            return Map.of();
        }
    }

    /** {@code message}, else the first field error of a Laravel-style {@code {field: [messages]}} body. */
    private static String firstMessage(Map<?, ?> answer, String fallback) {
        if (answer.get("message") instanceof String m && !m.isBlank()) return m;
        for (Object v : answer.values()) {
            if (v instanceof List<?> list && !list.isEmpty()) return String.valueOf(list.get(0));
        }
        return fallback;
    }

    private static String str(Object v) {
        return v == null ? null : String.valueOf(v);
    }

    private static Long number(Object v) {
        if (v instanceof Number n) return n.longValue();
        try {
            return v == null ? null : Long.valueOf(String.valueOf(v));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
