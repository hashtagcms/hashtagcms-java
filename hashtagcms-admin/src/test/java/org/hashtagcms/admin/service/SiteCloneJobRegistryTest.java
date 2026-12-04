package org.hashtagcms.admin.service;

import org.hashtagcms.core.event.siteclone.SiteCloningCompletedEvent;
import org.hashtagcms.core.event.siteclone.SiteCloningFailedEvent;
import org.hashtagcms.core.event.siteclone.SiteCloningProgressEvent;
import org.hashtagcms.core.event.siteclone.SiteCloningStartedEvent;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** SiteCloneJobRegistry: tracks a job's status as its SiteCloning* events arrive. */
class SiteCloneJobRegistryTest {

    @Test
    void unknownJobIsNull() {
        assertThat(new SiteCloneJobRegistry().get("nope")).isNull();
    }

    @Test
    void startedThenProgressThenCompletedTracksStatus() {
        SiteCloneJobRegistry registry = new SiteCloneJobRegistry();
        registry.register("job-1", 10L, 20L);
        assertThat(registry.get("job-1")).containsEntry("status", "queued");

        registry.onStarted(new SiteCloningStartedEvent("job-1", 10L, 20L, 1L));
        assertThat(registry.get("job-1")).containsEntry("status", "processing").containsKey("started_at");

        registry.onProgress(new SiteCloningProgressEvent("job-1", "copy_settings", 2, 4, "Copied settings"));
        @SuppressWarnings("unchecked")
        Map<String, Object> progress = (Map<String, Object>) registry.get("job-1").get("progress");
        assertThat(progress).containsEntry("step", "copy_settings").containsEntry("step_index", 2);

        List<Map<String, Object>> results = List.of(Map.of("component", "modules", "success", true));
        registry.onCompleted(new SiteCloningCompletedEvent("job-1", 10L, 20L, results));
        assertThat(registry.get("job-1"))
                .containsEntry("status", "completed")
                .containsEntry("results", results)
                .containsKey("finished_at");
    }

    @Test
    void failedMarksJobFailedWithMessage() {
        SiteCloneJobRegistry registry = new SiteCloneJobRegistry();
        registry.register("job-2", 10L, 20L);

        registry.onFailed(new SiteCloningFailedEvent("job-2", 10L, 20L, "Target site not found: 20"));

        assertThat(registry.get("job-2"))
                .containsEntry("status", "failed")
                .containsEntry("message", "Target site not found: 20");
    }

    @Test
    void eventForUnknownOrExpiredJobIsIgnoredNotThrown() {
        SiteCloneJobRegistry registry = new SiteCloneJobRegistry();
        registry.onStarted(new SiteCloningStartedEvent("ghost", 1L, 2L, 1L));
        assertThat(registry.get("ghost")).isNull();
    }

    @Test
    void finishedJobsExpireAfterTtl() {
        long[] now = {0L};
        SiteCloneJobRegistry registry = new SiteCloneJobRegistry(60, 3600, 500, () -> now[0]);
        registry.register("done", 1L, 2L);
        registry.onCompleted(new SiteCloningCompletedEvent("done", 1L, 2L, List.of()));
        registry.register("running", 1L, 3L);
        registry.onStarted(new SiteCloningStartedEvent("running", 1L, 3L, 1L));

        now[0] = 61 * 60_000L; // past the 60 min TTL
        assertThat(registry.get("done")).isNull();
        assertThat(registry.get("running")).isNotNull(); // unfinished jobs get TTL + timeout

        now[0] = 61 * 60_000L + 3601_000L;
        assertThat(registry.get("running")).isNull();
    }

    @Test
    void oldestJobsAreDroppedPastMaxJobs() {
        long[] now = {0L};
        SiteCloneJobRegistry registry = new SiteCloneJobRegistry(60, 3600, 2, () -> now[0]);
        registry.register("a", 1L, 2L);
        now[0] = 1;
        registry.register("b", 1L, 2L);
        now[0] = 2;
        registry.register("c", 1L, 2L);
        assertThat(registry.size()).isEqualTo(2);
        assertThat(registry.get("a")).isNull();
        assertThat(registry.get("c")).isNotNull();
    }
}
