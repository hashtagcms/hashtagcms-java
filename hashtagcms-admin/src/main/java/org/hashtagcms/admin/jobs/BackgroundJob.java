package org.hashtagcms.admin.jobs;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** One row of {@code background_jobs}. */
public record BackgroundJob(
        String id,
        String type,
        String status,
        Map<String, Object> payload,
        int step,
        int totalSteps,
        String stepName,
        String stepMessage,
        List<Map<String, Object>> results,
        String message,
        int attempts,
        Instant createdAt,
        Instant startedAt,
        Instant finishedAt) {

    public static final String QUEUED = "queued";
    public static final String PROCESSING = "processing";
    public static final String RETRYING = "retrying";
    public static final String COMPLETED = "completed";
    public static final String FAILED = "failed";

    public boolean finished() {
        return COMPLETED.equals(status) || FAILED.equals(status);
    }
}
