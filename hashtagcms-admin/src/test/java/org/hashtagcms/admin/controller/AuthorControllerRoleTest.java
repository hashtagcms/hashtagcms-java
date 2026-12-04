package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.baseoperations.UserOperations;
import org.hashtagcms.admin.cmsmodel.UserWrapper;
import org.hashtagcms.core.repo.jparepos.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/** Only a super admin may grant admin roles or change admin accounts and their own roles. */
class AuthorControllerRoleTest {

    private final UserOperations userOps = mock(UserOperations.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private AuthorController controller;

    @BeforeEach
    void setUp() {
        controller = new AuthorController(mock(UserWrapper.class));
        ReflectionTestUtils.setField(controller, "userOps", userOps);
        ReflectionTestUtils.setField(controller, "userRepository", userRepository);
        when(userOps.getUserId()).thenReturn(10L);
        when(userRepository.findRoleIdsByUserId(anyLong())).thenReturn(List.of(3L));
    }

    @Test
    void nonSuperAdminCannotGrantAdminRoles() {
        assertThat(controller.roleChangeDenied(20L, List.of(1L), null)).contains("grant admin roles");
        assertThat(controller.roleChangeDenied(null, List.of(2L), null)).contains("grant admin roles");
        assertThat(controller.roleChangeDenied(20L, List.of(3L), null)).isNull();
    }

    @Test
    void nonSuperAdminCannotChangeOwnRolesOrAnAdminAccount() {
        assertThat(controller.roleChangeDenied(10L, List.of(3L), null)).contains("your own");
        when(userRepository.findRoleIdsByUserId(30L)).thenReturn(List.of(1L));
        assertThat(controller.roleChangeDenied(30L, null, null)).contains("admin account");
    }

    @Test
    void superAdminMayDoAll() {
        when(userOps.isSuperAdmin()).thenReturn(true);
        assertThat(controller.roleChangeDenied(10L, List.of(1L, 2L), List.of(1L))).isNull();
    }

    @Test
    void nonSuperAdminCannotGrantModulePermissionsToSelf() {
        var response = controller.saveModulePermissions(Map.of("userId", 10, "cmsModuleData", List.of()));
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }
}
