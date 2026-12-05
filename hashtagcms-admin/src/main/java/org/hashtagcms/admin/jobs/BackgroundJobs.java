package org.hashtagcms.admin.jobs;

import com.github.kagkarlsson.scheduler.Scheduler;
import com.github.kagkarlsson.scheduler.task.ExecutionComplete;
import com.github.kagkarlsson.scheduler.task.ExecutionOperations;
import com.github.kagkarlsson.scheduler.task.FailureHandler;
import com.github.kagkarlsson.scheduler.task.Task;
import com.github.kagkarlsson.scheduler.task.helper.OneTimeTask;
import com.github.kagkarlsson.scheduler.task.helper.RecurringTask;
import com.github.kagkarlsson.scheduler.task.helper.Tasks;
import com.github.kagkarlsson.scheduler.task.schedule.FixedDelay;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Durable background jobs on <a href="https://github.com/kagkarlsson/db-scheduler">db-scheduler</a>.
 *
 * <p>{@link #enqueue} writes a {@code background_jobs} row (status and progress) and a
 * {@code scheduled_tasks} row (the queue). Every server runs a scheduler that claims due
 * rows with a row lock, so a job runs on one server at a time. While it runs, the server
 * renews a heartbeat; if the heartbeats stop (restart, crash) another server takes the job
 * over within about {@code htcms.jobs.heartbeat-seconds} &times; 4. A failed attempt is
 * retried after {@code htcms.jobs.retry-delay-seconds} &times; attempt, up to
 * {@code htcms.jobs.tries} attempts in all, and the handler resumes from the last step it saved.</p>
 *
 * <p>The scheduler starts once the CMS is installed: when the web app is ready if it
 * already is, otherwise on the first {@link #enqueue}. Finished jobs are deleted after
 * {@code htcms.jobs.retention-days}.</p>
 */
@Slf4j
@Component
public class BackgroundJobs {

    static final String TASK_PREFIX = "htcms-";

    private final DataSource dataSource;
    private final BackgroundJobStore store;
    private final Map<String, BackgroundJobHandler> handlers = new LinkedHashMap<>();
    private final Map<String, OneTimeTask<Void>> tasks = new LinkedHashMap<>();

    @Value("${htcms.jobs.threads:2}") private int threads = 2;
    @Value("${htcms.jobs.polling-interval-seconds:5}") private long pollingSeconds = 5;
    @Value("${htcms.jobs.heartbeat-seconds:30}") private long heartbeatSeconds = 30;
    @Value("${htcms.jobs.tries:3}") private int tries = 3;
    @Value("${htcms.jobs.retry-delay-seconds:5}") private long retryDelaySeconds = 5;
    @Value("${htcms.jobs.retention-days:7}") private long retentionDays = 7;

    private volatile Scheduler scheduler;

    public BackgroundJobs(DataSource dataSource, BackgroundJobStore store, List<BackgroundJobHandler> handlers) {
        this.dataSource = dataSource;
        this.store = store;
        for (BackgroundJobHandler handler : handlers) {
            this.handlers.put(handler.type(), handler);
            this.tasks.put(handler.type(), Tasks.oneTime(TASK_PREFIX + handler.type())
                    .onFailure(new RetryLater<>())
                    .execute((instance, context) -> runJob(handler, instance.getId())));
        }
    }

    /** A new job id with the given prefix, e.g. {@code clone_…}. */
    public static String newJobId(String prefix) {
        return prefix + "_" + UUID.randomUUID().toString().replace("-", "");
    }

    /**
     * Queues a job and returns its id. {@code jobId} may be null to have one made. The job
     * runs on whichever server claims it first, usually this one within a second.
     */
    public String enqueue(String type, String jobId, Map<String, Object> payload, Long createdBy) {
        BackgroundJobHandler handler = handlers.get(type);
        if (handler == null) throw new IllegalArgumentException("Unknown background job type: " + type);
        String id = jobId != null && !jobId.isBlank() ? jobId : newJobId(type.replace("-", ""));
        Map<String, Object> data = payload == null ? Map.of() : payload;
        ensureStarted();
        store.create(id, type, data, handler.totalSteps(data), createdBy);
        try {
            scheduler.schedule(tasks.get(type).instance(id), Instant.now());
        } catch (RuntimeException e) {
            store.fail(id, "Could not queue the job: " + e.getMessage());
            throw e;
        }
        return id;
    }

    /** The job's status map (see {@link BackgroundJobStore#toStatus}), if it exists and is of {@code type}. */
    public Optional<Map<String, Object>> status(String jobId, String type) {
        return store.find(jobId)
                .filter(job -> type == null || type.equals(job.type()))
                .map(BackgroundJobStore::toStatus);
    }

    /**
     * Starts the scheduler when a web app is up and the CMS is installed. Command-line runs
     * ({@code ./htcms ...}, no web server) never start it: their scheduler threads would keep
     * the process from exiting, and a short-lived process should not claim jobs.
     */
    @EventListener(ApplicationReadyEvent.class)
    public void startIfInstalled(ApplicationReadyEvent event) {
        if (event != null && !(event.getApplicationContext() instanceof org.springframework.web.context.WebApplicationContext)) {
            return;
        }
        try {
            if (BackgroundJobSchema.cmsInstalled(dataSource)) ensureStarted();
        } catch (Exception e) {
            log.warn("Background jobs: scheduler not started: {}", e.getMessage());
        }
    }

    /** Creates the job tables if needed and starts this server's scheduler (once). */
    synchronized void ensureStarted() {
        if (scheduler != null) return;
        BackgroundJobSchema.ensure(dataSource);
        RecurringTask<Void> cleanup = Tasks.recurring(TASK_PREFIX + "job-cleanup", FixedDelay.ofHours(6))
                .execute((instance, context) -> {
                    int removed = store.deleteFinishedBefore(Instant.now().minus(Math.max(1, retentionDays), ChronoUnit.DAYS));
                    if (removed > 0) log.info("Background jobs: removed {} finished job(s)", removed);
                });
        Duration heartbeat = Duration.ofSeconds(Math.max(5, heartbeatSeconds));
        Scheduler built = Scheduler.create(dataSource, new ArrayList<Task<?>>(tasks.values()))
                .startTasks(cleanup)
                .threads(Math.max(1, threads))
                .pollingInterval(Duration.ofSeconds(Math.max(1, pollingSeconds)))
                .heartbeatInterval(heartbeat)
                .missedHeartbeatsLimit(4)
                .shutdownMaxWait(Duration.ofSeconds(10))
                .enableImmediateExecution()
                .build();
        built.start();
        scheduler = built;
        log.info("Background jobs: scheduler started ({} thread(s), tasks {})", Math.max(1, threads), tasks.keySet());
    }

    @PreDestroy
    public synchronized void stop() {
        if (scheduler != null) {
            // A job still running after shutdownMaxWait keeps its row; its heartbeat stops
            // and another server (or this one after the restart) picks it up.
            scheduler.stop();
            scheduler = null;
        }
    }

    boolean isStarted() {
        return scheduler != null;
    }

    /**
     * One attempt at a job. Returns normally when the job is finished (completed, or failed
     * for good) so the scheduler drops it; throws when it should be retried.
     */
    void runJob(BackgroundJobHandler handler, String jobId) {
        Optional<BackgroundJob> existing = store.find(jobId);
        if (existing.isEmpty()) {
            log.warn("Background job {} has no background_jobs row; dropping it", jobId);
            return;
        }
        if (existing.get().finished()) return;

        BackgroundJob job = store.beginAttempt(jobId);
        JobContext context = new JobContext(job, store);
        int maxTries = Math.max(1, tries);
        if (job.attempts() > maxTries) {
            failForGood(handler, context, job.message() != null ? job.message()
                    : "Stopped after " + maxTries + " attempts (the server running it went away)");
            return;
        }
        try {
            List<Map<String, Object>> results = handler.run(context);
            store.complete(jobId, results != null ? results : List.of());
        } catch (PermanentJobFailure | IllegalArgumentException e) {
            failForGood(handler, context, e.getMessage());
        } catch (Exception e) {
            String message = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
            if (job.attempts() >= maxTries) {
                log.error("Background job {} ({}) failed after {} attempt(s): {}", jobId, handler.type(), job.attempts(), message, e);
                failForGood(handler, context, message);
                return;
            }
            log.warn("Background job {} ({}) attempt {}/{} failed: {}", jobId, handler.type(), job.attempts(), maxTries, message);
            store.retrying(jobId, message);
            throw e instanceof RuntimeException re ? re : new RuntimeException(message, e);
        }
    }

    private void failForGood(BackgroundJobHandler handler, JobContext context, String message) {
        store.fail(context.jobId(), message);
        try {
            handler.onFailed(context, message);
        } catch (Exception e) {
            log.warn("Background job {}: failure callback threw: {}", context.jobId(), e.getMessage());
        }
    }

    /** Retries after {@code retry-delay-seconds × attempt}; {@link #runJob} decides when to stop. */
    private final class RetryLater<T> implements FailureHandler<T> {
        @Override
        public void onFailure(ExecutionComplete complete, ExecutionOperations<T> operations) {
            int attempt = complete.getExecution().consecutiveFailures + 1;
            Duration delay = Duration.ofSeconds(Math.max(0, retryDelaySeconds)).multipliedBy(attempt);
            operations.reschedule(complete, Instant.now().plus(delay));
        }
    }
}
