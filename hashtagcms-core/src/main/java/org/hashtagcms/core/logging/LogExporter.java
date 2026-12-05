package org.hashtagcms.core.logging;

/**
 * Sends one normalized entry to an external backend (PHP: {@code LogExporter}). Add a
 * backend by implementing this and exposing it as a bean named
 * {@code <driver>LogExporter}; set {@code htcms.log-export.driver=<driver>}.
 *
 * <p>Implementations may throw; the {@link LogShipper} catches and drops failures so a
 * broken destination never breaks the app or feeds back into logging.</p>
 */
public interface LogExporter {

    void send(LogEntry entry) throws Exception;

    /** Releases connections; called on shutdown. */
    default void close() { }
}
