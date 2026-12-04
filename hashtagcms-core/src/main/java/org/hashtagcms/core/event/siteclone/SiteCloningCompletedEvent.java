package org.hashtagcms.core.event.siteclone;

import java.util.List;
import java.util.Map;

/**
 * Published when a background site-clone job finishes successfully — the Java
 * counterpart of the PHP {@code SiteCloningCompleted} event.
 */
public record SiteCloningCompletedEvent(String jobId, Long sourceSiteId, Long targetSiteId,
                                         List<Map<String, Object>> results) {
}
