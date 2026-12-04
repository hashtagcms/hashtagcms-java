package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.baseoperations.UserOperations;
import org.hashtagcms.admin.service.PermissionService;
import org.hashtagcms.admin.service.ViewRenderer;
import org.hashtagcms.core.repo.jparepos.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Page Manager copyData: PHP "all platforms" (platform_id 0) handling and write check. */
class HomepageControllerCopyDataTest {

    private JdbcTemplate jdbc;
    private UserOperations user;
    private PermissionService permissions;
    private HomepageController controller;

    @BeforeEach
    void setUp() {
        jdbc = mock(JdbcTemplate.class);
        user = mock(UserOperations.class);
        permissions = mock(PermissionService.class);
        when(user.getUserId()).thenReturn(9L);
        when(permissions.canWrite(9L, "homepage")).thenReturn(true);
        controller = new HomepageController(mock(SiteRepository.class), mock(CategoryRepository.class),
                mock(ThemeRepository.class), mock(ModuleRepository.class), mock(PlatformRepository.class),
                mock(HookRepository.class), jdbc, mock(ViewRenderer.class), user);
        controller.setPermissionService(permissions);
    }

    private static Map<String, Object> payload(int fromPlatform) {
        return Map.of(
                "fromData", Map.of("site_id", 1, "platform_id", fromPlatform, "category_id", 10),
                "toData", Map.of("site_id", 2, "platform_id", 7, "category_id", 20));
    }

    @Test
    void platformZeroCopiesEveryPlatformOfTheTargetSite() {
        when(jdbc.queryForList("SELECT platform_id FROM platform_site WHERE site_id = ?", Long.class, 2L))
                .thenReturn(List.of(1L, 2L));

        ResponseEntity<?> r = controller.copyData(payload(0));

        assertThat(r.getStatusCode().value()).isEqualTo(200);
        verify(jdbc).queryForList(startsWith("SELECT * FROM module_site"), eq(1L), eq(1L), eq(10L));
        verify(jdbc).queryForList(startsWith("SELECT * FROM module_site"), eq(1L), eq(2L), eq(10L));
        verify(jdbc).update(startsWith("DELETE FROM module_site"), eq(2L), eq(1L), eq(20L));
        verify(jdbc).update(startsWith("DELETE FROM module_site"), eq(2L), eq(2L), eq(20L));
    }

    @Test
    void specificPlatformCopiesOnlyThatPlatform() {
        controller.copyData(payload(3));
        verify(jdbc).queryForList(startsWith("SELECT * FROM module_site"), eq(1L), eq(3L), eq(10L));
        verify(jdbc).update(startsWith("DELETE FROM module_site"), eq(2L), eq(7L), eq(20L));
        verify(jdbc, never()).queryForList(startsWith("SELECT platform_id"), eq(Long.class), any());
    }

    @Test
    void readOnlyUsersAreRefused() {
        when(permissions.canWrite(9L, "homepage")).thenReturn(false);
        ResponseEntity<?> r = controller.copyData(payload(3));
        assertThat(r.getStatusCode().value()).isEqualTo(403);
        verifyNoInteractions(jdbc);
    }
}
