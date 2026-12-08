package org.hashtagcms.admin.jobs.queue;

import java.time.Duration;

/** Runs one attempt of a job for a {@link JobQueue}. */
@FunctionalInterface
public interface JobProcessor {

    /**
     * Runs one attempt of the job. Returns {@code null} when the job is finished (completed, or
     * failed for good) and can leave the queue, or the delay after which it should be tried again.
     */
    Duration attempt(String type, String jobId);
}
