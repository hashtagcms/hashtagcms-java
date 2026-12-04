package org.hashtagcms.core.event.lang;

import java.util.List;

/**
 * Published to copy the content rows of {@code *_langs} tables from one language to
 * another in the background — the Java counterpart of the PHP {@code CopyLangData}
 * event (handled there by the queued {@code ProcessLangCopy} listener).
 */
public record CopyLangDataEvent(Long sourceLangId, Long targetLangId, List<String> tables) {
    public CopyLangDataEvent {
        tables = tables == null ? List.of() : List.copyOf(tables);
    }
}
