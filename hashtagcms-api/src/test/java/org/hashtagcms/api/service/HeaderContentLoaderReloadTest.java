package org.hashtagcms.api.service;

import org.hashtagcms.api.component.HeaderMap;
import org.hashtagcms.core.repo.jparepos.HeaderRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.mockito.Mockito.*;

/** The header map is read again until the database has sites, and after the installer changes a site (audit v6). */
class HeaderContentLoaderReloadTest {

    private static HeaderContentLoaderService loader(HeaderRepository repo) {
        HeaderContentLoaderService s = new HeaderContentLoaderService();
        ReflectionTestUtils.setField(s, "headerRepository", repo);
        ReflectionTestUtils.setField(s, "headerMap", new HeaderMap());
        return s;
    }

    @Test
    void anUnseededDatabaseIsReadAgainOnNextUse() {
        HeaderRepository repo = mock(HeaderRepository.class);
        when(repo.getCmsHeaders()).thenReturn(List.of());
        when(repo.countSites()).thenReturn(0L, 1L);
        HeaderContentLoaderService s = loader(repo);

        s.getCmsHeaders();   // startup: migrated, no sites yet
        s.ensureLoaded();    // seeded now: read again
        s.ensureLoaded();    // done: no more reads

        verify(repo, times(2)).getCmsHeaders();
    }

    @Test
    void reloadReadsAgainOnNextUse() {
        HeaderRepository repo = mock(HeaderRepository.class);
        when(repo.getCmsHeaders()).thenReturn(List.of());
        when(repo.countSites()).thenReturn(1L);
        HeaderContentLoaderService s = loader(repo);

        s.getCmsHeaders();
        s.ensureLoaded();
        s.reload();
        s.ensureLoaded();

        verify(repo, times(2)).getCmsHeaders();
    }
}
