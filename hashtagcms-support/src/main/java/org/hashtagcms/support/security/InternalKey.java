package org.hashtagcms.support.security;

import jakarta.servlet.http.HttpServletRequest;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * The shared secret a frontend in {@code api} mode sends to the API ({@code htcms.api.internal-key}, header
 * {@value #HEADER}). The API trusts a caller that sends the right key: it returns login-required content to it, and
 * it reads the visitor's IP from the {@code X-Forwarded-For} header the frontend adds, so rate limits count visitors
 * and not the frontend server. Without the key, that header is ignored, since anyone can send it.
 */
public final class InternalKey {

    /** The header that carries the key. */
    public static final String HEADER = "X-Htcms-Internal-Key";

    /** The header the frontend puts the visitor's IP in. */
    public static final String FORWARDED_FOR = "X-Forwarded-For";

    private InternalKey() {
    }

    /** True when a key is configured and the request sends that key (compared in constant time). */
    public static boolean matches(HttpServletRequest request, String key) {
        if (key == null || key.isBlank() || request == null) {
            return false;
        }
        String sent = request.getHeader(HEADER);
        return sent != null && MessageDigest.isEqual(
                sent.getBytes(StandardCharsets.UTF_8), key.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * The visitor's IP: the first {@code X-Forwarded-For} entry when the request sends the internal key, else the
     * connection's address.
     */
    public static String clientIp(HttpServletRequest request, String key) {
        if (matches(request, key)) {
            String forwarded = request.getHeader(FORWARDED_FOR);
            if (forwarded != null && !forwarded.isBlank()) {
                String first = forwarded.split(",")[0].trim();
                if (!first.isEmpty()) {
                    return first;
                }
            }
        }
        return request.getRemoteAddr();
    }
}
