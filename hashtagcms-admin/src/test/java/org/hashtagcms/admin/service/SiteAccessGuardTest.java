package org.hashtagcms.admin.service;

import org.hashtagcms.admin.baseoperations.UserOperations;
import org.hashtagcms.core.model.Site;
import org.hashtagcms.core.repo.jparepos.SiteRepository;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class SiteAccessGuardTest {

    private final UserOperations userOps = mock(UserOperations.class);
    private final SiteRepository siteRepo = mock(SiteRepository.class);
    private final SiteAccessGuard guard = new SiteAccessGuard(userOps, siteRepo);

    private static Site site(long id) {
        Site s = new Site();
        s.setId(id);
        return s;
    }

    public static class Row {
        private final Long siteId;
        Row(Long siteId) { this.siteId = siteId; }
    }

    @Test
    void superAdminManagesEverySite() {
        when(userOps.isSuperAdmin()).thenReturn(true);
        assertThat(guard.canAccessSite(99L)).isTrue();
        verifyNoInteractions(siteRepo);
    }

    @Test
    void otherUsersManageOnlyGrantedSites() {
        when(userOps.getUserId()).thenReturn(7L);
        when(siteRepo.findSitesByUserId(7L)).thenReturn(List.of(site(1), site(3)));

        assertThat(guard.canAccessSite(1L)).isTrue();
        assertThat(guard.canAccessSite("3")).isTrue();
        assertThat(guard.canAccessSite(2L)).isFalse();
        assertThat(guard.canAccessSite("not-a-number")).isFalse();
        assertThat(guard.canAccessRecord(Map.of("site_id", 2))).isFalse();
        assertThat(guard.canAccessRecord(new Row(2L))).isFalse();
        assertThat(guard.canAccessRecord(new Row(3L))).isTrue();
    }

    @Test
    void recordsWithoutSiteAreNotLimitedButUsersWithoutGrantsManageNoSite() {
        when(userOps.getUserId()).thenReturn(7L);
        when(siteRepo.findSitesByUserId(7L)).thenReturn(List.of());

        assertThat(guard.canAccessRecord(Map.of("name", "x"))).isTrue();
        // PHP Site::getSupportedSitesForUser: no grants, no sites
        assertThat(guard.canAccessSite(5L)).isFalse();
        assertThat(guard.canAccessRecord(Map.of("site_id", 1))).isFalse();
    }

    @Test
    void anonymousCallerIsDenied() {
        when(userOps.getUserId()).thenReturn(null);
        assertThat(guard.canAccessSite(1L)).isFalse();
    }
}
