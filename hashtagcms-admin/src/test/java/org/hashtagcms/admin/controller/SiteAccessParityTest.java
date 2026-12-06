package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.baseoperations.UserOperations;
import org.hashtagcms.admin.service.SiteAccessGuard;
import org.hashtagcms.core.model.Site;
import org.hashtagcms.core.repo.jparepos.SiteRepository;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * PHP 3.1.3 parity: a site admin manages only the sites granted to them on the site settings
 * endpoints and the category insert and delete calls, and the site list shows only those sites.
 */
class SiteAccessParityTest {

    private final SiteAccessGuard guard = mock(SiteAccessGuard.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);

    SiteAccessParityTest() {
        when(guard.canAccessSite(any())).thenAnswer(i -> Long.valueOf(String.valueOf((Object) i.getArgument(0))) == 1L);
    }

    private SiteController site() {
        SiteController c = new SiteController();
        ReflectionTestUtils.setField(c, "siteAccessGuard", guard);
        ReflectionTestUtils.setField(c, "jdbcTemplate", jdbc);
        return c;
    }

    private CategoryController category() {
        CategoryController c = new CategoryController(mock(org.hashtagcms.admin.cmsmodel.CategoryWrapper.class));
        ReflectionTestUtils.setField(c, "siteAccessGuard", guard);
        ReflectionTestUtils.setField(c, "jdbcTemplate", jdbc);
        return c;
    }

    @Test
    void siteSettingsEndpointsRefuseAnotherSite() {
        SiteController c = site();
        var denied = Map.of("error", true, "message", "You do not have access to this site.");

        var save = c.saveSettings(null, Map.of("site_id", 2, "key", "langs", "ids", List.of(1)));
        assertThat(save.getStatusCode().value()).isEqualTo(403);
        assertThat(save.getBody()).isEqualTo(denied);

        assertThat(c.removeSettings(null, Map.of("site_id", 2, "type", "modules", "ids", List.of(1)))
                .getStatusCode().value()).isEqualTo(403);
        assertThat(c.getBySite(2L, "modules", null, "modules").getStatusCode().value()).isEqualTo(403);
        assertThat(c.copySettings(null, Map.of("fromSite", Map.of("site_id", 1), "toSite", Map.of("site_id", 2), "type", "modules"))
                .getStatusCode().value()).isEqualTo(403);
        assertThat(c.copySettings(null, Map.of("fromSite", Map.of("site_id", 2), "toSite", Map.of("site_id", 1), "type", "modules"))
                .getStatusCode().value()).isEqualTo(403);
        verifyNoInteractions(jdbc);
    }

    @Test
    void settingsPageOfAnotherSiteIsForbidden() {
        SiteController c = site();
        SiteRepository repo = mock(SiteRepository.class);
        when(repo.findById(2L)).thenReturn(Optional.of(new Site()));
        ReflectionTestUtils.setField(c, "siteRepository", repo);
        assertThatThrownBy(() -> c.settings(2L, null, null)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void siteListShowsOnlyTheGrantedSites() {
        SiteController c = site();
        UserOperations users = mock(UserOperations.class);
        SiteRepository repo = mock(SiteRepository.class);
        Site mine = new Site();
        when(users.getUserId()).thenReturn(7L);
        when(users.isSuperAdmin()).thenReturn(false);
        when(repo.findSitesByUserId(7L)).thenReturn(List.of(mine));
        ReflectionTestUtils.setField(c, "userOperations", users);
        ReflectionTestUtils.setField(c, "siteRepository", repo);

        assertThat(c.allSites().getBody()).containsExactly(mine);
        verify(repo, never()).findAll();
    }

    @Test
    void categoryInsertAndDeleteRefuseAnotherSite() {
        CategoryController c = category();
        assertThat(c.insertCategory(Map.of("data", Map.of("category_id", 5, "site_id", 2, "platform_id", 1)))
                .getStatusCode().value()).isEqualTo(403);
        assertThat(c.deleteCategory(Map.of("where", Map.of("category_id", 5, "site_id", 2)))
                .getStatusCode().value()).isEqualTo(403);
        assertThat(c.insertCategory(Map.of("data", Map.of("platform_id", 1))).getStatusCode().value()).isEqualTo(422);
        verify(jdbc, never()).update(anyString(), any(Object[].class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void categoryDeleteWithoutASiteUsesTheCategorysOwnSite() {
        // The admin kit sends only {category_id, microsite_id, platform_id}: this used to delete nothing.
        CategoryController c = category();
        when(jdbc.query(startsWith("SELECT site_id FROM categories"), any(ResultSetExtractor.class), eq(5L))).thenReturn(1L);
        when(jdbc.update(anyString(), any(Object[].class))).thenReturn(1);

        var r = c.deleteCategory(Map.of("where", Map.of("category_id", 5, "microsite_id", 0, "platform_id", 1)));
        assertThat(r.getStatusCode().value()).isEqualTo(200);
        verify(jdbc).update("DELETE FROM category_site WHERE category_id = ? AND site_id = ? AND platform_id = ?", 5L, 1L, 1L);

        when(jdbc.query(startsWith("SELECT site_id FROM categories"), any(ResultSetExtractor.class), eq(6L))).thenReturn(null);
        assertThat(c.deleteCategory(Map.of("category_id", 6)).getStatusCode().value()).isEqualTo(422);
    }
}
