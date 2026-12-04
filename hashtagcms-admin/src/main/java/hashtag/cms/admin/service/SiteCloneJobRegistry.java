package hashtag.cms.admin.service;

import hashtag.cms.core.event.siteclone.SiteCloningCompletedEvent;
import hashtag.cms.core.event.siteclone.SiteCloningFailedEvent;
import hashtag.cms.core.event.siteclone.SiteCloningProgressEvent;
import hashtag.cms.core.event.siteclone.SiteCloningStartedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * In-memory status store for background site-clone jobs, kept up to date by listening
 * for the {@code SiteCloning*} events {@link SiteClonerService#cloneSiteAsync} publishes
 * — the Java counterpart of the PHP listeners under {@code Listeners/SiteCloner}.
 *
 * <p>A single-instance, in-memory store: fine for the admin UI polling its own job, not
 * for a multi-instance deployment sharing one job's progress across nodes.</p>
 */
@Component
public class SiteCloneJobRegistry {

    private final Map<String, Map<String, Object>> jobs = new ConcurrentHashMap<>();

    /** Registers a job as "queued" right after it's handed to the executor. */
    public void register(String jobId, Long sourceSiteId, Long targetSiteId) {
        Map<String, Object> status = new ConcurrentHashMap<>();
        status.put("job_id", jobId);
        status.put("status", "queued");
        status.put("source_site_id", sourceSiteId);
        status.put("target_site_id", targetSiteId);
        jobs.put(jobId, status);
    }

    /** Status for a job id, or {@code null} if unknown/expired. */
    public Map<String, Object> get(String jobId) {
        return jobs.get(jobId);
    }

    @EventListener
    public void onStarted(SiteCloningStartedEvent event) {
        update(event.jobId(), status -> {
            status.put("status", "processing");
            status.put("started_at", Instant.now().toString());
        });
    }

    @EventListener
    public void onProgress(SiteCloningProgressEvent event) {
        update(event.jobId(), status -> status.put("progress", Map.of(
                "step", event.step(),
                "step_index", event.stepIndex(),
                "total_steps", event.totalSteps(),
                "message", event.message())));
    }

    @EventListener
    public void onCompleted(SiteCloningCompletedEvent event) {
        update(event.jobId(), status -> {
            status.put("status", "completed");
            status.put("results", event.results());
            status.put("finished_at", Instant.now().toString());
        });
    }

    @EventListener
    public void onFailed(SiteCloningFailedEvent event) {
        update(event.jobId(), status -> {
            status.put("status", "failed");
            status.put("message", event.message());
            status.put("finished_at", Instant.now().toString());
        });
    }

    private void update(String jobId, Consumer<Map<String, Object>> mutator) {
        if (jobId == null) {
            return;
        }
        Map<String, Object> status = jobs.get(jobId);
        if (status != null) {
            mutator.accept(status);
        }
    }
}
