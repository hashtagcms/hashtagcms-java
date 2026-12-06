package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.baseoperations.UserOperations;
import org.hashtagcms.admin.service.PermissionService;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

/** can() and authorize() in an admin controller ask the admin policy about the controller's module. */
class ControllerPolicyTest {

    @Test
    void canAndAuthorizeUseThePolicy() {
        BaseController<?, ?> c = new CountryController(mock(org.hashtagcms.admin.cmsmodel.CountryWrapper.class));
        PermissionService policy = mock(PermissionService.class);
        UserOperations users = mock(UserOperations.class);
        when(users.getUserId()).thenReturn(7L);
        ReflectionTestUtils.setField(c, "permissionService", policy);
        ReflectionTestUtils.setField(c, "userOperations", users);
        ReflectionTestUtils.setField(c, "moduleName", "country");
        Object row = new Object();
        when(policy.can(7L, "country", "export", null)).thenReturn(true);
        when(policy.can(7L, "country", "delete", row)).thenReturn(false);

        assertThat(c.can("export")).isTrue();
        assertThat(c.can("delete", row)).isFalse();
        c.authorize("export");
        assertThatThrownBy(() -> c.authorize("delete", row)).isInstanceOf(AccessDeniedException.class);
    }
}
