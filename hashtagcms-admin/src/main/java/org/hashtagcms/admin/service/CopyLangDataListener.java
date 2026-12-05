package org.hashtagcms.admin.service;

import org.hashtagcms.admin.jobs.BackgroundJobs;
import org.hashtagcms.admin.jobs.LangCopyJobHandler;
import org.hashtagcms.core.event.lang.CopyLangDataEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Handles {@link CopyLangDataEvent} — the Java counterpart of the PHP queued
 * {@code ProcessLangCopy} listener — by queuing a durable {@code lang-copy} background
 * job (see {@link BackgroundJobs}). The copy itself runs on whichever server claims it,
 * survives restarts, and resumes from the last table it finished.
 */
@Component
public class CopyLangDataListener {

    private final BackgroundJobs jobs;

    public CopyLangDataListener(BackgroundJobs jobs) {
        this.jobs = jobs;
    }

    @EventListener
    public void onCopyLangData(CopyLangDataEvent event) {
        jobs.enqueue(LangCopyJobHandler.TYPE, event.jobId(),
                LangCopyJobHandler.payload(event.sourceLangId(), event.targetLangId(), event.tables()), null);
    }
}
