package org.hashtagcms.support.security;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Per-route rate limits for the endpoints worth protecting from brute-force/abuse:
 * login, register, password reset, contact/newsletter, the KPI/analytics ingestion
 * endpoint, and cache-management reads — covering both the frontend module's routes
 * and the API module's equivalents/aliases (matched by path suffix in
 * {@link RateLimitFilter}, since the API prefix is configurable). Bound from
 * {@code htcms.security.rate-limit.*}; each limit is {@code "<maxRequests>,<windowMinutes>"},
 * the same style as PHP's {@code throttle_*} settings.
 *
 * <p>Enforced by {@link RateLimitFilter}. Previously these limits existed only as
 * config (unread anywhere) — none of these routes were actually throttled.</p>
 */
@Data
@Component
@ConfigurationProperties(prefix = "htcms.security.rate-limit")
public class RateLimitProperties {

    private boolean enabled = true;

    private String login = "10,1";
    private String register = "5,1";
    private String passwordReset = "3,1";
    private String contact = "2,1";
    private String kpi = "100,1";
    private String newsletter = "2,1";
    private String cache = "30,1";
    /** Profile updates (frontend and API), PHP: throttle_profile. */
    private String profile = "5,1";
    /** Comments posted to the API ({@code /common/v1/comment}), PHP: throttle_comment. */
    private String comment = "5,1";

    Limit limitFor(String key) {
        String spec = switch (key) {
            case "login" -> login;
            case "register" -> register;
            case "passwordReset" -> passwordReset;
            case "contact" -> contact;
            case "kpi" -> kpi;
            case "newsletter" -> newsletter;
            case "cache" -> cache;
            case "profile" -> profile;
            case "comment" -> comment;
            default -> throw new IllegalArgumentException("Unknown rate-limit key: " + key);
        };
        String[] parts = spec.split(",");
        int maxRequests = Integer.parseInt(parts[0].trim());
        int windowMinutes = Integer.parseInt(parts[1].trim());
        return new Limit(maxRequests, windowMinutes * 60);
    }

    record Limit(int maxRequests, int windowSeconds) {
    }
}
