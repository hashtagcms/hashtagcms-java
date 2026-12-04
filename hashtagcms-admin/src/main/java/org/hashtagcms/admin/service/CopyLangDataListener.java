package org.hashtagcms.admin.service;

import lombok.extern.slf4j.Slf4j;
import org.hashtagcms.core.event.lang.CopyLangDataEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * Background handler for {@link CopyLangDataEvent} — the Java counterpart of the PHP
 * queued {@code ProcessLangCopy} listener. Runs on the small {@code langCopyExecutor}
 * pool so the admin request returns immediately.
 */
@Slf4j
@Component
public class CopyLangDataListener {

    private final LangDataCopier copier;

    public CopyLangDataListener(LangDataCopier copier) {
        this.copier = copier;
    }

    @Async("langCopyExecutor")
    @EventListener
    public void onCopyLangData(CopyLangDataEvent event) {
        try {
            List<Map<String, Object>> results = copier.copyLangData(event.sourceLangId(), event.targetLangId(), event.tables());
            log.info("Language copy {} -> {} finished: {}", event.sourceLangId(), event.targetLangId(), results);
        } catch (Exception e) {
            log.error("Language copy {} -> {} failed: {}", event.sourceLangId(), event.targetLangId(), e.getMessage(), e);
        }
    }
}
