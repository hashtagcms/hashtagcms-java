package org.hashtagcms.core.install;

import org.hashtagcms.admin.service.LangDataCopier;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class LanguageInstallerTest {

    @Test
    void parseTrimsLowercasesAndDropsDuplicatesAndJunk() {
        assertThat(LanguageInstaller.parse(" fr, DE,,fr,x;drop,hi ")).containsExactly("fr", "de", "hi");
        assertThat(LanguageInstaller.parse(null)).isEmpty();
    }

    @Test
    void existingLanguageIsLinkedAndSeededFromDefault() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        LangDataCopier copier = mock(LangDataCopier.class);
        when(jdbc.queryForList(eq("SELECT id FROM langs WHERE iso_code = ? LIMIT 1"), eq(Long.class), eq("en"))).thenReturn(List.of(1L));
        when(jdbc.queryForList(eq("SELECT id FROM langs WHERE iso_code = ? LIMIT 1"), eq(Long.class), eq("hi"))).thenReturn(List.of(2L));
        when(jdbc.queryForObject(startsWith("SELECT COUNT(*) FROM lang_site"), eq(Long.class), eq(1L), eq(2L))).thenReturn(0L);
        when(copier.langTables()).thenReturn(List.of("category_langs", "page_langs"));
        when(copier.copyLangData(1L, 2L, List.of("category_langs", "page_langs")))
                .thenReturn(List.of(Map.of("table", "category_langs", "status", 1), Map.of("table", "page_langs", "status", 0)));

        String report = new LanguageInstaller(jdbc, copier).install(List.of("hi"), 1L);

        verify(jdbc).update(startsWith("INSERT INTO lang_site"), eq(1L), eq(2L), eq(1L));
        verify(copier).copyLangData(1L, 2L, List.of("category_langs", "page_langs"));
        verify(jdbc).update(startsWith("UPDATE sites SET lang_count"), eq(1L), eq(1L));
        assertThat(report).contains("0 installed, 1 already present; 1 linked to site 1; 1 content table copies made");
    }

    @Test
    void defaultLanguageIsNotCopiedOntoItself() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        LangDataCopier copier = mock(LangDataCopier.class);
        when(jdbc.queryForList(eq("SELECT id FROM langs WHERE iso_code = ? LIMIT 1"), eq(Long.class), eq("en"))).thenReturn(List.of(1L));
        when(jdbc.queryForObject(startsWith("SELECT COUNT(*) FROM lang_site"), eq(Long.class), anyLong(), anyLong())).thenReturn(1L);
        when(copier.langTables()).thenReturn(List.of("category_langs"));

        new LanguageInstaller(jdbc, copier).install(List.of("en"), 1L);

        verify(copier, never()).copyLangData(anyLong(), anyLong(), anyList());
    }
}
