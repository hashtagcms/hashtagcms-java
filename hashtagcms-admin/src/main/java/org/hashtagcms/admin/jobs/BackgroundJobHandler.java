package org.hashtagcms.admin.jobs;

import java.util.List;
import java.util.Map;

/**
 * The work behind one kind of background job. Each handler becomes a db-scheduler task
 * named {@code htcms-<type>}; {@link BackgroundJobs#enqueue} queues an instance of it.
 *
 * <p>A job can run more than once: after a failure (it is retried) or after the server
 * running it stops (another server picks it up). {@link JobContext#completedSteps()} and
 * {@link JobContext#results()} hold what earlier attempts saved, so a handler continues
 * from there instead of starting over, and each step must be safe to run twice.</p>
 */
public interface BackgroundJobHandler {

    /** Job type, e.g. {@code site-clone}: stored on the job and used in the task name. */
    String type();

    /** Number of steps the job will report, for the progress shown while it runs. */
    int totalSteps(Map<String, Object> payload);

    /**
     * Does the work and returns the final results. Throw {@link PermanentJobFailure} or
     * {@link IllegalArgumentException} when retrying cannot help; any other exception is
     * retried up to {@code htcms.jobs.tries} attempts.
     */
    List<Map<String, Object>> run(JobContext context) throws Exception;

    /** Called once when the job has failed for good. */
    default void onFailed(JobContext context, String message) {
    }
}
