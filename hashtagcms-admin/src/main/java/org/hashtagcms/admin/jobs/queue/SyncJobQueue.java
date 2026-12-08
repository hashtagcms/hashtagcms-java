package org.hashtagcms.admin.jobs.queue;

import java.time.Duration;

/**
 * {@code htcms.jobs.driver=sync}: the job runs at once, in the thread that queued it, with every
 * retry straight after the failed attempt (PHP's {@code sync} connection). For development and
 * tests; a long job (a site clone) holds the admin request until it is done.
 */
public class SyncJobQueue implements JobQueue {

    private JobProcessor processor;

    @Override
    public String driver() {
        return "sync";
    }

    @Override
    public void start(JobProcessor processor, boolean consume) {
        this.processor = processor;
    }

    @Override
    public void push(String type, String jobId, Duration delay) {
        // attempt() returns null once the job is completed or has used all its tries.
        while (processor.attempt(type, jobId) != null) {
            // try again straight away
        }
    }

    @Override
    public void stop() {
    }
}
