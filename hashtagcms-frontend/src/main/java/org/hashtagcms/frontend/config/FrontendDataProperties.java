package org.hashtagcms.frontend.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties for the HashtagCMS Frontend data layer.
 *
 * <p>Set {@code htcms.frontend.data.mode} to one of:
 * <ul>
 *   <li>{@code local}  – (default) data is fetched directly from the in-process
 *       {@code LocalLoadDataProvider} (requires {@code hashtagcms-api} on the classpath).</li>
 *   <li>{@code remote} – data is fetched over HTTP from a remote HashtagCMS API
 *       instance. Set {@code htcms.frontend.data.api-base-url} to the base URL of
 *       that instance (e.g. {@code http://api-service:8080/api}).</li>
 * </ul>
 *
 * <p>Example {@code application.yml} for remote mode:
 * <pre>
 * cms:
 *   frontend:
 *     data:
 *       mode: remote
 *       api-base-url: http://localhost:8080/api
 * </pre>
 */
@Data
@ConfigurationProperties(prefix = "htcms.frontend.data")
public class FrontendDataProperties {

    /**
     * Data sourcing mode for the frontend: {@code local} or {@code remote}.
     */
    private Mode mode = Mode.LOCAL;

    /**
     * Base URL of the remote HashtagCMS API (used when mode=remote).
     * Must NOT have a trailing slash.
     * Example: {@code http://api-service:8080/api}
     */
    private String apiBaseUrl = "http://localhost:8080/api";

    public enum Mode {
        LOCAL,
        REMOTE
    }
}
