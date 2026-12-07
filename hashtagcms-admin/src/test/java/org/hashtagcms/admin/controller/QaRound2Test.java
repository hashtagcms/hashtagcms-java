package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.baseoperations.CsvExport;
import org.hashtagcms.admin.config.AdminPermissionInterceptor;
import org.hashtagcms.admin.service.PermissionService;
import org.hashtagcms.admin.util.validation.rules.RequiredRule;
import org.hashtagcms.core.config.UserType;
import org.hashtagcms.core.model.User;
import org.hashtagcms.core.security.CustomUserDetails;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.method.HandlerMethod;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** QA round 2 (2026-12-07): the fixes that have a unit-sized shape. */
class QaRound2Test {

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void csvWritesDatesAsPhpDoes() {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", 1L);
        row.put("name", "India");
        row.put("created_at", LocalDateTime.of(2026, 9, 5, 10, 17, 25, 123_000_000));
        row.put("updated_at", "2026-09-05T10:17:25.5");
        String csv = CsvExport.toCsv(List.of(row), List.of());
        assertThat(csv).isEqualTo("id,name,created_at,updated_at\r\n1,India,2026-09-05 10:17:25,2026-09-05 10:17:25\r\n");
    }

    @Test
    void csvFollowsTheGivenColumnOrder() {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("iso_code", "IN");
        row.put("zone_id", 3);
        row.put("id", 1L);
        String csv = CsvExport.toCsv(List.of(row), List.of(), List.of("id", "zone_id", "currency_id", "iso_code"));
        assertThat(csv).startsWith("id,zone_id,iso_code\r\n");
    }

    @Test
    void aMenuModuleSendsCreateAndEditToItself() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/hashtag-cms/admin/setting/edit/5");
        request.setContextPath("/hashtag-cms");
        assertThat(MenuModule.redirectToIndex(request, "setting")).isEqualTo("redirect:/admin/setting");
        assertThat(MenuModule.redirectToIndex(new MockHttpServletRequest("GET", "/admin/layout/create"), "layout"))
                .isEqualTo("redirect:/admin/layout");
    }

    @Test
    void requiredMessageNamesTheFieldNotTheColumn() {
        assertThat(new RequiredRule().validate("lang_page_content", "", new String[0], Map.of()))
                .isEqualTo("The page content field is required.");
    }

    @Test
    void aSignedInVisitorGetsA403NotARedirect() throws Exception {
        User user = new User();
        user.setUserType(UserType.Visitor);
        CustomUserDetails principal = mock(CustomUserDetails.class);
        when(principal.getUser()).thenReturn(user);
        when(principal.getUsername()).thenReturn("visitor@example.com");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, "n/a", List.of()));

        AdminPermissionInterceptor interceptor = new AdminPermissionInterceptor(mock(PermissionService.class));
        MockHttpServletResponse response = new MockHttpServletResponse();
        HandlerMethod handler = new HandlerMethod(this, getClass().getDeclaredMethod("clear"));

        assertThat(interceptor.preHandle(new MockHttpServletRequest("GET", "/admin"), response, handler)).isFalse();
        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getErrorMessage()).isEqualTo("You don't have permission to access this module.");
        assertThat(response.getRedirectedUrl()).isNull();
    }
}
