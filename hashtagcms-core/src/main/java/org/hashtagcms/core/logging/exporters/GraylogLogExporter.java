package org.hashtagcms.core.logging.exporters;

import org.hashtagcms.core.logging.LogEntry;
import org.hashtagcms.core.logging.LogExportProperties;
import org.hashtagcms.core.logging.LogExporter;
import tools.jackson.databind.ObjectMapper;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.zip.GZIPOutputStream;

/**
 * Ships entries to Graylog as GELF 1.1 over TCP (null-byte framed) or UDP (gzip, chunked
 * when larger than one datagram) — the Java counterpart of PHP {@code GraylogExporter}.
 */
public class GraylogLogExporter implements LogExporter {

    /** RFC 5424 severities by PSR-3 name. */
    private static final Map<String, Integer> SYSLOG = Map.of(
            "emergency", 0, "alert", 1, "critical", 2, "error", 3,
            "warning", 4, "notice", 5, "info", 6, "debug", 7);
    private static final int UDP_CHUNK = 8154;
    private static final int UDP_MAX_CHUNKS = 128;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final LogExportProperties.Graylog cfg;
    private final ObjectMapper mapper;
    private Socket tcp;
    private DatagramSocket udp;

    public GraylogLogExporter(LogExportProperties.Graylog cfg, ObjectMapper mapper) {
        this.cfg = cfg;
        this.mapper = mapper;
    }

    @Override
    public synchronized void send(LogEntry entry) throws Exception {
        if (cfg.getHost() == null || cfg.getHost().isBlank()) return;
        byte[] json = mapper.writeValueAsBytes(toGelf(entry));
        if ("udp".equalsIgnoreCase(cfg.getProtocol())) {
            sendUdp(json);
        } else {
            sendTcp(json);
        }
    }

    /** The GELF 1.1 document for one entry. */
    public Map<String, Object> toGelf(LogEntry e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("version", "1.1");
        m.put("host", e.hostname() != null ? e.hostname() : "hashtagcms");
        m.put("short_message", e.message().isEmpty() ? "(empty)" : e.message());
        m.put("timestamp", e.timestampMillis() / 1000.0);
        m.put("level", SYSLOG.getOrDefault(e.level().toLowerCase(Locale.ROOT), 3));
        if (e.app() != null) m.put("_app", e.app());
        if (e.env() != null) m.put("_env", e.env());
        if (e.logger() != null) m.put("_logger", e.logger());
        if (e.thread() != null) m.put("_thread", e.thread());
        if (e.context() != null && !e.context().isEmpty()) m.put("_context", mapper.writeValueAsString(e.context()));
        return m;
    }

    private void sendTcp(byte[] json) throws Exception {
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                if (tcp == null || tcp.isClosed()) {
                    Socket s = new Socket();
                    s.connect(new InetSocketAddress(cfg.getHost(), cfg.getPort()), cfg.getConnectTimeoutMillis());
                    s.setSoTimeout(cfg.getConnectTimeoutMillis());
                    tcp = s;
                }
                OutputStream out = tcp.getOutputStream();
                out.write(json);
                out.write(0);
                out.flush();
                return;
            } catch (Exception ex) {
                close();
                if (attempt == 1) throw ex;
            }
        }
    }

    private void sendUdp(byte[] json) throws Exception {
        if (udp == null) udp = new DatagramSocket();
        byte[] payload = gzip(json);
        InetSocketAddress to = new InetSocketAddress(cfg.getHost(), cfg.getPort());
        if (payload.length <= UDP_CHUNK) {
            udp.send(new DatagramPacket(payload, payload.length, to));
            return;
        }
        int chunks = (payload.length + UDP_CHUNK - 1) / UDP_CHUNK;
        if (chunks > UDP_MAX_CHUNKS) return; // too large for GELF UDP; dropped
        byte[] id = new byte[8];
        RANDOM.nextBytes(id);
        for (int i = 0; i < chunks; i++) {
            int from = i * UDP_CHUNK;
            int len = Math.min(UDP_CHUNK, payload.length - from);
            byte[] dgram = new byte[12 + len];
            dgram[0] = 0x1e;
            dgram[1] = 0x0f;
            System.arraycopy(id, 0, dgram, 2, 8);
            dgram[10] = (byte) i;
            dgram[11] = (byte) chunks;
            System.arraycopy(payload, from, dgram, 12, len);
            udp.send(new DatagramPacket(dgram, dgram.length, to));
        }
    }

    private static byte[] gzip(byte[] in) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream(in.length / 2 + 16);
        try (GZIPOutputStream gz = new GZIPOutputStream(bos)) {
            gz.write(in);
        }
        return bos.toByteArray();
    }

    @Override
    public synchronized void close() {
        try {
            if (tcp != null) tcp.close();
        } catch (Exception ignored) {
            // closing anyway
        }
        tcp = null;
        if (udp != null) udp.close();
        udp = null;
    }

    static String utf8(byte[] b) {
        return new String(b, StandardCharsets.UTF_8);
    }
}
