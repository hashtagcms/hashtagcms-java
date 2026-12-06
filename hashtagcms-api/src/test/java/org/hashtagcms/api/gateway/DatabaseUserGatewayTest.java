package org.hashtagcms.api.gateway;

import org.hashtagcms.core.model.User;
import org.hashtagcms.core.repo.jparepos.UserProfileRepository;
import org.hashtagcms.core.repo.jparepos.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * The database user gateway: password reset tokens (issued hashed, checked, expired, single use), registration and
 * the profile. Uses a real BCrypt encoder so the stored-hash / plain-token check is exercised end to end.
 */
class DatabaseUserGatewayTest {

    private JdbcTemplate jdbc;
    private UserRepository userRepository;
    private UserProfileRepository profiles;
    private PasswordEncoder encoder;
    private DatabaseUserGateway gateway;

    @BeforeEach
    void setUp() {
        jdbc = mock(JdbcTemplate.class);
        userRepository = mock(UserRepository.class);
        profiles = mock(UserProfileRepository.class);
        encoder = new BCryptPasswordEncoder(4);
        gateway = new DatabaseUserGateway(userRepository, profiles, jdbc, encoder, 60L);
        when(userRepository.getUserByEmail("u@test.com"))
                .thenReturn(Optional.of(User.builder().email("u@test.com").password("old").build()));
    }

    @SuppressWarnings("unchecked")
    private void stubTokenRow(String hash, Timestamp createdAt) {
        when(jdbc.query(anyString(), any(RowMapper.class), eq("u@test.com")))
                .thenReturn(java.util.Collections.singletonList(new Object[]{hash, createdAt}));
    }

    @Test
    void loginChecksTheStoredHashAndGivesNoToken() {
        when(userRepository.getUserByEmail("v@test.com")).thenReturn(Optional.of(User.builder().Id(5L).name("Vee")
                .email("v@test.com").password(encoder.encode("right-pass"))
                .userType(org.hashtagcms.core.config.UserType.Visitor).build()));
        assertThat(gateway.login("v@test.com", "right-pass")).contains(new UserGateway.SignedIn(
                new UserGateway.UserAccount(5L, "Vee", "v@test.com"), "Visitor", null));
        assertThat(gateway.login("v@test.com", "wrong-pass")).isEmpty();
        when(userRepository.getUserByEmail("nobody@test.com")).thenReturn(Optional.empty());
        assertThat(gateway.login("nobody@test.com", "right-pass")).isEmpty();
        assertThat(gateway.login(null, "x")).isEmpty();
    }

    @Test
    void noTokenForAnUnknownEmail() {
        when(userRepository.getUserByEmail("nobody@test.com")).thenReturn(Optional.empty());
        assertThat(gateway.createPasswordResetToken("nobody@test.com")).isEmpty();
        verifyNoInteractions(jdbc);
    }

    @Test
    void createTokenPersistsHashedTokenAndReturnsPlain() {
        String token = gateway.createPasswordResetToken("u@test.com").orElseThrow();
        assertThat(token).isNotBlank();
        // The stored value must be the bcrypt hash of the returned plain token, not the token itself.
        verify(jdbc).update(startsWith("INSERT INTO password_reset_tokens"), eq("u@test.com"),
                argThat(h -> encoder.matches(token, (String) h)), any(Timestamp.class));
    }

    @Test
    void resetSucceedsWithValidToken() {
        String token = "plain-token-abc";
        String hash = encoder.encode(token);
        User user = User.builder().email("u@test.com").password("old").build();
        when(userRepository.getUserByEmail("u@test.com")).thenReturn(Optional.of(user));
        stubTokenRow(hash, Timestamp.valueOf(LocalDateTime.now().minusMinutes(5)));

        var result = gateway.resetPassword("u@test.com", token, "newSecret");

        assertThat(result).isEqualTo(UserGateway.PasswordResetResult.SUCCESS);
        assertThat(encoder.matches("newSecret", user.getPassword())).isTrue();
        verify(userRepository).save(user);
        verify(jdbc).update("DELETE FROM password_reset_tokens WHERE email = ?", "u@test.com");
    }

    @Test
    void resetFailsWithWrongToken() {
        String hash = encoder.encode("the-real-token");
        when(userRepository.getUserByEmail("u@test.com"))
                .thenReturn(Optional.of(User.builder().email("u@test.com").password("old").build()));
        stubTokenRow(hash, Timestamp.valueOf(LocalDateTime.now().minusMinutes(5)));

        var result = gateway.resetPassword("u@test.com", "a-different-token", "newSecret");

        assertThat(result).isEqualTo(UserGateway.PasswordResetResult.INVALID_TOKEN);
        verify(userRepository, never()).save(any());
    }

