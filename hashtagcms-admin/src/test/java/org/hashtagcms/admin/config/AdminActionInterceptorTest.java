package org.hashtagcms.admin.config;

import org.hashtagcms.admin.service.PermissionService;
import org.hashtagcms.common.web.AdminAction;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.method.HandlerMethod;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/** @AdminAction names the permission a method needs; the interceptor checks it instead of guessing from the URL. */
class AdminActionInterceptorTest {

    @RequestMapping("/report")
    static class ReportController {
        @AdminAction("export")
        @GetMapping("/export")
        public String export() { return "exported"; }

        @GetMapping("/list")
        public String list() { return "list"; }
    }

    static class CustomReportController extends ReportController {
        @Override
        public String export() { return "custom"; }
    }

    private final PermissionService policy = mock(PermissionService.class);
    private final AdminPermissionInterceptor interceptor = new AdminPermissionInterceptor(policy);

    private boolean call(Object controller, String method, String uri, MockHttpServletResponse response) throws Exception {
        HandlerMethod handler = new HandlerMethod(controller, controller.getClass().getMethod(method));
        return interceptor.preHandle(new MockHttpServletRequest("GET", uri), response, handler);
    }

    @Test
    void annotatedMethodIsCheckedWithItsPermission() throws Exception {
        when(policy.can(null, "report", "export")).thenReturn(false);
        MockHttpServletResponse response = new MockHttpServletResponse();
        assertThat(call(new ReportController(), "export", "/admin/report/export", response)).isFalse();
        assertThat(response.getStatus()).isEqualTo(403);
        verify(policy).can(null, "report", "export");
        verify(policy, never()).can(null, "report", "read");

        when(policy.can(null, "report", "export")).thenReturn(true);
        assertThat(call(new ReportController(), "export", "/admin/report/export", new MockHttpServletResponse())).isTrue();
    }

    @Test
    void anOverrideKeepsTheMark() throws Exception {
        when(policy.can(null, "report", "export")).thenReturn(false);
        assertThat(call(new CustomReportController(), "export", "/admin/report/export", new MockHttpServletResponse())).isFalse();
    }

    @Test
    void unmarkedMethodKeepsTheActionOfItsUrl() throws Exception {
        when(policy.can(null, "report", "read")).thenReturn(true);
        assertThat(call(new ReportController(), "list", "/admin/report/list", new MockHttpServletResponse())).isTrue();
        verify(policy).can(null, "report", "read");
    }

    @Test
    void theModuleIsLeftOnTheRequestForTemplates() throws Exception {
        when(policy.can(null, "report", "read")).thenReturn(true);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/admin/report/list");
        interceptor.preHandle(request, new MockHttpServletResponse(),
                new HandlerMethod(new ReportController(), ReportController.class.getMethod("list")));
        assertThat(request.getAttribute(AdminPermissionInterceptor.CURRENT_MODULE)).isEqualTo("report");
    }

    @Test
    void builtInDownloadNeedsTheDownloadPermission() throws Exception {
        assertThat(org.springframework.core.annotation.AnnotatedElementUtils.findMergedAnnotation(
                org.hashtagcms.admin.controller.BaseController.class.getMethod("download"), AdminAction.class).value())
                .isEqualTo("download");
    }
}
