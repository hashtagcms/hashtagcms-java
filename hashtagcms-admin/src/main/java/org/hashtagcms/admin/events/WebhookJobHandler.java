package org.hashtagcms.admin.events;

import org.hashtagcms.admin.jobs.BackgroundJobHandler;
import org.hashtagcms.admin.jobs.JobContext;
import org.hashtagcms.admin.jobs.PermanentJobFailure;
import org.hashtagcms.support.httpclient.ServiceUrlGuard;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

/**
 * Sends one webhook: POSTs the event JSON, signed with the webhook's secret. A 2xx answer is a success; 408, 429,
 * 5xx and network errors are retried by the job queue; any other answer, or a refused URL, fails at once.
 */
@Component
public class WebhookJobHandler implements BackgroundJobHandler {

    public static final String TYPE = "webhook";

    private final WebhookProperties properties;
    private final ObjectProvider<ServiceUrlGuard> urlGuard;
    private final ObjectMapper mapper = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NEVER).build();

    public WebhookJobHandler(WebhookProperties properties, ObjectProvider<ServiceUrlGuard> urlGuard) {
        this.properties = properties;
        this.urlGuard = urlGuard;
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public int totalSteps(Map<String, Object> payload) {
        return 1;
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> run(JobContext context) throws Exception {
        Map<String, Object> payload = context.payload();
        String url = String.valueOf(payload.get("url"));
        Object body = payload.get("body");
        ServiceUrlGuard guard = urlGuard.getIfAvailable();
        String refusal = guard != null ? guard.refusal(url) : null;
        if (refusal != null) throw new PermanentJobFailure("Webhook URL refused: " + refusal);

        String json = mapper.writeValueAsString(body);
        HttpRequest.Builder req = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(Math.max(1, properties.getWebhookTimeoutSeconds())))
                .header("Content-Type", "application/json")
                .header("User-Agent", "HashtagCMS-Webhook")
                .header("X-HashtagCMS-Event", org.hashtagcms.core.event.CmsDataChanged.NAME)
                .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8));
        if (body instanceof Map<?, ?> m && m.get("delivery_id") != null) {
            req.header("X-HashtagCMS-Delivery", String.valueOf(m.get("delivery_id")));
        }
        String secret = secretFor(payload.get("webhook"), url);
        if (secret != null && !secret.isBlank()) {
            req.header("X-HashtagCMS-Signature", "sha256=" + sign(secret, json));
        }
        HttpResponse<String> res = http.send(req.build(), HttpResponse.BodyHandlers.ofString());
        int code = res.statusCode();
        if (code >= 200 && code < 300) {
            context.stepDone(1, "sent", "Webhook answered " + code, List.of(Map.of("status", code)));
            return List.of(Map.of("status", code));
        }
        String msg = "Webhook " + url + " answered " + code;
        if (code == 408 || code == 429 || code >= 500) throw new IllegalStateException(msg);
        throw new PermanentJobFailure(msg);
    }

    /** The secret of the webhook the job was queued for, if it still has the same URL. */
    private String secretFor(Object index, String url) {
        try {
            int i = Integer.parseInt(String.valueOf(index));
            List<WebhookProperties.Webhook> hooks = properties.getWebhooks();
            if (i >= 0 && i < hooks.size() && url.equals(hooks.get(i).getUrl())) return hooks.get(i).getSecret();
        } catch (NumberFormatException ignored) {
            // no index
        }
        return properties.getWebhooks().stream().filter(h -> url.equals(h.getUrl()))
                .map(WebhookProperties.Webhook::getSecret).findFirst().orElse(null);
    }

    /** Hex HMAC-SHA256 of the body: receivers compare it with X-HashtagCMS-Signature (after "sha256="). */
    public static String sign(String secret, String body) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
    }
}
