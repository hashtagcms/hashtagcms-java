package org.hashtagcms.admin.jobs;

import org.hashtagcms.admin.service.LangDataCopier;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Background language copy (PHP: the queued {@code ProcessLangCopy} listener): copies the
 * {@code *_langs} rows of each table from one language to another, one table per step, so
 * a retry or another server continues with the next table.
 */
@Component
public class LangCopyJobHandler implements BackgroundJobHandler {

    public static final String TYPE = "lang-copy";

    private final LangDataCopier copier;

    public LangCopyJobHandler(LangDataCopier copier) {
        this.copier = copier;
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public int totalSteps(Map<String, Object> payload) {
        return tables(payload).size();
    }

    /** Payload for {@link BackgroundJobs#enqueue}. */
    public static Map<String, Object> payload(Long sourceLangId, Long targetLangId, List<String> tables) {
        return Map.of("source_lang_id", sourceLangId, "target_lang_id", targetLangId,
                "tables", tables != null ? List.copyOf(tables) : List.of());
    }

    @Override
    public List<Map<String, Object>> run(JobContext context) {
        Long source = context.longValue("source_lang_id");
        Long target = context.longValue("target_lang_id");
        if (source == null || target == null) {
            throw new PermanentJobFailure("Source and target languages are required");
        }
        List<String> tables = tables(context.payload());
        List<Map<String, Object>> results = context.results();
        for (int i = context.completedSteps(); i < tables.size(); i++) {
            String table = tables.get(i);
            results.addAll(copier.copyLangData(source, target, List.of(table)));
            context.stepDone(i + 1, table, "Copied " + table, results);
        }
        return results;
    }

    private static List<String> tables(Map<String, Object> payload) {
        List<String> tables = new ArrayList<>();
        if (payload != null && payload.get("tables") instanceof List<?> list) {
            for (Object table : list) if (table != null) tables.add(table.toString());
        }
        return tables;
    }
}
