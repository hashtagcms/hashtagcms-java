package org.hashtagcms.admin.events;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Webhooks for {@link org.hashtagcms.core.event.CmsDataChanged}, under {@code htcms.events.webhooks[n]}:
 *
 * <pre>
 * htcms.events.webhooks[0].url=https://hooks.example.com/cms
 * htcms.events.webhooks[0].resources=page,blog      # blank = every resource
 * htcms.events.webhooks[0].actions=published,deleted # blank = every action
 * htcms.events.webhooks[0].secret=change-me          # signs the body (X-HashtagCMS-Signature)
 * </pre>
 *
 * None by default. Deliveries go through the background job queue and are retried ({@code htcms.jobs.tries}).
 */
@Data
@Component
@ConfigurationProperties("htcms.events")
public class WebhookProperties {

    private List<Webhook> webhooks = new ArrayList<>();

    /** Seconds to wait for a webhook to answer. */
    private int webhookTimeoutSeconds = 5;

    @Data
    public static class Webhook {
        private String url;
        private List<String> resources = new ArrayList<>();
        private List<String> actions = new ArrayList<>();
        private String secret;

        boolean wants(org.hashtagcms.core.event.CmsDataChanged e) {
            if (url == null || url.isBlank()) return false;
            boolean resourceOk = resources == null || resources.isEmpty()
                    || resources.stream().anyMatch(r -> e.is(r.trim()));
            boolean actionOk = actions == null || actions.isEmpty()
                    || e.is(null, actions.stream().map(String::trim).toArray(String[]::new));
            return resourceOk && actionOk;
        }
    }
}
