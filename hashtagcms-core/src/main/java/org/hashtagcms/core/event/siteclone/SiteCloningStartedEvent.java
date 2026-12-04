package org.hashtagcms.core.event.siteclone;

/**
 * Published when a background site-clone job starts — the Java counterpart of the PHP
 * {@code SiteCloningStarted} event.
 */
public record SiteCloningStartedEvent(String jobId, Long sourceSiteId, Long targetSiteId, Long userId) {
}
