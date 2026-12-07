package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.baseoperations.ListingOperations;
import org.hashtagcms.admin.config.AdminPermissionInterceptor;
import org.hashtagcms.admin.util.validation.rules.BetweenRule;
import org.hashtagcms.admin.util.validation.rules.IntegerRule;
import org.hashtagcms.core.model.Country;
import org.hashtagcms.core.model.Zone;
import org.hashtagcms.core.repo.jparepos.CountryRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Smaller admin behaviours ported from PHP: city zone, city rules, records per page. */
class AdminMinorParityTest {

    @AfterEach
    void clear() {
        RequestContextHolder.resetRequestAttributes();
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
    }

    private static void signIn(long userId, Long roleId, String roleName) {
        org.hashtagcms.core.model.User user = new org.hashtagcms.core.model.User();
        user.setId(userId);
        user.setUserType(org.hashtagcms.core.config.UserType.Staff);
        org.hashtagcms.core.model.Role role = new org.hashtagcms.core.model.Role();
        role.setId(roleId);
        role.setName(roleName);
        user.setRoles(java.util.List.of(role));
        var principal = new org.hashtagcms.core.security.CustomUserDetails(user);
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(principal, null, java.util.List.of()));
    }

    /** PHP BeMiddleware: staff with no granted site get 403; the current site moves to a granted one. */
    @Test
    void staffWithoutSitesAreLockedOutAndTheCurrentSiteMustBeGranted() throws Exception {
        org.hashtagcms.admin.service.PermissionService perms = mock(org.hashtagcms.admin.service.PermissionService.class);
        Map<Long, java.util.List<Long>> grants = Map.of(7L, java.util.List.of(), 8L, java.util.List.of(3L, 4L));
        AdminPermissionInterceptor interceptor = new AdminPermissionInterceptor(perms, grants::get);
        org.springframework.web.method.HandlerMethod handler = new org.springframework.web.method.HandlerMethod(
                new Object(), Object.class.getMethod("toString"));

        signIn(7L, 3L, "staff");
        MockHttpServletRequest none = new MockHttpServletRequest("GET", "/admin");
        MockHttpServletResponse denied = new MockHttpServletResponse();
        assertThat(interceptor.preHandle(none, denied, handler)).isFalse();
        assertThat(denied.getStatus()).isEqualTo(403);
        assertThat(denied.getErrorMessage()).isEqualTo(AdminPermissionInterceptor.NO_SITES);
        // signing out still works
        assertThat(interceptor.preHandle(new MockHttpServletRequest("POST", "/admin/logout"), new MockHttpServletResponse(), handler)).isTrue();

        signIn(8L, 3L, "staff");
        MockHttpServletRequest other = new MockHttpServletRequest("GET", "/admin");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(other));
        other.getSession().setAttribute("admin_site_id", 9L);
        assertThat(interceptor.preHandle(other, new MockHttpServletResponse(), handler)).isTrue();
        assertThat(other.getSession().getAttribute("admin_site_id")).isEqualTo(3L);
        other.getSession().setAttribute("admin_site_id", 4L);
        interceptor.preHandle(other, new MockHttpServletResponse(), handler);
        assertThat(other.getSession().getAttribute("admin_site_id")).isEqualTo(4L);

        // a super admin needs no grant
        signIn(7L, 1L, "Super Admin");
        assertThat(interceptor.preHandle(new MockHttpServletRequest("GET", "/admin"), new MockHttpServletResponse(), handler)).isTrue();
    }

    @Test
    void cityZoneComesFromItsCountry() {
        CountryRepository countries = mock(CountryRepository.class);
        Zone zone = new Zone();
        zone.setId(4L);
        Country country = new Country();
        country.setZone(zone);
        when(countries.findById(12L)).thenReturn(Optional.of(country));
        CityController city = new CityController(mock(org.hashtagcms.admin.cmsmodel.CityWrapper.class));
        ReflectionTestUtils.setField(city, "countryRepository", countries);

        assertThat(city.countryZoneId("12")).isEqualTo(4L);
        assertThat(city.countryZoneId("99")).isNull();
        assertThat(city.countryZoneId("x")).isNull();
        assertThat(city.countryZoneId(null)).isNull();
    }

    @Test
    void betweenAndIntegerRules() {
        BetweenRule between = new BetweenRule();
        String[] lat = {"-90", "90"};
        assertThat(between.validate("latitude", "45.5", lat, Map.of())).isNull();
        assertThat(between.validate("latitude", "", lat, Map.of())).isNull();
        assertThat(between.validate("latitude", "91", lat, Map.of())).isEqualTo("The latitude field must be between -90 and 90.");
        assertThat(between.validate("latitude", "-90.1", lat, Map.of())).isNotNull();

        IntegerRule integer = new IntegerRule();
        assertThat(integer.validate("tax_behavior", "1", new String[0], Map.of())).isNull();
        assertThat(integer.validate("tax_behavior", null, new String[0], Map.of())).isNull();
        assertThat(integer.validate("tax_behavior", "1.5", new String[0], Map.of())).isNotNull();
    }

    @Test
    void recordsPerPageIsKeptInTheSessionAndBounded() throws Exception {
        AdminPermissionInterceptor interceptor = new AdminPermissionInterceptor(mock(org.hashtagcms.admin.service.PermissionService.class));
        org.springframework.web.method.HandlerMethod handler = new org.springframework.web.method.HandlerMethod(
                new Object(), Object.class.getMethod("toString"));
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/admin");
        req.setParameter("records_per_page", "5000");
        interceptor.preHandle(req, new MockHttpServletResponse(), handler);
        assertThat(req.getSession().getAttribute(AdminPermissionInterceptor.RECORDS_PER_PAGE)).isEqualTo(200L);

        ListingOperations<?, ?> listing = new ListingOperations<>();
        org.hashtagcms.admin.config.AdminUiConfig ui = mock(org.hashtagcms.admin.config.AdminUiConfig.class);
        when(ui.getLimit()).thenReturn(20L);
        ReflectionTestUtils.setField(listing, "uiConfig", ui);
        assertThat(ReflectionTestUtils.<Long>invokeMethod(listing, "perPage")).isEqualTo(20L); // no request bound

        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(req));
        assertThat(ReflectionTestUtils.<Long>invokeMethod(listing, "perPage")).isEqualTo(200L);

        MockHttpServletRequest bad = new MockHttpServletRequest("GET", "/admin");
        bad.setParameter("records_per_page", "abc");
        interceptor.preHandle(bad, new MockHttpServletResponse(), handler);
        assertThat(bad.getSession().getAttribute(AdminPermissionInterceptor.RECORDS_PER_PAGE)).isNull();
    }
}
