package org.hashtagcms.admin.controller;

import org.junit.jupiter.api.Test;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Every field of the page / blog form is saved, like PHP BlogPageCommon::saveBlogPageData. */
class PageSaveFieldsTest {

    private static final PageSaveSupport.Picker PICK = (source, keys) -> {
        Map<String, Object> out = new LinkedHashMap<>();
        for (String k : keys) if (source.containsKey(k)) out.put(k, source.get(k));
        return out;
    };

    @Test
    void authorSourceNavigationAndDatesAreSaved() {
        Map<String, Object> request = new HashMap<>();
        request.put("id", "5000");
        request.put("link_rewrite", "about");
        request.put("lang_name", "About");
        request.put("author", "Lucky");
        request.put("content_source", "Press");
        request.put("link_navigation", "/about");
        request.put("publish_at", "2026-12-18T10:30");
        request.put("expire_at", "");

        var page = PageSaveSupport.fromRequest(PICK, request, "page", true, 1L).page();

        assertThat(page).containsEntry("author", "Lucky")
                .containsEntry("content_source", "Press")
                .containsEntry("link_navigation", "/about")
                .containsEntry("publish_at", Timestamp.valueOf(LocalDateTime.of(2026, 12, 18, 10, 30)))
                .containsEntry("expire_at", null);
    }

    @Test
    void datesNotPostedAreLeftAlone() {
        var page = PageSaveSupport.fromRequest(PICK, new HashMap<>(Map.of("lang_name", "About")), "page", true, 1L).page();
        assertThat(page).doesNotContainKeys("publish_at", "expire_at");
    }
}
