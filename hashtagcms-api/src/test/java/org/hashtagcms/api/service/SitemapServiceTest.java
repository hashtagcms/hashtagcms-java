package org.hashtagcms.api.service;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class SitemapServiceTest {

    @Test
    void aUrlPatternNeedsAValueOnlyWithoutAQuestionMark() {
        assertThat(SitemapService.needsValue("{link_rewrite}")).isTrue();
        assertThat(SitemapService.needsValue("{link_rewrite?}")).isFalse();
        assertThat(SitemapService.needsValue(null)).isFalse();
    }

    @Test
    void datesAreReadFromEveryDriverSpelling() {
        LocalDateTime t = LocalDateTime.of(2026, 12, 9, 10, 30, 0);
        assertThat(SitemapService.time("2026-12-09 10:30:00")).isEqualTo(t);
        assertThat(SitemapService.time("2026-12-09T10:30:00.000")).isEqualTo(t);
        assertThat(SitemapService.time(java.sql.Timestamp.valueOf(t))).isEqualTo(t);
        assertThat(SitemapService.time("2026-12-09")).isEqualTo(t.toLocalDate().atStartOfDay());
        assertThat(SitemapService.time("")).isNull();
        assertThat(SitemapService.time(null)).isNull();
    }
}
