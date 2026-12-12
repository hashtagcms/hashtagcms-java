package org.hashtagcms.admin.controller;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The Site Cloner screen draws one bar per step from the job status (same keys as PHP). */
class SiteCloneStagesTest {

    private static List<Object> states(Map<String, Object> status) {
        return ((List<?>) status.get("stages")).stream().map(r -> ((Map<?, ?>) r).get("state")).map(Object.class::cast).toList();
    }

    @Test
    void queued_running_completed_and_failed() {
        assertThat(states(SiteController.withStages(Map.of("status", "queued"))))
                .containsExactly("waiting", "waiting", "waiting", "waiting");

        Map<String, Object> running = SiteController.withStages(Map.of("status", "processing",
                "progress", Map.of("step_index", 2, "total_steps", 4)));
        assertThat(running.get("state")).isEqualTo("running");
        assertThat(running.get("done_steps")).isEqualTo(2);
        assertThat(states(running)).containsExactly("done", "done", "running", "waiting");

        Map<String, Object> done = SiteController.withStages(Map.of("status", "completed",
                "progress", Map.of("step_index", 4)));
        assertThat(states(done)).containsExactly("done", "done", "done", "done");

        Map<String, Object> failed = SiteController.withStages(Map.of("status", "failed", "message", "boom",
                "progress", Map.of("step_index", 1)));
        assertThat(states(failed)).containsExactly("done", "failed", "waiting", "waiting");
        assertThat(((Map<?, ?>) ((List<?>) failed.get("stages")).get(1)).get("message")).isEqualTo("boom");
    }

    @Test
    void each_step_lists_its_own_results() {
        Map<String, Object> status = SiteController.withStages(Map.of("status", "processing",
                "progress", Map.of("step_index", 1),
                "results", List.of(
                        Map.of("component", "platform", "success", true, "message", "Platform copied"),
                        Map.of("component", "hook", "success", false, "message", "Unable to copy hook"))));
        Map<?, ?> first = (Map<?, ?>) ((List<?>) status.get("stages")).get(0);
        Map<?, ?> second = (Map<?, ?>) ((List<?>) status.get("stages")).get(1);
        assertThat((List<?>) first.get("results")).hasSize(2);
        assertThat(first.get("ok")).isEqualTo(1);
        assertThat(first.get("failed")).isEqualTo(1);
        assertThat((List<?>) second.get("results")).isEmpty();
    }
}
