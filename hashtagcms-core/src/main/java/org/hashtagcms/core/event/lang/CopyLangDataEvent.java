package org.hashtagcms.core.event.lang;

import java.util.List;

/**
 * Published to copy the content rows of {@code *_langs} tables from one language to
 * another in the background — the Java counterpart of the PHP {@code CopyLangData}
 * event (handled there by the queued {@code ProcessLangCopy} listener).
 *
 * <p>{@code jobId} names the background job that will do the copy, so the publisher can
 * poll its status; null lets the listener make one.</p>
 */
public record CopyLangDataEvent(Long sourceLangId, Long targetLangId, List<String> tables, String jobId) {
    public CopyLangDataEvent {
        tables = tables == null ? List.of() : List.copyOf(tables);
    }

    public CopyLangDataEvent(Long sourceLangId, Long targetLangId, List<String> tables) {
        this(sourceLangId, targetLangId, tables, null);
    }
}
