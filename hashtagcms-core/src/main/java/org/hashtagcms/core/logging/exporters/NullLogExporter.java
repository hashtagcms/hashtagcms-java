package org.hashtagcms.core.logging.exporters;

import org.hashtagcms.core.logging.LogEntry;
import org.hashtagcms.core.logging.LogExporter;

/** Used for driver {@code none} or an unknown driver. */
public class NullLogExporter implements LogExporter {
    @Override
    public void send(LogEntry entry) {
        // no-op
    }
}
