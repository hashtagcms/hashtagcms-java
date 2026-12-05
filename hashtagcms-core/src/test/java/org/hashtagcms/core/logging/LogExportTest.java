package org.hashtagcms.core.logging;

import org.hashtagcms.core.logging.exporters.GraylogLogExporter;
import org.hashtagcms.core.logging.exporters.Last9LogExporter;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import tools.jackson.databind.ObjectMapper;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

class LogExportTest {

    static class Capture implements LogExporter {
        final List<LogEntry> entries = new CopyOnWriteArrayList<>();
        @Override public void send(LogEntry entry) { entries.add(entry); }
    }

    private static LogExportProperties props(boolean async, String minLevel) {
        LogExportProperties p = new LogExportProperties();
        p.setEnabled(true);
        p.setAsync(async);
        p.setMinLevel(minLevel);
        return p;
    }

    @Test
    void levelsMapToPsrNamesAndFilterByMinimum() {
        assertThat(LogEntryNormalizer.psrLevel("WARN")).isEqualTo("warning");
        assertThat(LogEntryNormalizer.psrLevel("FATAL")).isEqualTo("critical");
        assertThat(LogEntryNormalizer.psrLevel("TRACE")).isEqualTo("debug");
        assertThat(LogEntryNormalizer.meetsMinLevel("error", "error")).isTrue();
        assertThat(LogEntryNormalizer.meetsMinLevel("critical", "error")).isTrue();
        assertThat(LogEntryNormalizer.meetsMinLevel("warning", "error")).isFalse();
        assertThat(LogEntryNormalizer.meetsMinLevel("info", "debug")).isTrue();
    }

    @Test
    @SuppressWarnings("unchecked")
    void contextIsRedactedAtAnyDepthAndThrowablesFlattened() {
        LogEntryNormalizer n = new LogEntryNormalizer(props(false, "error"));
        LogEntry e = n.normalize("error", "boom", "x.Y", "main",
                Map.of("Password", "p", "user", "jo", "nested", Map.of("api_key", "k", "ok", 1)),
                new IllegalStateException("bad"), 1000L);
        assertThat(e.context()).containsEntry("Password", "[REDACTED]").containsEntry("user", "jo");
        assertThat((Map<String, Object>) e.context().get("nested")).containsEntry("api_key", "[REDACTED]").containsEntry("ok", 1);
        Map<?, ?> ex = (Map<?, ?>) e.context().get("exception");
        assertThat(ex.get("class")).isEqualTo("java.lang.IllegalStateException");
        assertThat(ex.get("message")).isEqualTo("bad");
        assertThat((String) ex.get("trace")).contains("IllegalStateException");
    }

    @Test
    void shipperSendsOnlyEntriesAtOrAboveMinLevelAndIgnoresItsOwnPackage() {
        Capture c = new Capture();
        LogShipper s = new LogShipper(props(false, "warning"), c);
        s.offer("INFO", "skip", "app.A", "t", null, null, 1);
        s.offer("WARN", "keep", "app.A", "t", null, null, 2);
        s.offer("ERROR", "own", LogShipper.OWN_PACKAGE + ".X", "t", null, null, 3);
        assertThat(c.entries).extracting(LogEntry::message).containsExactly("keep");
    }

    @Test
    void localOnlyLoggerIsNeverShipped() {
        Capture c = new Capture();
        LogShipper s = new LogShipper(props(false, "debug"), c);
        s.offer("WARN", "install code: ABCD-EFGH-JKLM", LogShipper.LOCAL_ONLY_LOGGER + ".installer", "t", null, null, 1);
        s.offer("WARN", "keep", "app.A", "t", null, null, 2);
        assertThat(c.entries).extracting(LogEntry::message).containsExactly("keep");
    }

    @Test
    void failingExporterNeverThrowsAndCountsDrops() {
        LogShipper s = new LogShipper(props(false, "error"), entry -> { throw new RuntimeException("down"); });
        s.offer("ERROR", "x", "app.A", "t", null, null, 1);
        assertThat(s.dropped()).isEqualTo(1);
    }

