package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.baseoperations.UserOperations;
import org.hashtagcms.admin.service.SiteAccessGuard;
import org.hashtagcms.admin.service.ViewRenderer;
import org.hashtagcms.core.repo.jparepos.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Page Manager removeModules: column allowlist and site access (audit v7). */
class HomepageControllerSecurityTest {

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final SiteAccessGuard guard = mock(SiteAccessGuard.class);
    private HomepageController controller;

    @BeforeEach
    void setUp() {
        controller = new HomepageController(mock(SiteRepository.class), mock(CategoryRepository.class),
                mock(ThemeRepository.class), mock(ModuleRepository.class), mock(PlatformRepository.class),
                mock(HookRepository.class), jdbc, mock(ViewRenderer.class), mock(UserOperations.class));
        controller.setSiteAccessGuard(guard);
        when(guard.canAccessSite(any())).thenAnswer(inv -> "1".equals(String.valueOf((Object) inv.getArgument(0))));
    }

    private static Map<String, Object> payload(Map<String, Object> where) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("where", where);
        p.put("applicableForAllPlatforms", false);
        return p;
    }

    @Test
    void unknownColumnsNeverReachTheSql() {
        Map<String, Object> where = new LinkedHashMap<>();
        where.put("site_id", 1);
        where.put("platform_id", 1);
        where.put("category_id", 2);
        where.put("module_id", 9);
        where.put("1=1 OR site_id", 1);
        ResponseEntity<?> r = controller.removeModules(payload(where));
        assertThat(r.getStatusCode().value()).isEqualTo(200);
        verify(jdbc).update("DELETE FROM module_site WHERE 1=1 AND site_id = ? AND platform_id = ? AND category_id = ? AND module_id = ?",
                1L, 1L, 2L, 9L);
    }

    @Test
    void anotherSitesRowsAreRefused() {
        ResponseEntity<?> r = controller.removeModules(payload(Map.of("site_id", 2, "platform_id", 1, "category_id", 2)));
        assertThat(r.getStatusCode().value()).isEqualTo(403);
        verifyNoInteractions(jdbc);
    }

    @Test
    void aDeleteWithoutItsCategoryOrWithANonNumericFilterIsRefused() {
        assertThat(controller.removeModules(payload(Map.of("site_id", 1, "platform_id", 1))).getStatusCode().value()).isEqualTo(422);
        assertThat(controller.removeModules(payload(Map.of("site_id", 1, "platform_id", 1, "category_id", 2, "module_id", "hcms_3")))
                .getStatusCode().value()).isEqualTo(422);
        verifyNoInteractions(jdbc);
    }

    @Test
    void copyDataChecksBothSites() {
        ResponseEntity<?> r = controller.copyData(Map.of(
                "fromData", Map.of("site_id", 2, "platform_id", 1, "category_id", 1),
                "toData", Map.of("site_id", 1, "platform_id", 1, "category_id", 1)));
        assertThat(r.getStatusCode().value()).isEqualTo(403);
    }
}
