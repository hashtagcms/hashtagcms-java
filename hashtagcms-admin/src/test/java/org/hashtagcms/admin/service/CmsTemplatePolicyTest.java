package org.hashtagcms.admin.service;

import org.hashtagcms.admin.baseoperations.UserOperations;
import org.hashtagcms.admin.config.AdminPermissionInterceptor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/** ${@cms.can('download')} in a template asks the policy about the module the request is for. */
class CmsTemplatePolicyTest {

    private final PermissionService policy = mock(PermissionService.class);
    private final UserOperations users = mock(UserOperations.class);
    private final CmsTemplatePolicy cms = new CmsTemplatePolicy(policy, users);

    @AfterEach
    void clear() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void asksAboutTheCurrentModule() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/admin/page");
        request.setAttribute(AdminPermissionInterceptor.CURRENT_MODULE, "page");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        when(users.getUserId()).thenReturn(7L);
        when(policy.can(7L, "page", "download", null)).thenReturn(true);
        Object row = new Object();
        when(policy.can(7L, "page", "edit", row)).thenReturn(false);

        assertThat(cms.can("download")).isTrue();
        assertThat(cms.can("edit", row)).isFalse();
    }

    @Test
    void canNameAnotherModule() {
        when(users.getUserId()).thenReturn(7L);
        when(policy.can(7L, "blog", "read", null)).thenReturn(true);
        assertThat(cms.can("read", null, "blog")).isTrue();
    }

    @Test
    void noModuleNoAccess() {
        assertThat(cms.can("read")).isFalse();
        verifyNoInteractions(policy);
    }
}
