package org.hashtagcms.frontend.service;

import org.hashtagcms.core.model.User;
import org.hashtagcms.core.repo.jparepos.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests for the password-reset flow: token issuance, successful reset, and the
 * failure modes (wrong token, expired, unknown user). Uses a real BCrypt encoder so the
 * stored-hash / plain-token verification is exercised end-to-end.
 */
class PasswordResetServiceTest {

    private JdbcTemplate jdbc;
    private UserRepository userRepository;
    private PasswordEncoder encoder;
    private PasswordResetService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        jdbc = mock(JdbcTemplate.class);
        userRepository = mock(UserRepository.class);
        encoder = new BCryptPasswordEncoder();
        ObjectProvider<JavaMailSender> mailProvider = mock(ObjectProvider.class);
        when(mailProvider.getIfAvailable()).thenReturn(null); // dev fallback (logs link)
        service = new PasswordResetService(jdbc, userRepository, encoder, mailProvider);
        ReflectionTestUtils.setField(service, "expireMinutes", 60L);
        ReflectionTestUtils.setField(service, "fromAddress", "no-reply@test");
        ReflectionTestUtils.setField(service, "baseUrl", "");
    }

    private void stubTokenRow(String hash, Timestamp createdAt) {
        when(jdbc.query(anyString(), any(RowMapper.class), eq("u@test.com")))
                .thenReturn(java.util.Collections.singletonList(new Object[]{hash, createdAt}));
    }

    @Test
    void createTokenPersistsHashedTokenAndReturnsPlain() {
        String token = service.createToken("u@test.com");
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

        var result = service.reset("u@test.com", token, "newSecret");

        assertThat(result).isEqualTo(PasswordResetService.ResetResult.SUCCESS);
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

        var result = service.reset("u@test.com", "a-different-token", "newSecret");

        assertThat(result).isEqualTo(PasswordResetService.ResetResult.INVALID_TOKEN);
        verify(userRepository, never()).save(any());
    }

    @Test
    void resetFailsWhenExpired() {
        String token = "plain-token";
        String hash = encoder.encode(token);
        when(userRepository.getUserByEmail("u@test.com"))
                .thenReturn(Optional.of(User.builder().email("u@test.com").password("old").build()));
        stubTokenRow(hash, Timestamp.valueOf(LocalDateTime.now().minusMinutes(120))); // > 60 min

        var result = service.reset("u@test.com", token, "newSecret");

        assertThat(result).isEqualTo(PasswordResetService.ResetResult.EXPIRED);
        verify(userRepository, never()).save(any());
    }

    @Test
    void resetFailsForUnknownUser() {
        when(userRepository.getUserByEmail("nobody@test.com")).thenReturn(Optional.empty());
        var result = service.reset("nobody@test.com", "token", "newSecret");
        assertThat(result).isEqualTo(PasswordResetService.ResetResult.INVALID_USER);
    }

    // ── Host header poisoning (reset link must not follow an attacker's Host header) ──

    @Test
    @SuppressWarnings("unchecked")
    void resetLinkIsNotSentToAnUntrustedRequestHostWhenBaseUrlIsUnset() {
        JavaMailSender sender = mock(JavaMailSender.class);
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(sender);
        PasswordResetService s = new PasswordResetService(jdbc, userRepository, encoder, provider);
        ReflectionTestUtils.setField(s, "expireMinutes", 60L);
        ReflectionTestUtils.setField(s, "fromAddress", "no-reply@test");
        ReflectionTestUtils.setField(s, "baseUrl", "");

        s.sendResetLink("admin@test.com", "tok", "https://evil.example");

        verifyNoInteractions(sender);
    }

    @Test
    @SuppressWarnings("unchecked")
    void resetLinkUsesConfiguredBaseUrlNotTheRequestHost() {
        JavaMailSender sender = mock(JavaMailSender.class);
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(sender);
        PasswordResetService s = new PasswordResetService(jdbc, userRepository, encoder, provider);
        ReflectionTestUtils.setField(s, "expireMinutes", 60L);
        ReflectionTestUtils.setField(s, "fromAddress", "no-reply@test");
        ReflectionTestUtils.setField(s, "baseUrl", "https://www.site.test/cms/");

        s.sendResetLink("admin@test.com", "tok", "https://evil.example");

        verify(sender).send(argThat((org.springframework.mail.SimpleMailMessage m) ->
                m.getText().contains("https://www.site.test/cms/password/reset/tok")
                        && !m.getText().contains("evil.example")));
    }

    @Test
    void requestHostIsTrustedOnlyForLocalhost() {
        assertThat(service.resolveBase("http://localhost:8082/hashtag-cms")).isEqualTo("http://localhost:8082/hashtag-cms");
        assertThat(service.resolveBase("http://127.0.0.1:8082")).isEqualTo("http://127.0.0.1:8082");
        assertThat(service.resolveBase("https://evil.example")).isNull();
        assertThat(service.resolveBase("https://localhost.evil.example")).isNull();
    }
}
