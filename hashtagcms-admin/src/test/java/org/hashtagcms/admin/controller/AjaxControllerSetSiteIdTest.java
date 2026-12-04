package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.baseoperations.UserOperations;
import org.hashtagcms.admin.service.PermissionService;
import org.hashtagcms.core.model.Site;
import org.hashtagcms.core.repo.jparepos.SiteRepository;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationContext;
import org.springframework.http.ResponseEntity;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/**
 * AjaxController.setSiteId: PHP-parity site-access check — a non-super-admin may only
 * switch to a site they're granted (site_user); a super-admin may switch to any site.
 */
class AjaxControllerSetSiteIdTest {

    private final ApplicationContext applicationContext = mock(ApplicationContext.class);
    private final PermissionService permissionService = mock(PermissionService.class);
    private final UserOperations userOperations = mock(UserOperations.class);
    private final SiteRepository siteRepository = mock(SiteRepository.class);
    private final HttpSession session = mock(HttpSession.class);

    private AjaxController controller() {
        return new AjaxController(applicationContext, permissionService, userOperations, siteRepository);
    }

    private static Site siteWithId(Long id) {
        Site s = new Site();
        s.setId(id);
        return s;
    }

    @Test
    void grantedSiteSucceeds() {
        when(userOperations.getUserId()).thenReturn(5L);
        when(userOperations.isSuperAdmin()).thenReturn(false);
        when(siteRepository.findSitesByUserId(5L)).thenReturn(List.of(siteWithId(10L), siteWithId(20L)));

        ResponseEntity<?> r = controller().setSiteId(10L, session);

        assertThat(r.getStatusCode().value()).isEqualTo(200);
        verify(session).setAttribute("admin_site_id", 10L);
    }

    @Test
    void ungrantedSiteIsForbidden() {
        when(userOperations.getUserId()).thenReturn(5L);
        when(userOperations.isSuperAdmin()).thenReturn(false);
        when(siteRepository.findSitesByUserId(5L)).thenReturn(List.of(siteWithId(10L)));

        ResponseEntity<?> r = controller().setSiteId(999L, session);

        assertThat(r.getStatusCode().value()).isEqualTo(403);
        verify(session, never()).setAttribute(eq("admin_site_id"), any());
    }

    @Test
    void superAdminBypassesTheCheck() {
        when(userOperations.getUserId()).thenReturn(1L);
        when(userOperations.isSuperAdmin()).thenReturn(true);

        ResponseEntity<?> r = controller().setSiteId(999L, session);

        assertThat(r.getStatusCode().value()).isEqualTo(200);
        verify(siteRepository, never()).findSitesByUserId(any());
        verify(session).setAttribute("admin_site_id", 999L);
    }
}
