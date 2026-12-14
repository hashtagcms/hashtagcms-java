package org.hashtagcms.api.controller;

import org.hashtagcms.core.config.UserType;
import org.hashtagcms.core.model.User;
import org.hashtagcms.core.security.CustomUserDetails;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/** Cache-management API: self-guards with 401, and clearAll clears every named cache. */
class CacheControllerTest {

    @AfterEach
    void clearAuth() {
        SecurityContextHolder.clearContext();
    }

    @SuppressWarnings("unchecked")
    private CacheController controller(CacheManager cm) {
        ObjectProvider<RedisConnectionFactory> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null); // no Redis → CacheManager path
        return new CacheController(cm, provider);
    }

    private void authenticate() {
        authenticateAs(UserType.Staff, "admin");
    }

    private static User user(UserType userType, String role) {
        org.hashtagcms.core.model.Role r = new org.hashtagcms.core.model.Role();
        r.setName(role);
        return User.builder().name("Test").email("test@example.com").userType(userType)
                .roles(role == null ? List.of() : List.of(r)).build();
    }

    /** Signed in with an API bearer token, as BearerTokenAuthenticationFilter does it. */
    private void authenticateAs(UserType userType, String role) {
        SecurityContextHolder.getContext().setAuthentication(
                new org.hashtagcms.api.security.ApiBearerAuthentication(new CustomUserDetails(user(userType, role))));
    }

    @Test
    void unauthenticatedIs401() {
        ResponseEntity<?> r = controller(mock(CacheManager.class)).index("*");
        assertThat(r.getStatusCode().value()).isEqualTo(401);
    }

    @Test
    void sessionCookieIsNotEnough() {
        // An admin signed in with a session (form login): API requests carry no CSRF token, so the cookie alone
        // would let another site clear the cache. PHP's private API takes bearer tokens only.
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(new CustomUserDetails(user(UserType.Staff, "super-admin")), "x",
                        AuthorityUtils.createAuthorityList("ROLE_USER")));
        CacheManager cm = mock(CacheManager.class);
        assertThat(controller(cm).clearAll().getStatusCode().value()).isEqualTo(401);
        verify(cm, never()).getCacheNames();
    }

    @Test
    void nonStaffIs403() {
        authenticateAs(UserType.Visitor, null);
        ResponseEntity<?> r = controller(mock(CacheManager.class)).index("*");
        assertThat(r.getStatusCode().value()).isEqualTo(403);
    }

    @Test
    void staffWithoutAnAdminRoleIs403() {
        // PHP EnsureAdminApiAccess: isAdmin(), so an editor (Staff) is refused.
        authenticateAs(UserType.Staff, "editor");
        assertThat(controller(mock(CacheManager.class)).index("*").getStatusCode().value()).isEqualTo(403);
        authenticateAs(UserType.Staff, "super-admin");
        assertThat(controller(mock(CacheManager.class)).index("*").getStatusCode().value()).isEqualTo(200);
    }

    @Test
    void clearAllClearsEveryNamedCache() {
        authenticate();
        CacheManager cm = mock(CacheManager.class);
        Cache a = mock(Cache.class), b = mock(Cache.class);
        when(cm.getCacheNames()).thenReturn(List.of("A", "B"));
        when(cm.getCache("A")).thenReturn(a);
        when(cm.getCache("B")).thenReturn(b);

        ResponseEntity<?> r = controller(cm).clearAll();

        assertThat(r.getStatusCode().value()).isEqualTo(200);
        verify(a).clear();
        verify(b).clear();
    }

    @Test
    void clearKeyRequiresKey() {
        authenticate();
        ResponseEntity<?> r = controller(mock(CacheManager.class)).clearKey(null, null);
        assertThat(r.getStatusCode().value()).isEqualTo(400);
    }

    @Test
    void clearSiteConfigWithoutSiteIs400AndClearsNothing() {
        authenticate();
        CacheManager cm = mock(CacheManager.class);
        Cache sc = mock(Cache.class);
        when(cm.getCache(anyString())).thenReturn(sc);
        assertThat(controller(cm).clearSiteConfig(null, null).getStatusCode().value()).isEqualTo(400);
        assertThat(controller(cm).clearLoadData(" ", null).getStatusCode().value()).isEqualTo(400);
        verify(sc, org.mockito.Mockito.never()).clear();
    }

    @Test
    void inMemoryClearRemovesOnlyThatSitesEntries() {
        authenticate();
        org.springframework.cache.concurrent.ConcurrentMapCache cache =
                new org.springframework.cache.concurrent.ConcurrentMapCache("x");
        cache.put(org.hashtagcms.support.CacheConstant.sitePrefix("a") + "home", 1);
        cache.put(org.hashtagcms.support.CacheConstant.sitePrefix("b") + "home", 2);
        CacheManager cm = mock(CacheManager.class);
        when(cm.getCache(anyString())).thenReturn(cache);
        ResponseEntity<?> r = controller(cm).clearSiteConfig(null, "a");
        assertThat(r.getStatusCode().value()).isEqualTo(200);
        assertThat(cache.getNativeCache()).hasSize(1);
        assertThat(cache.get(org.hashtagcms.support.CacheConstant.sitePrefix("b") + "home")).isNotNull();
    }

    @Test
    void siteWithPatternCharactersIs400AndClearsNothing() {
        authenticate();
        CacheManager cm = mock(CacheManager.class);
        Cache sc = mock(Cache.class);
        when(cm.getCache(anyString())).thenReturn(sc);
        for (String bad : new String[]{"*", "a*", "a?b", "[ab]", "a b", "a|b", "a:b"}) {
            assertThat(controller(cm).clearSiteConfig(bad, null).getStatusCode().value()).as(bad).isEqualTo(400);
            assertThat(controller(cm).clearLoadData(null, bad).getStatusCode().value()).as(bad).isEqualTo(400);
        }
        verify(sc, org.mockito.Mockito.never()).clear();
        verify(sc, org.mockito.Mockito.never()).evict(org.mockito.ArgumentMatchers.any());
        assertThat(CacheController.siteContext("my-site_1.org", null)).isEqualTo("my-site_1.org");
    }

    /** Staff whose role "keeper" holds the given permissions (no admin role). */
    private void authenticateAsStaffWith(String... permissions) {
        org.hashtagcms.core.model.Role r = new org.hashtagcms.core.model.Role();
        r.setName("keeper");
        r.setPermissions(java.util.Arrays.stream(permissions)
                .map(n -> org.hashtagcms.core.model.Permission.builder().name(n).build()).toList());
        User u = User.builder().name("Keeper").email("keeper@example.com").userType(UserType.Staff)
                .roles(List.of(r)).build();
        SecurityContextHolder.getContext().setAuthentication(
                new org.hashtagcms.api.security.ApiBearerAuthentication(new CustomUserDetails(u)));
    }

    @Test
    void staffWithoutClearCacheIs403() {
        authenticateAsStaffWith("read", "edit");
        CacheManager cm = mock(CacheManager.class);
        assertThat(controller(cm).clearAll().getStatusCode().value()).isEqualTo(403);
        verify(cm, never()).getCacheNames();
    }

    @Test
    void staffWithClearCacheMayClear() {
        authenticateAsStaffWith("read", "clear-cache");
        CacheManager cm = mock(CacheManager.class);
        when(cm.getCacheNames()).thenReturn(List.of());
        assertThat(controller(cm).clearAll().getStatusCode().value()).isEqualTo(200);
        assertThat(controller(cm).index("*").getStatusCode().value()).isEqualTo(200);
    }

    @Test
    void aVisitorWithClearCacheIsStill403() {
        org.hashtagcms.core.model.Role r = new org.hashtagcms.core.model.Role();
        r.setName("keeper");
        r.setPermissions(List.of(org.hashtagcms.core.model.Permission.builder().name("clear-cache").build()));
        User u = User.builder().name("V").email("v@example.com").userType(UserType.Visitor).roles(List.of(r)).build();
        SecurityContextHolder.getContext().setAuthentication(
                new org.hashtagcms.api.security.ApiBearerAuthentication(new CustomUserDetails(u)));
        assertThat(controller(mock(CacheManager.class)).clearAll().getStatusCode().value()).isEqualTo(403);
    }
}
