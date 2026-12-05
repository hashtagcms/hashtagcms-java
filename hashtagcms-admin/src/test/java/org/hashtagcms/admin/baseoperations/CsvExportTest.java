package org.hashtagcms.admin.baseoperations;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class CsvExportTest {

    private static Map<String, Object> row(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }

    @Test
    void ownColumnsThenRelationColumnsThenTimestamps() {
        String csv = CsvExport.toCsv(List.of(
                row("id", 1, "created_at", "2026-01-01", "name", "Home, page", "deleted_at", null,
                        "lang", row("id", 9, "title", "Say \"hi\"", "updated_at", "x"),
                        "updated_at", "2026-01-02")), List.of("lang"));
        assertThat(csv).isEqualTo("id,name,lang.title,created_at,updated_at\r\n"
                + "1,\"Home, page\",\"Say \"\"hi\"\"\",2026-01-01,2026-01-02\r\n");
    }

    @Test
    void formulasAreDefused() {
        String csv = CsvExport.toCsv(List.of(row("id", -1, "name", "=HYPERLINK(\"x\")")), List.of());
        assertThat(csv).contains("-1,").contains("'=HYPERLINK");
    }

    @Test
    void manyRowRelationsUseTheFirstRow() {
        String csv = CsvExport.toCsv(List.of(row("id", 1, "langs", List.of(row("name", "en"), row("name", "hi")))), List.of("langs"));
        assertThat(csv).isEqualTo("id,langs.name\r\n1,en\r\n");
    }
}
