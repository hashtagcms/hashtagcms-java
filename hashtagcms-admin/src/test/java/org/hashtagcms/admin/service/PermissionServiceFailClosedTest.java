package org.hashtagcms.admin.service;

import org.hashtagcms.core.repo.jparepos.CMSModulesRepository;
import org.hashtagcms.core.repo.jparepos.CMSPermissionRepository;
import org.hashtagcms.core.repo.jparepos.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/** PHP CmsModuleInfo: an admin controller that is not a registered module is closed to non-admins. */
class PermissionServiceFailClosedTest {

    private final UserRepository users = mock(UserRepository.class);
    private final CMSModulesRepository modules = mock(CMSModulesRepository.class);
    private final PermissionService service = new PermissionService();

    PermissionServiceFailClosedTest() {
        ReflectionTestUtils.setField(service, "userRepository", users);
        ReflectionTestUtils.setField(service, "cmsModulesRepository", modules);
        ReflectionTestUtils.setField(service, "cmsPermissionRepository", mock(CMSPermissionRepository.class));
    }

    @Test
    void unregisteredControllerIsDeniedToNonAdmins() {
        when(users.findRoleIdsByUserId(7L)).thenReturn(List.of(3L));
        when(modules.findByControllerName(anyString())).thenReturn(null);
        assertThat(service.can(7L, "permission", "read")).isFalse();
        assertThat(service.can(7L, "oauth", "edit")).isFalse();
    }

    @Test
    void selfCheckingUtilitiesStayOpen() {
        when(users.findRoleIdsByUserId(7L)).thenReturn(List.of(3L));
        when(modules.findByControllerName(anyString())).thenReturn(null);
        assertThat(service.can(7L, "ajax", "read")).isTrue();
        assertThat(service.can(7L, "dashboard", "read")).isTrue();
        assertThat(service.can(7L, "", "read")).isTrue();
    }

    @Test
    void adminsStillReachEverything() {
        when(users.findRoleIdsByUserId(1L)).thenReturn(List.of(2L));
        assertThat(service.can(1L, "permission", "edit")).isTrue();
    }
}