    @Test
    void resetFailsWhenExpired() {
        String token = "plain-token";
        String hash = encoder.encode(token);
        when(userRepository.getUserByEmail("u@test.com"))
                .thenReturn(Optional.of(User.builder().email("u@test.com").password("old").build()));
        stubTokenRow(hash, Timestamp.valueOf(LocalDateTime.now().minusMinutes(120))); // > 60 min

        var result = gateway.resetPassword("u@test.com", token, "newSecret");

        assertThat(result).isEqualTo(UserGateway.PasswordResetResult.EXPIRED);
        verify(userRepository, never()).save(any());
    }

    @Test
    void aWrongTokenOnAStaleRequestSaysInvalidNotExpired() {
        stubTokenRow(encoder.encode("the-real-token"), Timestamp.valueOf(LocalDateTime.now().minusMinutes(120)));

        var result = gateway.resetPassword("u@test.com", "a-guess", "newSecret");

        assertThat(result).isEqualTo(UserGateway.PasswordResetResult.INVALID_TOKEN);
        verify(jdbc, never()).update("DELETE FROM password_reset_tokens WHERE email = ?", "u@test.com");
    }

    @Test
    void aResetEndsTheUsersApiTokensAndRememberMe() {
        String token = "plain-token-abc";
        User user = User.builder().Id(7L).email("u@test.com").password("old").build();
        when(userRepository.getUserByEmail("u@test.com")).thenReturn(Optional.of(user));
        stubTokenRow(encoder.encode(token), Timestamp.valueOf(LocalDateTime.now().minusMinutes(5)));

        assertThat(gateway.resetPassword("u@test.com", token, "newSecret")).isEqualTo(UserGateway.PasswordResetResult.SUCCESS);

        verify(jdbc).update("DELETE FROM personal_access_tokens WHERE tokenable_id = ?", 7L);
        verify(jdbc).update(eq("UPDATE users SET remember_token = ? WHERE id = ?"), anyString(), eq(7L));
    }

    @Test
    void resetFailsForUnknownUser() {
        when(userRepository.getUserByEmail("nobody@test.com")).thenReturn(Optional.empty());
        var result = gateway.resetPassword("nobody@test.com", "token", "newSecret");
        assertThat(result).isEqualTo(UserGateway.PasswordResetResult.INVALID_USER);
    }

    @Test
    void registerHashesThePasswordAndRefusesATakenEmail() {
        when(userRepository.getUserByEmail("new@test.com")).thenReturn(Optional.empty());
        when(userRepository.save(any(User.class))).thenAnswer(a -> {
            User u = a.getArgument(0);
            u.setId(7L);
            return u;
        });
        UserGateway.UserAccount account = gateway.register("New", "new@test.com", "secret1");
        assertThat(account).isEqualTo(new UserGateway.UserAccount(7L, "New", "new@test.com"));
        verify(userRepository).save(argThat((User u) -> encoder.matches("secret1", u.getPassword())
                && u.getUserType() == org.hashtagcms.core.config.UserType.Visitor));

        assertThatThrownBy(() -> gateway.register("Dup", "u@test.com", "secret1")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    @SuppressWarnings("unchecked")
    void profileHasEmptyFieldsBeforeTheFirstSave() {
        when(jdbc.queryForList(startsWith("SELECT id, name, email"), eq(5L))).thenReturn(java.util.List.of(Map.of("id", 5L)));
        when(jdbc.queryForList(startsWith("SELECT father_name"), eq(5L))).thenReturn(java.util.List.of());
        Map<String, Object> p = gateway.profile(new UserGateway.UserSession(5L, null));
        assertThat(p).containsKeys("user", "profile", "genders");
        assertThat((Map<String, Object>) p.get("profile")).containsEntry("father_name", "").containsEntry("date_of_birth", "");
    }

    @Test
    void saveProfileStoresTheFieldsAndTheName() {
        when(profiles.findByUserIdAndDeletedAtIsNull(5L)).thenReturn(Optional.empty());
        gateway.saveProfile(new UserGateway.UserSession(5L, null),
                new UserGateway.ProfileInput("Ann", "F", "M", "999", "1990-02-03", "Other"));
        verify(profiles).save(argThat(p -> p.getUserId() == 5L && "999".equals(p.getMobile())
                && java.time.LocalDate.of(1990, 2, 3).equals(p.getDateOfBirth())));
        verify(jdbc).update("UPDATE users SET name = ? WHERE id = ?", "Ann", 5L);
    }
}
