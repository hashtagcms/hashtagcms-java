package org.hashtagcms.admin.jobs;

/** Thrown by a {@link BackgroundJobHandler} when the job should fail without a retry. */
public class PermanentJobFailure extends RuntimeException {
    public PermanentJobFailure(String message) {
        super(message);
    }
}
