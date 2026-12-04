package org.hashtagcms.admin.service;

import org.hashtagcms.core.event.siteclone.SiteCloningCompletedEvent;
import org.hashtagcms.core.event.siteclone.SiteCloningFailedEvent;
import org.hashtagcms.core.event.siteclone.SiteCloningProgressEvent;
import org.hashtagcms.core.event.siteclone.SiteCloningStartedEvent;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * In-memory status store for background site-clone jobs, kept up to date by listening
 * for the {@code SiteCloning*} events {@link SiteClonerService#cloneSiteAsync} publishes
 * — the Java counterpart of the PHP listeners under {@code Listeners/SiteCloner}.
 *
 * <p>A single-instance, in-memory store: fine for the admin UI polling its own job, not
 * for a multi-instance deployment sharing one job's progress across nodes. Statuses are
 * lost on restart (a job running at that moment is lost with them).</p>
 *
 * <p>To stay bounded, finished jobs are evicted {@code cms.site-cloner.job-ttl-minutes}
 * (default 60) after their last update, unfinished ones after that TTL plus the clone
 * timeout, and the oldest entries are dropped past {@code cms.site-cloner.max-jobs}
 * (default 500). Eviction runs lazily on {@link #register} and {@link #get}.</p>
 */
@Component
public class SiteCloneJobRegistry {

    private final Map<String, Map<String, Object>> jobs = new ConcurrentHashMap<>();
    /** Last-update time per job, kept apart so it never leaks into the polled status. */
    private final Map<String, Long> touched = new ConcurrentHashMap<>();

    private final long ttlMillis;
    private final long staleMillis;
    private final int maxJobs;
    private final java.util.function.LongSupplier clock;

    public SiteCloneJobRegistry() {
        this(60, 3600, 500, System::currentTimeMillis);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public SiteCloneJobRegistry(@Value("${cms.site-cloner.job-ttl-minutes:60}") long ttlMinutes,
                                @Value("${cms.site-cloner.timeout-seconds:3600}") long timeoutSeconds,
                                @Value("${cms.site-cloner.max-jobs:500}") int maxJobs) {
        this(ttlMinutes, timeoutSeconds, maxJobs, System::currentTimeMillis);
    }

    SiteCloneJobRegistry(long ttlMinutes, long timeoutSeconds, int maxJobs, java.util.function.LongSupplier clock) {
        this.ttlMillis = Math.max(1, ttlMinutes) * 60_000L;
        this.staleMillis = this.ttlMillis + Math.max(0, timeoutSeconds) * 1000L;
        this.maxJobs = Math.max(1, maxJobs);
        this.clock = clock;
    }

    /** Registers a job as "queued" right after it's handed to the executor. */
    public void register(String jobId, Long sourceSiteId, Long targetSiteId) {
        Map<String, Object> status = new ConcurrentHashMap<>();
        status.put("job_id", jobId);
        status.put("status", "queued");
        status.put("source_site_id", sourceSiteId);
        status.put("target_site_id", targetSiteId);
        evictExpired();
        jobs.put(jobId, status);
        touched.put(jobId, clock.getAsLong());
        trimToMax();
    }

    /** Status for a job id, or {@code null} if unknown/expired. */
    public Map<String, Object> get(String jobId) {
        evictExpired();
        return jobId == null ? null : jobs.get(jobId);
    }

    /** Number of jobs currently tracked. */
    public int size() {
        return jobs.size();
    }

    void evictExpired() {
        long now = clock.getAsLong();
        for (Map.Entry<String, Long> e : touched.entrySet()) {
            Map<String, Object> status = jobs.get(e.getKey());
            Object st = status != null ? status.get("status") : null;
            boolean finished = "completed".equals(st) || "failed".equals(st);
            long age = now - e.getValue();
            if (status == null || age > (finished ? ttlMillis : staleMillis)) {
                remove(e.getKey());
            }
        }
    }

    private void trimToMax() {
        while (jobs.size() > maxJobs) {
            touched.entrySet().stream()
                    .min(Map.Entry.comparingByValue())
                    .map(Map.Entry::getKey)
                    .ifPresentOrElse(this::remove, () -> jobs.clear());
        }
    }

    private void remove(String jobId) {
        jobs.remove(jobId);
        touched.remove(jobId);
    }

    @EventListener
    public void onStarted(SiteCloningStartedEvent event) {
        update(event.jobId(), status -> {
            status.put("status", "processing");
            status.put("started_at", Instant.now().toString());
        });
    }

    @EventListener
    public void onProgress(SiteCloningProgressEvent event) {
        update(event.jobId(), status -> status.put("progress", Map.of(
                "step", event.step(),
                "step_index", event.stepIndex(),
                "total_steps", event.totalSteps(),
                "message", event.message())));
    }

    @EventListener
    public void onCompleted(SiteCloningCompletedEvent event) {
        update(event.jobId(), status -> {
            status.put("status", "completed");
            status.put("results", event.results());
            status.put("finished_at", Instant.now().toString());
        });
    }

    @EventListener
    public void onFailed(SiteCloningFailedEvent event) {
        update(event.jobId(), status -> {
            status.put("status", "failed");
            status.put("message", event.message());
            status.put("finished_at", Instant.now().toString());
        });
    }

    private void update(String jobId, Consumer<Map<String, Object>> mutator) {
        if (jobId == null) {
            return;
        }
        Map<String, Object> status = jobs.get(jobId);
        if (status != null) {
            mutator.accept(status);
            touched.put(jobId, clock.getAsLong());
        }
    }
}
