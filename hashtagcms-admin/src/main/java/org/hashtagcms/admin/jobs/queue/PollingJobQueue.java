package org.hashtagcms.admin.jobs.queue;

import lombok.extern.slf4j.Slf4j;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Worker threads for a queue that lives outside the CMS database (Redis, SQS). Each worker
 * reserves one job, renews its lease every heartbeat while it runs, then deletes it (finished) or
 * releases it with a delay (retry). A job whose server dies is handed out again when its lease,
 * {@code heartbeat × 4}, runs out.
 */
@Slf4j
public abstract class PollingJobQueue implements JobQueue {

    /** A job taken from the queue; {@code handle} is whatever the driver needs to finish it. */
    protected record Reserved(String type, String jobId, Object handle) {
    }

    protected final int threads;
    protected final Duration pollInterval;
    protected final Duration heartbeat;

    private final Object wakeLock = new Object();
    /** When the queue last logged that it could not be read: an outage logs once a minute, not every poll. */
    private final AtomicLong lastReadWarning = new AtomicLong();
    private final List<Thread> workers = new ArrayList<>();
    private ScheduledExecutorService heartbeats;
    private volatile boolean running;
    private JobProcessor processor;

    protected PollingJobQueue(int threads, Duration pollInterval, Duration heartbeat) {
        this.threads = Math.max(1, threads);
        this.pollInterval = pollInterval;
        this.heartbeat = heartbeat;
    }

    /** How long a reserved job stays hidden from other workers without a heartbeat. */
    protected Duration lease() {
        return heartbeat.multipliedBy(4);
    }

    /** Takes the next due job, or returns {@code null} when there is none (it may wait a while first). */
    protected abstract Reserved reserve() throws Exception;

    /** Keeps a running job reserved for another {@link #lease()}. */
    protected abstract void extend(Reserved job) throws Exception;

    /** Removes a finished job from the queue. */
    protected abstract void delete(Reserved job) throws Exception;

    /** Puts a job back to run again after {@code delay}. */
    protected abstract void release(Reserved job, Duration delay) throws Exception;

    /** Puts a new job on the queue. */
    protected abstract void send(String type, String jobId, Duration delay) throws Exception;

    @Override
    public synchronized void start(JobProcessor processor, boolean consume) {
        this.processor = processor;
        if (!consume || running) return;
        running = true;
        heartbeats = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "htcms-jobs-" + driver() + "-heartbeat");
            t.setDaemon(true);
            return t;
        });
        for (int i = 1; i <= threads; i++) {
            Thread worker = new Thread(this::work, "htcms-jobs-" + driver() + "-" + i);
            worker.setDaemon(true);
            worker.start();
            workers.add(worker);
        }
        log.info("Background jobs: {} queue started ({} worker(s))", driver(), threads);
    }

    @Override
    public void push(String type, String jobId, Duration delay) {
        try {
            send(type, jobId, delay == null ? Duration.ZERO : delay);
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Could not queue job " + jobId + " on " + driver() + ": " + e.getMessage(), e);
        }
        synchronized (wakeLock) {
            wakeLock.notifyAll();
        }
    }

    @Override
    public synchronized void stop() {
        running = false;
        synchronized (wakeLock) {
            wakeLock.notifyAll();
        }
        for (Thread worker : workers) worker.interrupt();
        workers.clear();
        if (heartbeats != null) heartbeats.shutdownNow();
        heartbeats = null;
    }

    boolean isRunning() {
        return running;
    }

    private void work() {
        while (running) {
            Reserved job;
            try {
                job = reserve();
            } catch (Exception e) {
                if (!running) return;
                long now = System.currentTimeMillis();
                long last = lastReadWarning.get();
                if (now - last >= 60_000 && lastReadWarning.compareAndSet(last, now)) {
                    log.warn("Background jobs: could not read the {} queue: {} (jobs wait until it is back; "
                            + "this warning repeats at most once a minute)", driver(), e.getMessage());
                }
                pause(pollInterval);
                continue;
            }
            if (job == null) {
                pause(pollInterval);
                continue;
            }
            runOne(job);
        }
    }

    void runOne(Reserved job) {
        ScheduledFuture<?> beat = null;
        long every = Math.max(1, heartbeat.toMillis());
        if (heartbeats != null) {
            beat = heartbeats.scheduleAtFixedRate(() -> {
                try {
                    extend(job);
                } catch (Exception e) {
                    log.warn("Background job {}: could not renew its lease: {}", job.jobId(), e.getMessage());
                }
            }, every, every, TimeUnit.MILLISECONDS);
        }
        Duration retry;
        try {
            retry = processor.attempt(job.type(), job.jobId());
        } catch (Throwable t) {
            log.error("Background job {} ({}): {}", job.jobId(), job.type(), t.getMessage(), t);
            retry = heartbeat;
        } finally {
            if (beat != null) beat.cancel(false);
        }
        try {
            if (retry == null) delete(job);
            else release(job, retry);
        } catch (Exception e) {
            // The lease runs out and the job comes back; background_jobs knows whether it already finished.
            log.warn("Background job {}: could not update the {} queue: {}", job.jobId(), driver(), e.getMessage());
        }
    }

    private void pause(Duration duration) {
        synchronized (wakeLock) {
            if (!running) return;
            try {
                wakeLock.wait(Math.max(100, duration.toMillis()));
            } catch (InterruptedException e) {
                // stop() interrupts the workers; the loop then sees running == false.
            }
        }
    }
}
