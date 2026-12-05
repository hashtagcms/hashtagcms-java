package org.hashtagcms.core.logging;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * External log shipping — the Java counterpart of PHP {@code config/hashtagcmslog.php}.
 * Every property maps from an environment variable too, e.g.
 * {@code HTCMS_LOG_EXPORT_ENABLED}, {@code HTCMS_LOG_EXPORT_DRIVER}, {@code HTCMS_LOG_EXPORT_MIN_LEVEL}.
 */
@Data
@ConfigurationProperties(prefix = "htcms.log-export")
public class LogExportProperties {

    /** Master switch. When false no appender is attached at all (zero overhead). */
    private boolean enabled = false;

    /** Backend to ship to: {@code none}, {@code graylog} or {@code last9}. */
    private String driver = "none";

    /**
     * Minimum level shipped externally (PSR-3 names: debug, info, notice, warning, error,
     * critical, alert, emergency). The normal log output is unaffected.
     */
    private String minLevel = "error";

    /** Ship from a background thread so a slow backend never adds request latency. */
    private boolean async = true;

    /** Async buffer size; entries beyond it are dropped rather than blocking the caller. */
    private int queueCapacity = 1000;

    /** Context keys replaced with {@code [REDACTED]} (case-insensitive, any depth). */
    private List<String> redactKeys = new ArrayList<>(List.of(
            "password", "password_confirmation", "token", "secret",
            "api_key", "authorization", "access_token", "refresh_token"));

    /** Added to every entry as {@code app}. */
    private String app = "hashtagcms";

    /** Added to every entry as {@code env}. */
    private String env = "production";

    private Graylog graylog = new Graylog();
    private Last9 last9 = new Last9();

    @Data
    public static class Graylog {
        private String host;
        private int port = 12201;
        /** {@code tcp} or {@code udp}. */
        private String protocol = "tcp";
        /** Connect timeout, milliseconds. */
        private int connectTimeoutMillis = 2000;
    }

    @Data
    public static class Last9 {
        /** OTLP/HTTP logs endpoint, e.g. {@code https://otlp.last9.io/v1/logs}. */
        private String endpoint;
        /** Header name for authentication. */
        private String authHeader = "Authorization";
        /** Full header value, e.g. {@code Basic base64(user:pass)} or {@code Bearer xxx}. */
        private String authValue;
        /** Request timeout, seconds. */
        private int timeout = 2;
    }
}
