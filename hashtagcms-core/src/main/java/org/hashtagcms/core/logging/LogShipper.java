package org.hashtagcms.core.logging;

import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Takes log events from the backend appenders, filters and normalizes them and hands
 * them to the configured {@link LogExporter} — the Java counterpart of PHP's
 * {@code ExportLogEntry} listener plus the queued {@code ShipLogEntryJob}.
 *
 * <p>Never throws and never logs: a failing destination is counted in {@link #dropped()}
 * and otherwise ignored, so it can't break requests or feed back into this pipeline.
 * Events logged from this package, or from the shipping thread itself, are ignored for the
 * same reason. In async mode a full buffer drops the entry instead of blocking.</p>
 */
public class LogShipper {

    static final String OWN_PACKAGE = LogShipper.class.getPackageName();

    /**
     * Logger name for messages that must stay in the local log and never be shipped, such
     * as the installer's one-time code. Any logger under this name is skipped.
     */
    public static final String LOCAL_ONLY_LOGGER = "org.hashtagcms.localonly";
    private static final ThreadLocal<Boolean> SHIPPING = ThreadLocal.withInitial(() -> false);

    private final LogExportProperties props;
    private final LogEntryNormalizer normalizer;
    private final LogExporter exporter;
    private final BlockingQueue<LogEntry> queue;
    private final Thread worker;
    private final AtomicLong dropped = new AtomicLong();
    private volatile boolean running = true;

    public LogShipper(LogExportProperties props, LogExporter exporter) {
        this.props = props;
        this.normalizer = new LogEntryNormalizer(props);
        this.exporter = exporter;
        if (props.isAsync()) {
            this.queue = new ArrayBlockingQueue<>(Math.max(1, props.getQueueCapacity()));
            this.worker = new Thread(this::drainLoop, "htcms-log-export");
            this.worker.setDaemon(true);
            this.worker.start();
        } else {
            this.queue = null;
            this.worker = null;
        }
    }

    /** Called by the appenders for every event. {@code javaLevel} is TRACE..FATAL. */
    public void offer(String javaLevel, String message, String logger, String thread,
                      Map<String, ?> mdc, Throwable thrown, long timestampMillis) {
        if (!running || SHIPPING.get()) return;
        if (logger != null && (logger.startsWith(OWN_PACKAGE) || logger.startsWith(LOCAL_ONLY_LOGGER))) return;
        try {
            String level = LogEntryNormalizer.psrLevel(javaLevel);
            if (!normalizer.accepts(level)) return;
            LogEntry entry = normalizer.normalize(level, message, logger, thread, mdc, thrown, timestampMillis);
            if (queue != null) {
                if (!queue.offer(entry)) dropped.incrementAndGet();
            } else {
                ship(entry);
            }
        } catch (Throwable t) {
            dropped.incrementAndGet();
        }
    }

    private void drainLoop() {
        SHIPPING.set(true);
        while (running || (queue != null && !queue.isEmpty())) {
            try {
                LogEntry e = queue.poll(500, TimeUnit.MILLISECONDS);
                if (e != null) ship(e);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                break;
            } catch (Throwable ignored) {
                dropped.incrementAndGet();
            }
        }
    }

    private void ship(LogEntry entry) {
        boolean outer = !SHIPPING.get();
        SHIPPING.set(true);
        try {
            exporter.send(entry);
        } catch (Throwable t) {
            // Swallowed on purpose: see class doc.
            dropped.incrementAndGet();
        } finally {
            if (outer) SHIPPING.set(false);
        }
    }

    /** Entries that could not be queued or delivered. */
    public long dropped() {
        return dropped.get();
    }

    /** Entries waiting to be shipped (async mode). */
    public int pending() {
        return queue != null ? queue.size() : 0;
    }

    public LogExportProperties properties() {
        return props;
    }

    /** Stops accepting events, ships what is queued (up to 5 s) and closes the exporter. */
    public void shutdown() {
        running = false;
        if (worker != null) {
            try {
                worker.join(5000);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
            }
        }
        try {
            exporter.close();
        } catch (Throwable ignored) {
            // shutting down
        }
    }
}
