package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.baseoperations.UserOperations;
import org.hashtagcms.admin.cmsmodel.UserWrapper;
import org.hashtagcms.admin.service.StaffRules;
import org.hashtagcms.core.model.Role;
import org.hashtagcms.core.repo.jparepos.RoleRepository;
import org.hashtagcms.core.repo.jparepos.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/** The Author module asks StaffRules before saving, deleting or changing module grants (rules: StaffRulesTest). */
class AuthorControllerRoleTest {

    private final UserOperations userOps = mock(UserOperations.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final RoleRepository roleRepository = mock(RoleRepository.class);
    private AuthorController controller;

    private final StaffRules rules = mock(StaffRules.class);

    @BeforeEach
    void setUp() {
        controller = new AuthorController(mock(UserWrapper.class));
        ReflectionTestUtils.setField(controller, "userOps", userOps);
        ReflectionTestUtils.setField(controller, "userRepository", userRepository);
        ReflectionTestUtils.setField(controller, "roleRepository", roleRepository);
        ReflectionTestUtils.setField(controller, "staffRules", rules);
    }

    @Test
    void savesDeletesAndGrantsGoThroughStaffRules() {
        when(rules.userSaveDenied(20L, List.of(2L), null, "Staff")).thenReturn("Only a super admin can give admin roles.");
        assertThat(controller.roleChangeDenied(20L, List.of(2L), null, "Staff")).isEqualTo("Only a super admin can give admin roles.");
        when(rules.userDeleteDenied(10L)).thenReturn("You cannot delete your own account.");
        assertThat(controller.deleteDenied(10L)).isEqualTo("You cannot delete your own account.");
        when(rules.modulePermissionsDenied(10L)).thenReturn("You cannot change your own permissions.");
        var response = controller.saveModulePermissions(Map.of("userId", 10, "cmsModuleData", List.of()));
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }
}
