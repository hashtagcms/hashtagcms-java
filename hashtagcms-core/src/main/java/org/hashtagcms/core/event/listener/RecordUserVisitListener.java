package org.hashtagcms.core.event.listener;

import jakarta.annotation.PreDestroy;
import org.hashtagcms.core.event.UserVisitEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.LongAdder;

/**
 * Default listener for {@link UserVisitEvent} — the Java counterpart of the PHP
 * {@code RecordUserVisit} listener: increments {@code read_count} for the visited
 * category/page. A host app can add its own {@code @EventListener}s alongside it for
 * extra analytics.
 *
 * <p>Visits are not written on the request thread. They are counted in memory and
 * flushed every {@code htcms.analytics.flush-interval-seconds} (default 10) as one
 * {@code UPDATE ... read_count = read_count + n} per visited row, so a busy page costs
 * one write per interval instead of one per request. Pending counts are flushed on
 * shutdown. Set the interval to {@code 0} to write synchronously.</p>
 */
@Slf4j
@Component
public class RecordUserVisitListener {

    private static final String CATEGORY_SQL = "UPDATE categories SET read_count = read_count + ? WHERE id = ?";
    private static final String PAGE_SQL = "UPDATE pages SET read_count = read_count + ? WHERE id = ?";

    private final JdbcTemplate jdbcTemplate;
    private final Map<Long, LongAdder> categoryVisits = new ConcurrentHashMap<>();
    private final Map<Long, LongAdder> pageVisits = new ConcurrentHashMap<>();
    private final ScheduledExecutorService flusher;
    private final boolean synchronous;

    /** Buffered listener; call {@link #flush()} to write pending counts (tests, shutdown). */
    public RecordUserVisitListener(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
        this.flusher = null;
        this.synchronous = false;
    }

    @org.springframework.beans.factory.annotation.Autowired
    public RecordUserVisitListener(JdbcTemplate jdbcTemplate,
                                   @Value("${htcms.analytics.flush-interval-seconds:10}") long flushIntervalSeconds) {
        this.jdbcTemplate = jdbcTemplate;
        if (flushIntervalSeconds > 0) {
            this.flusher = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "user-visit-flush");
                t.setDaemon(true);
                return t;
            });
            this.flusher.scheduleWithFixedDelay(this::flush, flushIntervalSeconds, flushIntervalSeconds, TimeUnit.SECONDS);
        } else {
            this.flusher = null;
        }
        this.synchronous = flushIntervalSeconds <= 0;
    }

    @EventListener
    public void onUserVisit(UserVisitEvent event) {
        if (event == null) return;
        Map<Long, LongAdder> target = switch (String.valueOf(event.type())) {
            case "category" -> categoryVisits;
            case "page" -> pageVisits;
            default -> null;
        };
        if (target == null) return;
        target.computeIfAbsent(event.id(), k -> new LongAdder()).increment();
        if (synchronous) flush();
    }

    /** Writes every pending visit count. Never throws: analytics must not break requests. */
    public void flush() {
        drain(categoryVisits, CATEGORY_SQL, "category");
        drain(pageVisits, PAGE_SQL, "page");
    }

    private void drain(Map<Long, LongAdder> visits, String sql, String type) {
        for (Long id : visits.keySet()) {
            LongAdder adder = visits.remove(id);
            if (adder == null) continue;
            long n = adder.sum();
            if (n <= 0) continue;
            try {
                jdbcTemplate.update(sql, n, id);
            } catch (Exception e) {
                log.warn("Failed to record user visit ({} {} x{}): {}", type, id, n, e.getMessage());
            }
        }
    }

    @PreDestroy
    public void shutdown() {
        if (flusher != null) flusher.shutdownNow();
        flush();
    }
}
