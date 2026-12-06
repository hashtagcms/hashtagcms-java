package org.hashtagcms.admin.baseoperations;

import org.hashtagcms.admin.baseoperations.dto.ListingInfo;
import org.hashtagcms.admin.service.PermissionService;
import org.hashtagcms.admin.service.SiteAccessGuard;
import org.hashtagcms.core.model.Page;
import org.hashtagcms.core.repo.GenericUpdateRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.eq;

/** Record-level actions refuse records of sites the admin does not manage. */
@ExtendWith(MockitoExtension.class)
class SiteIsolationOperationsTest {

    @Mock private PermissionService permissionService;
    @Mock private EntityManager em;
    @Mock private SiteAccessGuard siteAccessGuard;
    @Mock private GenericUpdateRepository<Page, Long> genericUpdateRepository;

    @InjectMocks private DeleteOperations<Page, Long> deleteOperations;
    @InjectMocks private AddEditOperations<Page, Long> addEditOperations;

    private final ListingInfo<Page> info = new ListingInfo<>(Page.class, List.of(), List.of(), List.of(),
            List.of(), Map.of(), "/admin/page", 0L, List.of(), List.of(), "page", null);

    private Page pageOnOtherSite() {
        Page p = new Page();
        when(em.find(Page.class, 5L)).thenReturn(p);
        when(siteAccessGuard.canAccessRecord(p)).thenReturn(false);
        return p;
    }

    @Test
    void deleteIsForbiddenForAnotherSitesRecord() {
        when(permissionService.can(1L, "page", "delete")).thenReturn(true);
        lenient().when(permissionService.can(eq(1L), eq("page"), eq("delete"), any())).thenReturn(true);
        Page p = pageOnOtherSite();

        assertThat(deleteOperations.delete(info, 5L, 1L).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        verify(em, never()).remove(p);
        verify(em, never()).merge(any());
    }

    @Test
    void publishIsForbiddenForAnotherSitesRecord() {
        when(permissionService.can(1L, "page", "publish")).thenReturn(true);
        lenient().when(permissionService.can(eq(1L), eq("page"), eq("publish"), any())).thenReturn(true);
        pageOnOtherSite();

        assertThat(addEditOperations.publish(info, 5L, Optional.empty(), 1L, 1L).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        verifyNoInteractions(genericUpdateRepository);
    }

    @Test
    void editDataIsHiddenForAnotherSitesRecord() {
        pageOnOtherSite();
        assertThat(addEditOperations.getEditData(info, 5L)).isNull();
    }

    @Test
    void saveRefusesAnotherSitesRecordOrMovingDataToIt() {
        pageOnOtherSite();
        assertThatThrownBy(() -> addEditOperations.saveDataAll(info, new HashMap<>(), null, null, null, 5L))
                .isInstanceOf(AccessDeniedException.class);

        Map<String, Object> data = new HashMap<>(Map.of("site_id", 9));
        when(siteAccessGuard.canAccessSite(9)).thenReturn(false);
        assertThatThrownBy(() -> addEditOperations.saveDataAll(info, data, null, null, null, null))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(genericUpdateRepository);
    }
}
