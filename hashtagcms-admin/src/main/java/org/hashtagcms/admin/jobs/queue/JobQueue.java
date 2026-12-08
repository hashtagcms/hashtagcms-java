package org.hashtagcms.admin.jobs.queue;

import java.time.Duration;

/**
 * Where background jobs wait to run: the transport behind {@code BackgroundJobs}, chosen with
 * {@code htcms.jobs.driver} (PHP: {@code QUEUE_CONNECTION}). The job's status, progress and attempt
 * count always live in the {@code background_jobs} table; a queue only carries "run job X of type T".
 *
 * <ul>
 *   <li>{@code database} (default): db-scheduler on the CMS database, no extra server.</li>
 *   <li>{@code redis}: a Redis list, with delayed and reserved sets like Laravel's Redis queue.</li>
 *   <li>{@code sqs}: an Amazon SQS queue (or an SQS-compatible one such as ElasticMQ).</li>
 *   <li>{@code sync}: runs the job at once in the thread that queued it.</li>
 * </ul>
 */
public interface JobQueue {

    /** The driver name, as set in {@code htcms.jobs.driver}. */
    String driver();

    /** Makes the queue ready to accept jobs (and, when {@code consume} is true, starts running them). */
    void start(JobProcessor processor, boolean consume);

    /** Queues one job to run after {@code delay} (zero: as soon as a worker is free). */
    void push(String type, String jobId, Duration delay);

    /** Stops taking jobs. A job still running is picked up again once its lease runs out. */
    void stop();
}
