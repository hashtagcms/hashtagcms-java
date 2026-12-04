package org.hashtagcms.core.repo;

import org.hashtagcms.core.model.SiteLang;
import org.hashtagcms.core.repo.helper.CmsPivotSyncHandler;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GenericUpdateRepositoryPivotTest {

    @Mock
    private JdbcTemplate jdbcTemplate;

    @Mock
    private CmsPivotSyncHandler cmsPivotSyncHandler;

    @Mock
    private EntityManager em;

    @InjectMocks
    private GenericUpdateRepository<Object, Long> updateRepository;

    @Test
    void saveEntityPersistsViaJpaMerge() {
        // Javel's save() was em.merge(); this locks in the plain-JPA replacement so
        // saves keep working after the Javel dependency was removed.
        Object entity = new Object();
        updateRepository.saveEntity(entity);
        verify(em).merge(entity);
    }

    @Test
    void testDetachPivotSingleAssociation() {
        updateRepository.detachPivot("platform_site", "site_id", 1L, "platform_id", 5L);

        verify(jdbcTemplate).update(
                eq("DELETE FROM platform_site WHERE site_id = ? AND platform_id = ?"),
                eq(1L), eq(5L)
        );
    }

    @Test
    void testDetachPivotAllAssociationsForForeignKey() {
        updateRepository.detachPivot("platform_site", "site_id", 1L, "platform_id", null);

        verify(jdbcTemplate).update(
                eq("DELETE FROM platform_site WHERE site_id = ?"),
                eq(1L)
        );
    }

    @Test
    void testSyncPivotWithEmptyRelatedIdsOnlyDeletesExisting() {
        updateRepository.syncPivot("site_lang", "site_id", 2L, "lang_id", Collections.emptyList(), null);

        verify(jdbcTemplate).update(
                eq("DELETE FROM site_lang WHERE site_id = ?"),
                eq(2L)
        );
        // Ensure no inserts are executed when list is empty
        verifyNoMoreInteractions(jdbcTemplate);
    }

    @Test
    void testDelegationToCmsPivotSyncHandlerForSiteLangs() {
        List<SiteLang> mockLangs = List.of(new SiteLang());
        when(cmsPivotSyncHandler.getLangsRelatedToSite(10L)).thenReturn(mockLangs);

        List<SiteLang> result = updateRepository.getLangsRelatedToSite(10L);

        assertEquals(mockLangs, result);
        verify(cmsPivotSyncHandler).getLangsRelatedToSite(10L);
    }
}
