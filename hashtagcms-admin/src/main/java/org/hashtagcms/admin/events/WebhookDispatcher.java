package org.hashtagcms.admin.events;

import lombok.extern.slf4j.Slf4j;
import org.hashtagcms.admin.jobs.BackgroundJobs;
import org.hashtagcms.core.event.CmsDataChanged;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Queues one webhook delivery per configured webhook that wants the event. Nothing happens with no webhooks. */
@Slf4j
@Component
public class WebhookDispatcher {

    private final WebhookProperties properties;
    private final ObjectProvider<BackgroundJobs> jobs;

    public WebhookDispatcher(WebhookProperties properties, ObjectProvider<BackgroundJobs> jobs) {
        this.properties = properties;
        this.jobs = jobs;
    }

    @EventListener
    public void onChange(CmsDataChanged event) {
        List<WebhookProperties.Webhook> hooks = properties.getWebhooks();
        if (hooks == null || hooks.isEmpty()) return;
        BackgroundJobs queue = jobs.getIfAvailable();
        for (int i = 0; i < hooks.size(); i++) {
            WebhookProperties.Webhook hook = hooks.get(i);
            if (!hook.wants(event)) continue;
            String deliveryId = BackgroundJobs.newJobId("wh");
            Map<String, Object> body = new LinkedHashMap<>(event.toPayload());
            body.put("delivery_id", deliveryId);
            // The secret stays in config: the job carries only which webhook it is.
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("webhook", i);
            payload.put("url", hook.getUrl());
            payload.put("body", body);
            if (queue == null) {
                log.warn("Webhook {} not sent: background jobs are not available", hook.getUrl());
                continue;
            }
            queue.enqueue(WebhookJobHandler.TYPE, deliveryId, payload, null);
        }
    }
}
