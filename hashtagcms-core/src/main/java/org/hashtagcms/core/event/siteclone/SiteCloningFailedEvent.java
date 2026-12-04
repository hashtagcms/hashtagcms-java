package org.hashtagcms.core.event.siteclone;

/**
 * Published when a background site-clone job throws — the Java counterpart of the PHP
 * {@code SiteCloningFailed} event.
 */
public record SiteCloningFailedEvent(String jobId, Long sourceSiteId, Long targetSiteId, String message) {
}
