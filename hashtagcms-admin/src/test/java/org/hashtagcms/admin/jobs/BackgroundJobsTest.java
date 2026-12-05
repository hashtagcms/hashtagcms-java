package org.hashtagcms.admin.jobs;

import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** BackgroundJobs: tables, retries that resume from the last saved step, and the scheduler path, on H2. */
class BackgroundJobsTest {

    private JdbcDataSource dataSource;
    private JdbcTemplate jdbc;
    private BackgroundJobStore store;
    private BackgroundJobs jobs;
    private StepsHandler handler;

    @BeforeEach
    void setUp() {
        dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:jobs_" + System.nanoTime()
                + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
        dataSource.setUser("sa");
        jdbc = new JdbcTemplate(dataSource);
        store = new BackgroundJobStore(jdbc);
        handler = new StepsHandler();
        jobs = new BackgroundJobs(dataSource, store, List.of(handler));
        BackgroundJobSchema.ensure(dataSource);
    }

    @AfterEach
    void tearDown() {
        jobs.stop();
    }

    @Test
    void schemaIsCreatedFromTheMigrationAndCanRunTwice() {
        assertThat(BackgroundJobSchema.tableExists(dataSource, "scheduled_tasks")).isTrue();
        assertThat(BackgroundJobSchema.tableExists(dataSource, "background_jobs")).isTrue();
        jdbc.execute("DROP TABLE background_jobs");
        BackgroundJobSchema.ensure(dataSource);
        assertThat(BackgroundJobSchema.tableExists(dataSource, "background_jobs")).isTrue();
        assertThat(BackgroundJobSchema.cmsInstalled(dataSource)).isFalse();
    }

    @Test
    void failedAttemptIsRetriedAndResumesAfterTheLastSavedStep() {
        store.create("job1", StepsHandler.TYPE, Map.of(), 3, null);
        handler.failAtStep = 2;

        assertThatThrownBy(() -> jobs.runJob(handler, "job1")).hasMessageContaining("boom at step 2");
        BackgroundJob afterFirst = store.find("job1").orElseThrow();
        assertThat(afterFirst.status()).isEqualTo(BackgroundJob.RETRYING);
        assertThat(afterFirst.step()).isEqualTo(1);
        assertThat(afterFirst.attempts()).isEqualTo(1);

        handler.failAtStep = 0;
        jobs.runJob(handler, "job1");
        BackgroundJob done = store.find("job1").orElseThrow();
        assertThat(done.status()).isEqualTo(BackgroundJob.COMPLETED);
        assertThat(done.attempts()).isEqualTo(2);
        assertThat(done.finishedAt()).isNotNull();
        // Step 1 ran once: the second attempt started at step 2.
        assertThat(handler.ran).containsExactly(1, 2, 3);
        assertThat(done.results()).extracting(r -> r.get("step")).containsExactly(1, 2, 3);
    }

    @Test
    void lastAttemptFailureMarksTheJobFailed() {
        store.create("job2", StepsHandler.TYPE, Map.of(), 3, null);
        handler.failAtStep = 1;
        for (int i = 0; i < 2; i++) {
            assertThatThrownBy(() -> jobs.runJob(handler, "job2")).isInstanceOf(RuntimeException.class);
        }
        jobs.runJob(handler, "job2"); // third (last) attempt fails for good and returns
        BackgroundJob job = store.find("job2").orElseThrow();
        assertThat(job.status()).isEqualTo(BackgroundJob.FAILED);
        assertThat(job.message()).contains("boom at step 1");
        assertThat(handler.failures).hasSize(1);
    }

    @Test
    void permanentFailureIsNotRetried() {
        store.create("job3", StepsHandler.TYPE, Map.of("permanent", true), 3, null);
        jobs.runJob(handler, "job3");
        BackgroundJob job = store.find("job3").orElseThrow();
        assertThat(job.status()).isEqualTo(BackgroundJob.FAILED);
        assertThat(job.attempts()).isEqualTo(1);
        assertThat(handler.failures).containsExactly("bad input");
    }

    @Test
    void jobTakenOverTooOftenIsFailedInsteadOfRunAgain() {
        store.create("job4", StepsHandler.TYPE, Map.of(), 3, null);
        // Three attempts that never finished (servers that went away mid-run).
        for (int i = 0; i < 3; i++) store.beginAttempt("job4");
        jobs.runJob(handler, "job4");
        BackgroundJob job = store.find("job4").orElseThrow();
        assertThat(job.status()).isEqualTo(BackgroundJob.FAILED);
        assertThat(handler.ran).isEmpty();
    }

