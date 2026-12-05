package org.hashtagcms.admin.service;

import org.hashtagcms.admin.baseoperations.UserOperations;
import org.hashtagcms.core.repo.jparepos.SiteRepository;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/** PHP BaseCmsPolicy::isOwner: a contributor may only act on records they created. */
class ContributorOwnershipTest {

    private final UserOperations userOps = mock(UserOperations.class);
    private final SiteRepository siteRepo = mock(SiteRepository.class);
    private final SiteAccessGuard guard = new SiteAccessGuard(userOps, siteRepo);

    public static class Post {
        private final Long insertBy;
        Post(Long insertBy) { this.insertBy = insertBy; }
    }

    public static class Comment {
        private final Long userId;
        Comment(Long userId) { this.userId = userId; }
    }

    public static class Country {
        private final String name = "x";
    }

    private void contributor(long id) {
        when(userOps.isContributorOnly()).thenReturn(true);
        when(userOps.getUserId()).thenReturn(id);
        when(siteRepo.findSitesByUserId(id)).thenReturn(List.of());
    }

    @Test
    void contributorOwnsOnlyTheirRecords() {
        contributor(7L);
        assertThat(guard.canAccessRecord(new Post(7L))).isTrue();
        assertThat(guard.canAccessRecord(new Post(8L))).isFalse();
        assertThat(guard.canAccessRecord(new Post(null))).isFalse();
        assertThat(guard.canAccessRecord(new Comment(7L))).isTrue();
        assertThat(guard.canAccessRecord(new Comment(9L))).isFalse();
        assertThat(guard.canAccessRecord(Map.of("insert_by", 8))).isFalse();
        assertThat(guard.canAccessRecord(Map.of("user_id", "7"))).isTrue();
        Map<String, Object> noOwner = new HashMap<>();
        noOwner.put("insert_by", null);
        assertThat(guard.canAccessRecord(noOwner)).isFalse();
    }

    @Test
    void recordsWithoutOwnerColumnAreNotLimited() {
        contributor(7L);
        assertThat(guard.canAccessRecord(new Country())).isTrue();
        assertThat(guard.canAccessRecord(Map.of("name", "x"))).isTrue();
    }

    @Test
    void otherRolesAreNotLimitedByOwnership() {
        when(userOps.isContributorOnly()).thenReturn(false);
        when(userOps.getUserId()).thenReturn(7L);
        when(siteRepo.findSitesByUserId(7L)).thenReturn(List.of());
        assertThat(guard.canAccessRecord(new Post(8L))).isTrue();
    }
}
