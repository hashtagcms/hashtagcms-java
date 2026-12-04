package org.hashtagcms.core.event.siteclone;

/**
 * Published after each step of a background site-clone job — the Java counterpart of
 * the PHP {@code SiteCloningProgress} event.
 *
 * @param stepIndex 1-based index of the step just completed
 */
public record SiteCloningProgressEvent(String jobId, String step, int stepIndex, int totalSteps, String message) {
}
