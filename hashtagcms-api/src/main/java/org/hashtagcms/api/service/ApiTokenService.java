package org.hashtagcms.api.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;

/**
 * Sanctum-compatible personal access tokens (table {@code personal_access_tokens}).
 * The plaintext token is {@code <rowId>|<random>}; only {@code sha256(random)} is stored,
 * matching Laravel Sanctum so tokens are interchangeable with the PHP edition.
 */
@Service
public class ApiTokenService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String TOKENABLE_TYPE = "HashtagCms\\Models\\User";

    private final JdbcTemplate jdbcTemplate;

    public ApiTokenService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** Issues a token for the user and returns the plaintext {@code <id>|<random>}. */
    public String issue(Long userId, String name) {
        String random = randomString(40);
        String hashed = sha256(random);
        jdbcTemplate.update(
                "INSERT INTO personal_access_tokens (tokenable_type, tokenable_id, name, token, abilities, created_at, updated_at) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?)",
                TOKENABLE_TYPE, userId, name, hashed, "[\"*\"]",
                Timestamp.valueOf(LocalDateTime.now()), Timestamp.valueOf(LocalDateTime.now()));
        Long id = jdbcTemplate.queryForObject(
                "SELECT id FROM personal_access_tokens WHERE token = ? LIMIT 1", Long.class, hashed);
        return id + "|" + random;
    }

    /** Resolves the user id for a {@code Authorization: Bearer <id>|<random>} header, or null. */
    public Long resolveUserId(String authorizationHeader) {
        VerifiedToken verified = verify(authorizationHeader);
        if (verified == null) return null;
        jdbcTemplate.update("UPDATE personal_access_tokens SET last_used_at = ? WHERE id = ?",
                Timestamp.valueOf(LocalDateTime.now()), verified.tokenId());
        return verified.userId();
    }

    /**
     * Revokes the token carried by the header (logout). Deletes only after verifying the
     * token's secret half against its stored hash — without this, {@code id} alone (a
     * guessable auto-increment integer) would let anyone revoke anyone else's token.
     */
    public void revoke(String authorizationHeader) {
        VerifiedToken verified = verify(authorizationHeader);
        if (verified == null) return;
        jdbcTemplate.update("DELETE FROM personal_access_tokens WHERE id = ?", verified.tokenId());
    }

    private record VerifiedToken(long tokenId, Long userId) {
    }

    /** Parses, looks up, and verifies a {@code Bearer <id>|<random>} header. Null if invalid, unknown, mismatched, or expired. */
    private VerifiedToken verify(String authorizationHeader) {
        String plain = extractBearer(authorizationHeader);
        if (plain == null) return null;
        int pipe = plain.indexOf('|');
        if (pipe <= 0) return null;
        long tokenId;
        try {
            tokenId = Long.parseLong(plain.substring(0, pipe));
        } catch (NumberFormatException e) {
            return null;
        }
        String random = plain.substring(pipe + 1);
        List<java.util.Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT token, tokenable_id, expires_at FROM personal_access_tokens WHERE id = ? LIMIT 1", tokenId);
        if (rows.isEmpty()) return null;
        String storedHash = (String) rows.get(0).get("token");
        if (storedHash == null || !constantTimeEquals(storedHash, sha256(random))) return null;
        Timestamp expiresAt = (Timestamp) rows.get(0).get("expires_at");
        if (expiresAt != null && expiresAt.toLocalDateTime().isBefore(LocalDateTime.now())) return null;
        Number uid = (Number) rows.get(0).get("tokenable_id");
        return new VerifiedToken(tokenId, uid != null ? uid.longValue() : null);
    }

    private String extractBearer(String header) {
        if (header == null) return null;
        String h = header.trim();
        if (h.regionMatches(true, 0, "Bearer ", 0, 7)) return h.substring(7).trim();
        return h.isEmpty() ? null : h;
    }

    private String randomString(int len) {
        byte[] buf = new byte[len];
        RANDOM.nextBytes(buf);
        String s = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(buf);
        return s.length() > len ? s.substring(0, len) : s;
    }

    private String sha256(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private boolean constantTimeEquals(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }
}
