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
        authenticateAs(UserType.Staff);
    }

    private void authenticateAs(UserType userType) {
        User user = User.builder().name("Test").email("test@example.com").userType(userType).build();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(new CustomUserDetails(user), "x",
                        AuthorityUtils.createAuthorityList("ROLE_USER")));
    }

    @Test
    void unauthenticatedIs401() {
        ResponseEntity<?> r = controller(mock(CacheManager.class)).index("*");
        assertThat(r.getStatusCode().value()).isEqualTo(401);
    }

    @Test
    void nonStaffIs403() {
        authenticateAs(UserType.Visitor);
        ResponseEntity<?> r = controller(mock(CacheManager.class)).index("*");
        assertThat(r.getStatusCode().value()).isEqualTo(403);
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
    void clearSiteConfigClearsNamedCacheWhenNoRedis() {
        authenticate();
        CacheManager cm = mock(CacheManager.class);
        Cache sc = mock(Cache.class);
        when(cm.getCache(anyString())).thenReturn(sc);
        ResponseEntity<?> r = controller(cm).clearSiteConfig(null, null);
        assertThat(r.getStatusCode().value()).isEqualTo(200);
        verify(sc).clear();
    }
}
