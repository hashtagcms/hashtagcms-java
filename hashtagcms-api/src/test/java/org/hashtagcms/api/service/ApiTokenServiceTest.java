package org.hashtagcms.api.service;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Sanctum-compatible token issuance/verification: plaintext is {@code <id>|<random>},
 * only {@code sha256(random)} is stored, and resolution verifies the hash + expiry.
 */
class ApiTokenServiceTest {

    @Test
    void issueThenResolveRoundTrips() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        // issue(): after INSERT, it looks up the new row id by the stored hash.
        when(jdbc.queryForObject(startsWith("SELECT id FROM personal_access_tokens"), eq(Long.class), any()))
                .thenReturn(42L);
        ApiTokenService svc = new ApiTokenService(jdbc);

        String token = svc.issue(7L, "login");
        assertThat(token).startsWith("42|");

        // Capture the hash that was stored, so resolve() sees the matching row.
        ArgumentCaptor<Object> args = ArgumentCaptor.forClass(Object.class);
        verify(jdbc).update(startsWith("INSERT INTO personal_access_tokens"),
                eq("HashtagCms\\Models\\User"), eq(7L), eq("login"), args.capture(), eq("[\"*\"]"),
                any(Timestamp.class), any(Timestamp.class));
        String storedHash = (String) args.getValue();

        when(jdbc.queryForList(startsWith("SELECT token, tokenable_id, expires_at"), eq(42L)))
                .thenReturn(List.of(Map.of("token", storedHash, "tokenable_id", 7L)));

        Long userId = svc.resolveUserId("Bearer " + token);
        assertThat(userId).isEqualTo(7L);
    }

    @Test
    void resolveRejectsWrongOrExpiredOrMalformed() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        ApiTokenService svc = new ApiTokenService(jdbc);

        assertThat(svc.resolveUserId(null)).isNull();
        assertThat(svc.resolveUserId("Bearer garbage-no-pipe")).isNull();

        // Wrong secret: stored hash won't match sha256("wrong").
        when(jdbc.queryForList(anyString(), eq(1L)))
                .thenReturn(List.of(Map.of("token", "deadbeef", "tokenable_id", 5L)));
        assertThat(svc.resolveUserId("Bearer 1|wrong")).isNull();

        // Expired token.
        String hashOfSecret = sha256("secret");
        when(jdbc.queryForList(anyString(), eq(2L)))
                .thenReturn(List.of(Map.of("token", hashOfSecret, "tokenable_id", 5L,
                        "expires_at", Timestamp.valueOf(LocalDateTime.now().minusMinutes(1)))));
        assertThat(svc.resolveUserId("Bearer 2|secret")).isNull();
    }

    @Test
    void revokeDeletesTheRowOnlyWhenTheSecretVerifies() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForList(anyString(), eq(99L)))
                .thenReturn(List.of(Map.of("token", sha256("abc"), "tokenable_id", 7L)));

        new ApiTokenService(jdbc).revoke("Bearer 99|abc");

        verify(jdbc).update(startsWith("DELETE FROM personal_access_tokens"), eq(99L));
    }

    @Test
    void revokeDoesNotDeleteWithoutTheCorrectSecret() {
        // Regression test: id alone (a guessable auto-increment integer) must never be
        // enough to revoke a token — otherwise anyone can log out any other user.
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForList(anyString(), eq(99L)))
                .thenReturn(List.of(Map.of("token", sha256("abc"), "tokenable_id", 7L)));

        new ApiTokenService(jdbc).revoke("Bearer 99|wrong-guess");

        verify(jdbc, never()).update(startsWith("DELETE FROM personal_access_tokens"), any(Long.class));
    }

    @Test
    void revokeDoesNothingForAnUnknownTokenId() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForList(anyString(), eq(999L))).thenReturn(List.of());

        new ApiTokenService(jdbc).revoke("Bearer 999|anything");

        verify(jdbc, never()).update(startsWith("DELETE FROM personal_access_tokens"), any(Long.class));
    }

    private static String sha256(String s) {
        try {
            var md = java.security.MessageDigest.getInstance("SHA-256");
            return java.util.HexFormat.of().formatHex(md.digest(s.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (Exception e) { throw new IllegalStateException(e); }
    }
}
