package org.hashtagcms.core.logging;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.InetAddress;
import java.util.*;

/**
 * Builds {@link LogEntry}s from backend events: maps Java levels to PSR-3 names, applies
 * the minimum-level filter, turns a throwable into a plain map and redacts sensitive
 * context keys — the Java counterpart of PHP {@code LogEntryNormalizer}.
 */
public final class LogEntryNormalizer {

    /** PSR-3 level name to severity (lower is more severe), as in PHP. */
    private static final Map<String, Integer> WEIGHT = Map.of(
            "emergency", 0, "alert", 1, "critical", 2, "error", 3,
            "warning", 4, "notice", 5, "info", 6, "debug", 7);

    private static final int MAX_TRACE_CHARS = 16_000;

    private final LogExportProperties props;
    private final Set<String> redactKeys;
    private final String hostname;

    public LogEntryNormalizer(LogExportProperties props) {
        this.props = props;
        Set<String> keys = new HashSet<>();
        for (String k : props.getRedactKeys()) if (k != null) keys.add(k.toLowerCase(Locale.ROOT));
        this.redactKeys = keys;
        this.hostname = resolveHostname();
    }

    /** Java/SLF4J level name (TRACE, DEBUG, INFO, WARN, ERROR, FATAL) to the PSR-3 name. */
    public static String psrLevel(String javaLevel) {
        if (javaLevel == null) return "error";
        return switch (javaLevel.toUpperCase(Locale.ROOT)) {
            case "TRACE", "DEBUG", "ALL" -> "debug";
            case "INFO" -> "info";
            case "WARN", "WARNING" -> "warning";
            case "FATAL" -> "critical";
            default -> "error";
        };
    }

    public static boolean meetsMinLevel(String level, String minLevel) {
        int l = WEIGHT.getOrDefault(level == null ? "" : level.toLowerCase(Locale.ROOT), WEIGHT.get("error"));
        int min = WEIGHT.getOrDefault(minLevel == null ? "" : minLevel.toLowerCase(Locale.ROOT), WEIGHT.get("error"));
        return l <= min;
    }

    public boolean accepts(String psrLevel) {
        return meetsMinLevel(psrLevel, props.getMinLevel());
    }

    public LogEntry normalize(String psrLevel, String message, String logger, String thread,
                              Map<String, ?> mdc, Throwable thrown, long timestampMillis) {
        Map<String, Object> context = new LinkedHashMap<>();
        if (mdc != null) context.putAll(mdc);
        if (thrown != null) context.put("exception", throwable(thrown));
        @SuppressWarnings("unchecked")
        Map<String, Object> redacted = (Map<String, Object>) redact(context);
        return new LogEntry(psrLevel, message == null ? "" : message, logger, thread, redacted,
                timestampMillis, props.getApp(), props.getEnv(), hostname);
    }

    static Map<String, Object> throwable(Throwable t) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("class", t.getClass().getName());
        m.put("message", t.getMessage());
        StackTraceElement[] st = t.getStackTrace();
        if (st.length > 0) m.put("file", st[0].getFileName() + ":" + st[0].getLineNumber());
        StringWriter sw = new StringWriter();
        t.printStackTrace(new PrintWriter(sw));
        String trace = sw.toString();
        m.put("trace", trace.length() > MAX_TRACE_CHARS ? trace.substring(0, MAX_TRACE_CHARS) + "..." : trace);
        return m;
    }

    Object redact(Object value) {
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> out = new LinkedHashMap<>();
            for (Map.Entry<?, ?> e : map.entrySet()) {
                String key = String.valueOf(e.getKey());
                out.put(key, redactKeys.contains(key.toLowerCase(Locale.ROOT)) ? "[REDACTED]" : redact(e.getValue()));
            }
            return out;
        }
        if (value instanceof Collection<?> list) {
            List<Object> out = new ArrayList<>(list.size());
            for (Object o : list) out.add(redact(o));
            return out;
        }
        return value;
    }

    private static String resolveHostname() {
        try {
            return InetAddress.getLocalHost().getHostName();
        } catch (Exception e) {
            return null;
        }
    }
}
