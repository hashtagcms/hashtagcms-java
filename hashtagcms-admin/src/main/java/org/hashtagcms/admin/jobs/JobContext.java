package org.hashtagcms.admin.jobs;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** What a {@link BackgroundJobHandler} sees of the job it is running. */
public class JobContext {

    private final BackgroundJob job;
    private final BackgroundJobStore store;

    JobContext(BackgroundJob job, BackgroundJobStore store) {
        this.job = job;
        this.store = store;
    }

    public String jobId() {
        return job.id();
    }

    public Map<String, Object> payload() {
        return job.payload();
    }

    /** 1 on the first attempt, then 2, 3, ... (a run on another server after a crash counts too). */
    public int attempt() {
        return job.attempts();
    }

    /** When the first attempt started. */
    public Instant startedAt() {
        return job.startedAt();
    }

    /** Steps finished by earlier attempts; 0 on a fresh job. */
    public int completedSteps() {
        return job.step();
    }

    /** Results saved by earlier attempts, as a list the handler may add to. */
    public List<Map<String, Object>> results() {
        return new ArrayList<>(job.results());
    }

    /**
     * Records that step {@code index} (1-based) is done, with every result so far. A later
     * attempt resumes after it.
     */
    public void stepDone(int index, String name, String message, List<Map<String, Object>> results) {
        store.saveProgress(job.id(), index, name, message, results);
    }

    public Long longValue(String key) {
        Object value = job.payload().get(key);
        if (value == null) return null;
        if (value instanceof Number n) return n.longValue();
        return Long.valueOf(value.toString().trim());
    }
}
