package org.hashtagcms.admin.jobs.queue;

import com.github.kagkarlsson.scheduler.Scheduler;
import com.github.kagkarlsson.scheduler.SchedulerClient;
import com.github.kagkarlsson.scheduler.task.ExecutionComplete;
import com.github.kagkarlsson.scheduler.task.ExecutionOperations;
import com.github.kagkarlsson.scheduler.task.FailureHandler;
import com.github.kagkarlsson.scheduler.task.Task;
import com.github.kagkarlsson.scheduler.task.helper.OneTimeTask;
import com.github.kagkarlsson.scheduler.task.helper.RecurringTask;
import com.github.kagkarlsson.scheduler.task.helper.Tasks;
import com.github.kagkarlsson.scheduler.task.schedule.FixedDelay;
import lombok.extern.slf4j.Slf4j;

import javax.sql.DataSource;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@code htcms.jobs.driver=database} (default): jobs wait in the CMS database's
 * {@code scheduled_tasks} table, run by <a href="https://github.com/kagkarlsson/db-scheduler">db-scheduler</a>.
 * Every server that consumes claims due rows with a row lock, so a job runs on one server at a
 * time; a server that stops sending heartbeats (restart, crash) has its job taken over after
 * {@code heartbeat × 4}. Needs no server besides the database.
 */
@Slf4j
public class DatabaseJobQueue implements JobQueue {

    static final String TASK_PREFIX = "htcms-";

    /** Thrown from a task to make db-scheduler run it again later. */
    static final class RetryLater extends RuntimeException {
        final Duration delay;

        RetryLater(Duration delay) {
            super("retry in " + delay, null, false, false);
            this.delay = delay;
        }
    }

    private final DataSource dataSource;
    private final Collection<String> types;
    private final int threads;
    private final Duration pollInterval;
    private final Duration heartbeat;
    private final Runnable cleanup;
    private final Map<String, OneTimeTask<Void>> tasks = new LinkedHashMap<>();

    private volatile Scheduler scheduler;
    private volatile SchedulerClient client;
    private JobProcessor processor;

    public DatabaseJobQueue(DataSource dataSource, Collection<String> types, int threads, Duration pollInterval,
                            Duration heartbeat, Runnable cleanup) {
        this.dataSource = dataSource;
        this.types = List.copyOf(types);
        this.threads = Math.max(1, threads);
        this.pollInterval = pollInterval;
        this.heartbeat = heartbeat;
        this.cleanup = cleanup;
    }

    @Override
    public String driver() {
        return "database";
    }

    @Override
    public synchronized void start(JobProcessor processor, boolean consume) {
        this.processor = processor;
        if (scheduler != null || client != null) return;
        for (String type : types) {
            tasks.put(type, Tasks.oneTime(TASK_PREFIX + type)
                    .onFailure(new Reschedule<>())
                    .execute((instance, context) -> {
                        Duration retry = this.processor.attempt(type, instance.getId());
                        if (retry != null) throw new RetryLater(retry);
                    }));
        }
        List<Task<?>> known = new ArrayList<>(tasks.values());
        if (!consume) {
            client = SchedulerClient.Builder.create(dataSource, known).build();
            return;
        }
        RecurringTask<Void> cleanupTask = Tasks.recurring(TASK_PREFIX + "job-cleanup", FixedDelay.ofHours(6))
                .execute((instance, context) -> cleanup.run());
        Scheduler built = Scheduler.create(dataSource, known)
                .startTasks(cleanupTask)
                .threads(threads)
                .pollingInterval(pollInterval)
                .heartbeatInterval(heartbeat)
                .missedHeartbeatsLimit(4)
                .shutdownMaxWait(Duration.ofSeconds(10))
                .enableImmediateExecution()
                .build();
        built.start();
        scheduler = built;
        client = built;
        log.info("Background jobs: database queue started ({} thread(s), tasks {})", threads, tasks.keySet());
    }

    @Override
    public void push(String type, String jobId, Duration delay) {
        OneTimeTask<Void> task = tasks.get(type);
        if (task == null || client == null) throw new IllegalStateException("Background jobs are not started");
        client.schedule(task.instance(jobId), Instant.now().plus(delay == null ? Duration.ZERO : delay));
    }

    @Override
    public synchronized void stop() {
        if (scheduler != null) {
            // A job still running after shutdownMaxWait keeps its row; its heartbeat stops
            // and another server (or this one after the restart) picks it up.
            scheduler.stop();
        }
        scheduler = null;
        client = null;
        tasks.clear();
    }

    /** Runs the task again after the delay the processor asked for. */
    private static final class Reschedule<T> implements FailureHandler<T> {
        @Override
        public void onFailure(ExecutionComplete complete, ExecutionOperations<T> operations) {
            Duration delay = complete.getCause().filter(RetryLater.class::isInstance)
                    .map(e -> ((RetryLater) e).delay)
                    .orElse(Duration.ofSeconds(5));
            operations.reschedule(complete, Instant.now().plus(delay));
        }
    }
}
