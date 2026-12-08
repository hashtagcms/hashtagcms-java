package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.cmsmodel.RoleWrapper;
import org.hashtagcms.admin.service.StaffRules;
import org.hashtagcms.core.model.Role;
import org.hashtagcms.core.repo.jparepos.RoleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/** The Role module asks StaffRules before saving or deleting a role (rules: StaffRulesTest). */
class RoleControllerGuardTest {

    private final StaffRules rules = mock(StaffRules.class);
    private final RoleRepository roleRepository = mock(RoleRepository.class);
    private RoleController controller;

    @BeforeEach
    void setUp() {
        controller = new RoleController(mock(RoleWrapper.class));
        ReflectionTestUtils.setField(controller, "staffRules", rules);
        ReflectionTestUtils.setField(controller, "roleRepository", roleRepository);
    }

    @Test
    void saveAndDeleteGoThroughStaffRules() {
        Role admin = new Role();
        admin.setId(2L);
        admin.setName("admin");
        when(rules.roleSaveDenied(admin, "admin")).thenReturn("Only a super admin can edit an admin role.");
        assertThat(controller.roleSaveDenied(admin, "admin")).isEqualTo("Only a super admin can edit an admin role.");

        when(roleRepository.findById(2L)).thenReturn(Optional.of(admin));
        when(rules.roleDeleteDenied(admin)).thenReturn("Only a super admin can delete an admin role.");
        assertThat(controller.deleteDenied(2L)).isEqualTo("Only a super admin can delete an admin role.");
        assertThat(controller.deleteDenied(99L)).isNull();
    }
}
