package org.hashtagcms.admin.jobs;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.hashtagcms.admin.jobs.queue.DatabaseJobQueue;
import org.hashtagcms.admin.jobs.queue.JobQueue;
import org.hashtagcms.admin.jobs.queue.RedisJobQueue;
import org.hashtagcms.admin.jobs.queue.SqsJobQueue;
import org.hashtagcms.admin.jobs.queue.SyncJobQueue;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Durable background jobs.
 *
 * <p>{@link #enqueue} writes a {@code background_jobs} row (status and progress) and puts the job
 * on a queue. The queue is chosen with {@code htcms.jobs.driver} (PHP: {@code QUEUE_CONNECTION}):
 * {@code database} (default, db-scheduler on the CMS database), {@code redis}, {@code sqs} or
 * {@code sync} (see {@link JobQueue}). A job runs on one server at a time. While it runs, the
 * server renews a heartbeat; if the heartbeats stop (restart, crash) another server takes the job
 * over within about {@code htcms.jobs.heartbeat-seconds} &times; 4. A failed attempt is
 * retried after {@code htcms.jobs.retry-delay-seconds} &times; attempt, up to
 * {@code htcms.jobs.tries} attempts in all, and the handler resumes from the last step it saved.</p>
 *
 * <p>The queue starts once the CMS is installed: when the web app is ready if it already is,
 * otherwise on the first {@link #enqueue}. A server with {@code htcms.jobs.consume=false} only
 * queues jobs and leaves running them to the others. Finished jobs are deleted after
 * {@code htcms.jobs.retention-days}.</p>
 */
@Slf4j
@Component
public class BackgroundJobs {

    static final String TASK_PREFIX = "htcms-";

    private final DataSource dataSource;
    private final BackgroundJobStore store;
    private final ObjectProvider<StringRedisTemplate> redis;
    private final Map<String, BackgroundJobHandler> handlers = new LinkedHashMap<>();

    @Value("${htcms.jobs.threads:2}") private int threads = 2;
    @Value("${htcms.jobs.polling-interval-seconds:5}") private long pollingSeconds = 5;
    @Value("${htcms.jobs.heartbeat-seconds:30}") private long heartbeatSeconds = 30;
    @Value("${htcms.jobs.tries:3}") private int tries = 3;
    @Value("${htcms.jobs.retry-delay-seconds:5}") private long retryDelaySeconds = 5;
    @Value("${htcms.jobs.retention-days:7}") private long retentionDays = 7;
    @Value("${htcms.jobs.driver:database}") private String driver = "database";
    @Value("${htcms.jobs.consume:true}") private boolean consume = true;
    @Value("${htcms.jobs.redis.queue:htcms:jobs}") private String redisQueue = "htcms:jobs";
    @Value("${htcms.jobs.sqs.queue-url:}") private String sqsQueueUrl = "";
    @Value("${htcms.jobs.sqs.region:}") private String sqsRegion = "";
    @Value("${htcms.jobs.sqs.access-key:}") private String sqsAccessKey = "";
    @Value("${htcms.jobs.sqs.secret-key:}") private String sqsSecretKey = "";
    @Value("${htcms.jobs.sqs.session-token:}") private String sqsSessionToken = "";
    @Value("${htcms.jobs.sqs.endpoint:}") private String sqsEndpoint = "";
    @Value("${htcms.jobs.sqs.wait-seconds:20}") private int sqsWaitSeconds = 20;

    private volatile JobQueue queue;
    private ScheduledExecutorService cleanup;

    public BackgroundJobs(DataSource dataSource, BackgroundJobStore store, List<BackgroundJobHandler> handlers) {
        this(dataSource, store, handlers, null);
    }

    @Autowired
    public BackgroundJobs(DataSource dataSource, BackgroundJobStore store, List<BackgroundJobHandler> handlers,
                          ObjectProvider<StringRedisTemplate> redis) {
        this.dataSource = dataSource;
        this.store = store;
        this.redis = redis;
        for (BackgroundJobHandler handler : handlers) {
            this.handlers.put(handler.type(), handler);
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
        JobQueue jobQueue = ensureStarted();
        store.create(id, type, data, handler.totalSteps(data), createdBy);
        try {
            jobQueue.push(type, id, Duration.ZERO);
        } catch (RuntimeException e) {
            // A sync job that throws has already recorded its own failure.
            if (store.find(id).map(BackgroundJob::finished).orElse(false)) throw e;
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
     * Starts the queue when a web app is up and the CMS is installed. Command-line runs
     * ({@code ./htcms ...}, no web server) never start it: their worker threads would keep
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
            log.error("Background jobs: queue not started: {}", e.getMessage());
        }
    }

    /** Creates the job tables if needed and starts this server's queue (once). */
    synchronized JobQueue ensureStarted() {
        if (queue != null) return queue;
        BackgroundJobSchema.ensure(dataSource);
        JobQueue built = createQueue();
        built.start(this::attempt, consume);
        if (consume && !(built instanceof DatabaseJobQueue)) {
            // The database driver cleans up with its own recurring task.
            cleanup = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "htcms-jobs-cleanup");
                t.setDaemon(true);
                return t;
            });
            cleanup.scheduleWithFixedDelay(this::deleteOldJobs, 1, 6 * 60, TimeUnit.MINUTES);
        }
        queue = built;
        if (!consume) log.info("Background jobs: {} queue ready; this server only queues jobs (htcms.jobs.consume=false)", built.driver());
        return built;
    }

    /** The queue named by {@code htcms.jobs.driver}. */
    JobQueue createQueue() {
        Duration heartbeat = Duration.ofSeconds(Math.max(5, heartbeatSeconds));
        Duration polling = Duration.ofSeconds(Math.max(1, pollingSeconds));
        int workers = Math.max(1, threads);
        String name = driver == null || driver.isBlank() ? "database" : driver.trim().toLowerCase(Locale.ROOT);
        return switch (name) {
            case "database", "db", "jdbc" -> new DatabaseJobQueue(dataSource, handlers.keySet(), workers, polling, heartbeat,
                    this::deleteOldJobs);
            case "redis" -> {
                StringRedisTemplate template = redis == null ? null : redis.getIfAvailable();
                if (template == null) {
                    throw new IllegalStateException("htcms.jobs.driver=redis needs Redis: set htcms.redis.enabled=true "
                            + "(env REDIS_ENABLED) and spring.data.redis.host/port");
                }
                yield new RedisJobQueue(template, redisQueue, workers, polling, heartbeat);
            }
            case "sqs" -> new SqsJobQueue(sqsQueueUrl, sqsRegion, sqsAccessKey, sqsSecretKey, sqsSessionToken, sqsEndpoint,
                    sqsWaitSeconds, workers, polling, heartbeat, null);
            case "sync" -> new SyncJobQueue();
            default -> throw new IllegalStateException("Unknown htcms.jobs.driver '" + driver
                    + "': use database, redis, sqs or sync");
        };
    }

    private void deleteOldJobs() {
        try {
            int removed = store.deleteFinishedBefore(Instant.now().minus(Math.max(1, retentionDays), ChronoUnit.DAYS));
            if (removed > 0) log.info("Background jobs: removed {} finished job(s)", removed);
        } catch (Exception e) {
            log.warn("Background jobs: cleanup failed: {}", e.getMessage());
        }
    }

    @PreDestroy
    public synchronized void stop() {
        if (queue != null) queue.stop();
        queue = null;
        if (cleanup != null) cleanup.shutdownNow();
        cleanup = null;
    }

    boolean isStarted() {
        return queue != null;
    }

    /** The running queue's driver name, or {@code null} before it starts. */
    public String driver() {
        JobQueue current = queue;
        return current == null ? null : current.driver();
    }

    /**
     * One attempt for a {@link JobQueue}: {@code null} when the job is finished, else the delay
     * before the next attempt ({@code retry-delay-seconds × attempts so far}).
     */
    Duration attempt(String type, String jobId) {
        BackgroundJobHandler handler = handlers.get(type);
        if (handler == null) {
            log.warn("Background job {} has unknown type {}; dropping it", jobId, type);
            return null;
        }
        try {
            runJob(handler, jobId);
            return null;
        } catch (RuntimeException e) {
            int attempts = store.find(jobId).map(BackgroundJob::attempts).orElse(1);
            return Duration.ofSeconds(Math.max(0, retryDelaySeconds)).multipliedBy(Math.max(1, attempts));
        }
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
}
