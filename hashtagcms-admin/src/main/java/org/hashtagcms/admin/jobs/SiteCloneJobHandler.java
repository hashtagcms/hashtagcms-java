package org.hashtagcms.admin.jobs;

import org.hashtagcms.admin.service.SiteClonerService;
import org.hashtagcms.core.event.siteclone.SiteCloningCompletedEvent;
import org.hashtagcms.core.event.siteclone.SiteCloningFailedEvent;
import org.hashtagcms.core.event.siteclone.SiteCloningProgressEvent;
import org.hashtagcms.core.event.siteclone.SiteCloningStartedEvent;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Background site clone (PHP: the queued {@code CloneSiteJob}). Saves each finished step,
 * so a retry or another server continues with the next one, and publishes the
 * {@code SiteCloning{Started,Progress,Completed,Failed}} events along the way.
 */
@Component
public class SiteCloneJobHandler implements BackgroundJobHandler {

    public static final String TYPE = "site-clone";

    private final SiteClonerService cloner;
    private final ApplicationEventPublisher events;

    /** PHP {@code CloneSiteJob::$timeout}: seconds a clone may run, counted from its first attempt. */
    @Value("${htcms.admin.site-cloner.timeout-seconds:3600}")
    private long timeoutSeconds = 3600;

    public SiteCloneJobHandler(SiteClonerService cloner, ApplicationEventPublisher events) {
        this.cloner = cloner;
        this.events = events;
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public int totalSteps(Map<String, Object> payload) {
        return SiteClonerService.TOTAL_STEPS;
    }

    /** Payload for {@link BackgroundJobs#enqueue}. */
    public static Map<String, Object> payload(Long sourceSiteId, Long targetSiteId, Long userId) {
        return Map.of("source_site_id", sourceSiteId, "target_site_id", targetSiteId,
                "user_id", userId != null ? userId : 1L);
    }

    @Override
    public List<Map<String, Object>> run(JobContext context) {
        String jobId = context.jobId();
        Long source = context.longValue("source_site_id");
        Long target = context.longValue("target_site_id");
        Long userId = context.longValue("user_id");
        Instant deadline = context.startedAt().plus(Duration.ofSeconds(Math.max(1, timeoutSeconds)));
        checkDeadline(deadline);
        if (context.attempt() == 1) {
            events.publishEvent(new SiteCloningStartedEvent(jobId, source, target, userId));
        }
        List<Map<String, Object>> results = cloner.cloneSite(source, target, userId,
                context.completedSteps(), context.results(),
                (step, index, message, soFar) -> {
                    context.stepDone(index, step, message, soFar);
                    events.publishEvent(new SiteCloningProgressEvent(jobId, step, index, SiteClonerService.TOTAL_STEPS, message));
                    checkDeadline(deadline);
                });
        events.publishEvent(new SiteCloningCompletedEvent(jobId, source, target, results));
        return results;
    }

    @Override
    public void onFailed(JobContext context, String message) {
        events.publishEvent(new SiteCloningFailedEvent(context.jobId(),
                context.longValue("source_site_id"), context.longValue("target_site_id"),
                message != null ? message : "Site clone failed"));
    }

    private void checkDeadline(Instant deadline) {
        if (Instant.now().isAfter(deadline)) {
            throw new PermanentJobFailure("Site clone exceeded " + timeoutSeconds + "s");
        }
    }
}
