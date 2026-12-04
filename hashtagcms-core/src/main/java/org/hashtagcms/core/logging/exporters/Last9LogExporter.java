package org.hashtagcms.core.logging.exporters;

import org.hashtagcms.core.logging.LogEntry;
import org.hashtagcms.core.logging.LogExportProperties;
import org.hashtagcms.core.logging.LogExporter;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Ships entries to Last9, or any OTLP/HTTP logs backend, as an OpenTelemetry logs payload
 * in JSON — the Java counterpart of PHP {@code Last9Exporter}.
 */
public class Last9LogExporter implements LogExporter {

    private final LogExportProperties.Last9 cfg;
    private final ObjectMapper mapper;
    private final HttpClient client;

    public Last9LogExporter(LogExportProperties.Last9 cfg, ObjectMapper mapper) {
        this.cfg = cfg;
        this.mapper = mapper;
        this.client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(Math.max(1, cfg.getTimeout())))
                .build();
    }

    @Override
    public void send(LogEntry entry) throws Exception {
        if (cfg.getEndpoint() == null || cfg.getEndpoint().isBlank()) return;
        HttpRequest.Builder req = HttpRequest.newBuilder(URI.create(cfg.getEndpoint()))
                .timeout(Duration.ofSeconds(Math.max(1, cfg.getTimeout())))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofByteArray(mapper.writeValueAsBytes(toOtlp(entry))));
        if (cfg.getAuthHeader() != null && !cfg.getAuthHeader().isBlank()
                && cfg.getAuthValue() != null && !cfg.getAuthValue().isBlank()) {
            req.header(cfg.getAuthHeader(), cfg.getAuthValue());
        }
        client.send(req.build(), HttpResponse.BodyHandlers.discarding());
    }

    /** Minimal OTLP/HTTP JSON logs payload for one entry. */
    public Map<String, Object> toOtlp(LogEntry e) {
        List<Map<String, Object>> attributes = new ArrayList<>();
        attributes.add(attr("level", e.level()));
        if (e.logger() != null) attributes.add(attr("logger", e.logger()));
        if (e.thread() != null) attributes.add(attr("thread", e.thread()));
        if (e.context() != null) e.context().forEach((k, v) -> attributes.add(attr(k, v)));
        Map<String, Object> record = Map.of(
                "timeUnixNano", String.valueOf(e.timestampMillis() * 1_000_000L),
                "severityText", e.level().toUpperCase(Locale.ROOT),
                "body", Map.of("stringValue", e.message()),
                "attributes", attributes);
        Map<String, Object> resource = Map.of("attributes", List.of(
                attr("service.name", e.app() != null ? e.app() : "hashtagcms"),
                attr("deployment.environment", e.env() != null ? e.env() : "production"),
                attr("host.name", e.hostname() != null ? e.hostname() : "")));
        return Map.of("resourceLogs", List.of(Map.of(
                "resource", resource,
                "scopeLogs", List.of(Map.of("logRecords", List.of(record))))));
    }

    private Map<String, Object> attr(String key, Object value) {
        String s = (value == null || value instanceof String || value instanceof Number || value instanceof Boolean)
                ? String.valueOf(value) : mapper.writeValueAsString(value);
        return Map.of("key", key, "value", Map.of("stringValue", s));
    }
}
