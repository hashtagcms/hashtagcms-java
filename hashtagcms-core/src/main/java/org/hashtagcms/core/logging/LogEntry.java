package org.hashtagcms.core.logging;

import java.util.Map;

/**
 * One normalized log entry, independent of the logging backend (PHP:
 * {@code LogEntryNormalizer::fromEvent}). {@code level} uses PSR-3 names.
 */
public record LogEntry(String level, String message, String logger, String thread,
                       Map<String, Object> context, long timestampMillis,
                       String app, String env, String hostname) {
}
