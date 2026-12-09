package org.hashtagcms.admin.events;

import com.sun.net.httpserver.HttpServer;
import org.hashtagcms.admin.jobs.BackgroundJobs;
import org.hashtagcms.admin.jobs.JobContext;
import org.hashtagcms.admin.jobs.PermanentJobFailure;
import org.hashtagcms.core.event.CmsDataChanged;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Webhooks: only matching events are queued; the POST is signed; 5xx retries, 4xx fails for good. */
class WebhookTest {

    private HttpServer server;
    private final AtomicInteger status = new AtomicInteger(200);
    private final AtomicReference<String> body = new AtomicReference<>();
    private final AtomicReference<String> signature = new AtomicReference<>();

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/hook", ex -> {
            body.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            signature.set(ex.getRequestHeaders().getFirst("X-HashtagCMS-Signature"));
            ex.sendResponseHeaders(status.get(), -1);
            ex.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/hook";
    }

    private WebhookProperties props() {
        WebhookProperties p = new WebhookProperties();
        WebhookProperties.Webhook h = new WebhookProperties.Webhook();
        h.setUrl(url());
        h.setResources(List.of("page", "blog"));
        h.setActions(List.of("published", "deleted"));
        h.setSecret("s3cret");
        p.setWebhooks(List.of(h));
        return p;
    }

    private static CmsDataChanged event(String resource, String action) {
        return new CmsDataChanged(action, resource, 7L, Map.of("link_rewrite", "hello"), null, null, 1L, "admin", null);
    }

    @Test
    @SuppressWarnings("unchecked")
    void onlyMatchingEventsAreQueued() {
        BackgroundJobs jobs = mock(BackgroundJobs.class);
        ObjectProvider<BackgroundJobs> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(jobs);
        WebhookDispatcher d = new WebhookDispatcher(props(), provider);
        d.onChange(event("city", "published"));
        d.onChange(event("page", "updated"));
        verify(jobs, never()).enqueue(anyString(), anyString(), any(), any());
        d.onChange(event("page", "published"));
        verify(jobs, times(1)).enqueue(eq(WebhookJobHandler.TYPE), anyString(), any(), any());
    }

    @SuppressWarnings("unchecked")
    private JobContext context() {
        JobContext ctx = mock(JobContext.class);
        Map<String, Object> payload = Map.of("webhook", 0, "url", url(),
                "body", Map.of("event", "cms.data.changed", "resource", "page", "action", "published", "id", 7));
        when(ctx.payload()).thenReturn(payload);
        return ctx;
    }

    @Test
    @SuppressWarnings("unchecked")
    void postsSignedJsonAndRetriesOnlyServerErrors() throws Exception {
        WebhookJobHandler handler = new WebhookJobHandler(props(), mock(ObjectProvider.class));
        handler.run(context());
        assertThat(body.get()).contains("\"resource\":\"page\"");
        assertThat(signature.get()).isEqualTo("sha256=" + WebhookJobHandler.sign("s3cret", body.get()));

        status.set(503);
        assertThatThrownBy(() -> handler.run(context())).isInstanceOf(IllegalStateException.class);
        status.set(404);
        assertThatThrownBy(() -> handler.run(context())).isInstanceOf(PermanentJobFailure.class);
    }
}