    @Test
    void enqueuedJobRunsOnTheSchedulerAndReportsStatus() throws Exception {
        String id = jobs.enqueue(StepsHandler.TYPE, null, Map.of("site_id", 7), 5L);
        assertThat(jobs.isStarted()).isTrue();
        Map<String, Object> status = waitForFinish(id);
        assertThat(status.get("status")).isEqualTo(BackgroundJob.COMPLETED);
        assertThat(status.get("type")).isEqualTo(StepsHandler.TYPE);
        assertThat(status.get("site_id")).isEqualTo(7);
        @SuppressWarnings("unchecked") Map<String, Object> progress = (Map<String, Object>) status.get("progress");
        assertThat(progress).containsEntry("step_index", 3).containsEntry("total_steps", 3);
        // The queue row is gone once the job is done.
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM scheduled_tasks WHERE task_instance = ?", Integer.class, id)).isZero();
        assertThat(jobs.status(id, "other-type")).isEmpty();
        assertThat(jobs.status("missing", StepsHandler.TYPE)).isEmpty();
    }

    @Test
    void jobLeftByAServerThatStoppedIsTakenOverAndResumed() throws Exception {
        // A job that "server-a" claimed, finished step 1 of, then stopped heartbeating.
        store.create("orphan", StepsHandler.TYPE, Map.of(), 3, null);
        store.beginAttempt("orphan");
        store.saveProgress("orphan", 1, "step1", "Step 1 done", List.of(Map.of("step", 1)));
        java.sql.Timestamp longAgo = java.sql.Timestamp.from(java.time.Instant.now().minusSeconds(600));
        jdbc.update("INSERT INTO scheduled_tasks (task_name, task_instance, execution_time, picked, picked_by,"
                        + " last_heartbeat, version, consecutive_failures) VALUES (?, ?, ?, TRUE, 'server-a', ?, 2, 0)",
                BackgroundJobs.TASK_PREFIX + StepsHandler.TYPE, "orphan", longAgo, longAgo);

        org.springframework.test.util.ReflectionTestUtils.setField(jobs, "heartbeatSeconds", 5L);
        jobs.ensureStarted(); // this server's scheduler finds the dead claim and runs it again

        Map<String, Object> status = waitForFinish("orphan");
        assertThat(status.get("status")).isEqualTo(BackgroundJob.COMPLETED);
        assertThat(status.get("attempts")).isEqualTo(2);
        assertThat(handler.ran).containsExactly(2, 3);
    }

    @Test
    void finishedJobsAreCleanedUp() {
        store.create("old", StepsHandler.TYPE, Map.of(), 1, null);
        store.complete("old", List.of());
        jdbc.update("UPDATE background_jobs SET updated_at = TIMESTAMP '2020-01-01 00:00:00' WHERE id = 'old'");
        store.create("running", StepsHandler.TYPE, Map.of(), 1, null);
        jdbc.update("UPDATE background_jobs SET updated_at = TIMESTAMP '2020-01-01 00:00:00' WHERE id = 'running'");
        assertThat(store.deleteFinishedBefore(java.time.Instant.now().minusSeconds(60))).isEqualTo(1);
        assertThat(store.find("running")).isPresent();
    }

    private Map<String, Object> waitForFinish(String id) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 60_000;
        while (System.currentTimeMillis() < deadline) {
            Map<String, Object> status = jobs.status(id, StepsHandler.TYPE).orElseThrow();
            Object st = status.get("status");
            if (BackgroundJob.COMPLETED.equals(st) || BackgroundJob.FAILED.equals(st)) return status;
            Thread.sleep(100);
        }
        throw new AssertionError("job " + id + " did not finish: " + jobs.status(id, StepsHandler.TYPE));
    }

    /** Three steps; can fail at a given step, or for good when the payload says so. */
    static class StepsHandler implements BackgroundJobHandler {
        static final String TYPE = "steps";
        volatile int failAtStep;
        final List<Integer> ran = new CopyOnWriteArrayList<>();
        final List<String> failures = new CopyOnWriteArrayList<>();
        final AtomicInteger runs = new AtomicInteger();

        @Override public String type() { return TYPE; }

        @Override public int totalSteps(Map<String, Object> payload) { return 3; }

        @Override
        public List<Map<String, Object>> run(JobContext context) {
            runs.incrementAndGet();
            if (Boolean.TRUE.equals(context.payload().get("permanent"))) throw new PermanentJobFailure("bad input");
            List<Map<String, Object>> results = context.results();
            for (int step = context.completedSteps() + 1; step <= 3; step++) {
                if (step == failAtStep) throw new IllegalStateException("boom at step " + step);
                ran.add(step);
                results.add(Map.of("step", step));
                context.stepDone(step, "step" + step, "Step " + step + " done", new ArrayList<>(results));
            }
            return results;
        }

        @Override
        public void onFailed(JobContext context, String message) {
            failures.add(message);
        }
    }
}