    @Test
    void exporterThatLogsDoesNotRecurse() {
        Capture c = new Capture();
        LogShipper[] ref = new LogShipper[1];
        ref[0] = new LogShipper(props(false, "error"), entry -> {
            c.send(entry);
            ref[0].offer("ERROR", "from exporter", "app.B", "t", null, null, 2);
        });
        ref[0].offer("ERROR", "first", "app.A", "t", null, null, 1);
        assertThat(c.entries).extracting(LogEntry::message).containsExactly("first");
    }

    @Test
    void asyncShipperDeliversInBackgroundAndDrainsOnShutdown() {
        Capture c = new Capture();
        LogShipper s = new LogShipper(props(true, "error"), c);
        for (int i = 0; i < 5; i++) s.offer("ERROR", "m" + i, "app.A", "t", null, null, i);
        s.shutdown();
        assertThat(c.entries).hasSize(5);
    }

    @Test
    void logbackAppenderForwardsRealLogEvents() {
        Capture c = new Capture();
        LogShipper s = new LogShipper(props(false, "error"), c);
        LogExportConfiguration.LogExportInstaller installer = new LogExportConfiguration.LogExportInstaller(s);
        installer.afterSingletonsInstantiated();
        try {
            assertThat(installer.isAttached()).isTrue();
            MDC.put("request_id", "r-1");
            LoggerFactory.getLogger("app.Test").error("payment failed for {}", 42, new RuntimeException("timeout"));
            LoggerFactory.getLogger("app.Test").info("not shipped");
        } finally {
            MDC.clear();
            installer.destroy();
        }
        assertThat(c.entries).hasSize(1);
        LogEntry e = c.entries.get(0);
        assertThat(e.message()).isEqualTo("payment failed for 42");
        assertThat(e.level()).isEqualTo("error");
        assertThat(e.context()).containsEntry("request_id", "r-1").containsKey("exception");
    }

    @Test
    void graylogTcpSendsNullTerminatedGelf() throws Exception {
        try (ServerSocket server = new ServerSocket(0)) {
            LogExportProperties.Graylog cfg = new LogExportProperties.Graylog();
            cfg.setHost("127.0.0.1");
            cfg.setPort(server.getLocalPort());
            GraylogLogExporter exporter = new GraylogLogExporter(cfg, new ObjectMapper());
            LogEntry entry = new LogEntry("warning", "disk low", "app.A", "main", Map.of("free", "1%"), 2_000L, "cms", "test", "h1");
            exporter.send(entry);
            try (Socket client = server.accept(); InputStream in = client.getInputStream()) {
                ByteArrayOutputStream buf = new ByteArrayOutputStream();
                int b;
                while ((b = in.read()) > 0) buf.write(b);
                Map<?, ?> gelf = new ObjectMapper().readValue(buf.toString(StandardCharsets.UTF_8), Map.class);
                assertThat(gelf.get("version")).isEqualTo("1.1");
                assertThat(gelf.get("short_message")).isEqualTo("disk low");
                assertThat(gelf.get("level")).isEqualTo(4);
                assertThat(gelf.get("host")).isEqualTo("h1");
                assertThat(gelf.get("_app")).isEqualTo("cms");
                assertThat((String) gelf.get("_context")).contains("free");
            } finally {
                exporter.close();
            }
        }
    }

    @Test
    void last9PayloadIsOtlpLogs() {
        Last9LogExporter exporter = new Last9LogExporter(new LogExportProperties.Last9(), new ObjectMapper());
        LogEntry entry = new LogEntry("error", "boom", "app.A", "main", Map.of("k", "v"), 3_000L, "cms", "prod", "h1");
        String json = new ObjectMapper().writeValueAsString(exporter.toOtlp(entry));
        assertThat(json).contains("\"resourceLogs\"").contains("\"severityText\":\"ERROR\"")
                .contains("\"timeUnixNano\":\"3000000000\"").contains("\"service.name\"").contains("\"stringValue\":\"boom\"");
    }
}
