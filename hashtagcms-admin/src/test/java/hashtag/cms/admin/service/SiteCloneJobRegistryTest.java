package hashtag.cms.admin.service;

import hashtag.cms.core.event.siteclone.SiteCloningCompletedEvent;
import hashtag.cms.core.event.siteclone.SiteCloningFailedEvent;
import hashtag.cms.core.event.siteclone.SiteCloningProgressEvent;
import hashtag.cms.core.event.siteclone.SiteCloningStartedEvent;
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
}
