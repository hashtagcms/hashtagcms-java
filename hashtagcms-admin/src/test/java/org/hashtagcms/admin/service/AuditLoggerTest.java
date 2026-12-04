package org.hashtagcms.admin.service;

import org.hashtagcms.core.model.CMSModules;
import org.hashtagcms.core.repo.jparepos.CMSModulesRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** PHP QueryLogger parity: admin writes land in the logs table, secrets never do. */
class AuditLoggerTest {

    @SuppressWarnings("unchecked")
    private static AuditLogger logger(JdbcTemplate jdbc) {
        CMSModulesRepository repo = mock(CMSModulesRepository.class);
        CMSModules module = new CMSModules();
        module.setId(12L);
        when(repo.findByControllerName("author")).thenReturn(module);
        ViewRenderer vr = mock(ViewRenderer.class);
        when(vr.getActiveAdminSiteId()).thenReturn(3L);
        ObjectProvider<CMSModulesRepository> modules = mock(ObjectProvider.class);
        when(modules.getIfAvailable()).thenReturn(repo);
        ObjectProvider<ViewRenderer> views = mock(ObjectProvider.class);
        when(views.getIfAvailable()).thenReturn(vr);
        return new AuditLogger(jdbc, modules, views);
    }

    @Test
    void writesOneRowWithSiteModuleUserAndRedactedData() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        logger(jdbc).log("update", "author", Map.of("table", "User", "id", "5"),
                Map.of("data", Map.of("name", "Jo", "password", "s3cret")), 5L, 9L);

        ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).update(startsWith("INSERT INTO logs"), args.capture());
        Object[] row = args.getValue();
        assertThat(row[0]).isEqualTo(3L);   // site
        assertThat(row[1]).isEqualTo(9L);   // user
        assertThat(row[2]).isEqualTo(12L);  // module
        assertThat(row[3]).isEqualTo(5L);   // record
        assertThat(row[4]).isEqualTo("update");
        assertThat((String) row[6]).contains("\"name\":\"Jo\"").contains("[REDACTED]").doesNotContain("s3cret");
    }

    @Test
    void skipsWithoutUserOrWhenDisabled() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        AuditLogger l = logger(jdbc);
        l.log("insert", "author", null, null, 1L, null);
        l.disableLogging();
        l.log("insert", "author", null, null, 1L, 9L);
        verifyNoInteractions(jdbc);
    }

    @Test
    @SuppressWarnings("unchecked")
    void bufferingBatchesEntriesUntilCommit() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        AuditLogger l = logger(jdbc);
        l.startBuffering();
        l.log("rawInsert", "author", "a", null, 1L, 9L);
        l.log("rawInsert", "author", "b", null, 2L, 9L);
        verify(jdbc, never()).update(anyString(), any(Object[].class));
        assertThat(l.commitLogs()).isTrue();
        ArgumentCaptor<List<Object[]>> batch = ArgumentCaptor.forClass(List.class);
        verify(jdbc).batchUpdate(startsWith("INSERT INTO logs"), batch.capture());
        assertThat(batch.getValue()).hasSize(2);
        assertThat(l.commitLogs()).isFalse();
    }

    @Test
    void databaseFailureIsSwallowed() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.update(anyString(), any(Object[].class))).thenThrow(new RuntimeException("db down"));
        logger(jdbc).log("delete", "author", null, null, 1L, 9L);
    }
}
