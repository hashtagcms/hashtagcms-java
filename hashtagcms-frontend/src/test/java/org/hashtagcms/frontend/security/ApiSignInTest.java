package org.hashtagcms.frontend.security;

import org.hashtagcms.api.gateway.UserGateway;
import org.hashtagcms.support.security.CmsPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.io.ByteArrayOutputStream;
import java.io.ObjectOutputStream;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

/** Sign-in through the API: the provider, the visitor of a request, and logout. */
class ApiSignInTest {

    /** Stands in for core's CustomUserDetails, the local user of a bundle, which the frontend sees as a CmsPrincipal. */
    static final class LocalUser extends User implements CmsPrincipal {
        private final Long id;
        private final String name;

        LocalUser(Long id, String name, String email) {
            super(email, "h", AuthorityUtils.createAuthorityList("ROLE_USER"));
            this.id = id;
            this.name = name;
        }

        @Override public Long getUserId() { return id; }
        @Override public String getDisplayName() { return name; }
        @Override public boolean isStaff() { return false; }
    }

    private static final UserGateway.SignedIn ANN = new UserGateway.SignedIn(
            new UserGateway.UserAccount(8L, "Ann", "a@b.co"), "Visitor", "1|abc");

    private final UserGateway users = mock(UserGateway.class);

    @AfterEach
    void reset() {
        SecurityContextHolder.clearContext();
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<UserDetailsService> local(UserDetailsService uds) {
        java.util.Map<String, Object> beans = uds == null ? java.util.Map.of() : java.util.Map.of("users", uds);
        return new org.springframework.beans.factory.support.StaticListableBeanFactory(beans)
                .getBeanProvider(UserDetailsService.class);
    }

    private static Authentication form(String email, String password) {
        return new UsernamePasswordAuthenticationToken(email, password);
    }

    @Test
    void aVisitorKnownOnlyToTheApiGetsAVisitorPrincipalAndTheToken() throws Exception {
        when(users.login("a@b.co", "secret1")).thenReturn(Optional.of(ANN));
        Authentication a = new ApiAuthenticationProvider(users, local(null)).authenticate(form(" a@b.co ", "secret1"));

        assertThat(a).isInstanceOf(ApiSignInToken.class);
        assertThat(a.isAuthenticated()).isTrue();
        assertThat(a.getCredentials()).isNull();
        assertThat(((ApiSignInToken) a).getApiToken()).isEqualTo("1|abc");
        VisitorPrincipal v = (VisitorPrincipal) a.getPrincipal();
        assertThat(v.getId()).isEqualTo(8L);
        assertThat(v.getUsername()).isEqualTo("a@b.co");
        assertThat(v.getPassword()).isNull();
        // kept in the HTTP session, so it must serialize
        new ObjectOutputStream(new ByteArrayOutputStream()).writeObject(a);
    }

    @Test
    void inABundleThePrincipalIsTheLocalUserSoTheAdminWorks() {
        when(users.login("a@b.co", "secret1")).thenReturn(Optional.of(ANN));
        LocalUser localAnn = new LocalUser(8L, "Ann", "a@b.co");
        UserDetailsService uds = mock(UserDetailsService.class);
        when(uds.loadUserByUsername("a@b.co")).thenReturn(localAnn);

        ApiSignInToken a = (ApiSignInToken) new ApiAuthenticationProvider(users, local(uds)).authenticate(form("a@b.co", "secret1"));
        assertThat(a.getPrincipal()).isSameAs(localAnn);
        assertThat(a.getApiToken()).isEqualTo("1|abc");

        when(uds.loadUserByUsername("a@b.co")).thenThrow(new UsernameNotFoundException("no"));
        assertThat(new ApiAuthenticationProvider(users, local(uds)).authenticate(form("a@b.co", "secret1")).getPrincipal())
                .isInstanceOf(VisitorPrincipal.class);
    }

    @Test
    void aWrongPasswordOrADownApiIsRefused() {
        ApiAuthenticationProvider p = new ApiAuthenticationProvider(users, local(null));
        when(users.login("a@b.co", "nope")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> p.authenticate(form("a@b.co", "nope"))).isInstanceOf(BadCredentialsException.class);
        assertThatThrownBy(() -> p.authenticate(form("", "x"))).isInstanceOf(BadCredentialsException.class);
        when(users.login("a@b.co", "secret1")).thenThrow(new IllegalStateException("down"));
        assertThatThrownBy(() -> p.authenticate(form("a@b.co", "secret1"))).isInstanceOf(AuthenticationServiceException.class);
        assertThat(p.supports(UsernamePasswordAuthenticationToken.class)).isTrue();
        assertThat(p.supports(AnonymousAuthenticationToken.class)).isFalse();
    }

    @Test
    void theCurrentVisitorInEitherMode() {
        assertThat(CurrentVisitor.isSignedIn()).isFalse();
        assertThat(CurrentVisitor.session()).isNull();

        SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken("k", "anon",
                AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));
        assertThat(CurrentVisitor.isSignedIn()).isFalse();

        SecurityContextHolder.getContext().setAuthentication(
                new ApiSignInToken(new VisitorPrincipal(8L, "Ann", "a@b.co", "Staff"), 8L, "1|abc"));
        assertThat(CurrentVisitor.session()).isEqualTo(new UserGateway.UserSession(8L, "1|abc"));
        assertThat(CurrentVisitor.name()).isEqualTo("Ann");
        assertThat(CurrentVisitor.isStaff()).isTrue();

        LocalUser db = new LocalUser(9L, "Bo", "b@b.co");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(db, null, db.getAuthorities()));
        assertThat(CurrentVisitor.session()).isEqualTo(new UserGateway.UserSession(9L, null));
        assertThat(CurrentVisitor.name()).isEqualTo("Bo");
        assertThat(CurrentVisitor.apiToken()).isNull();
    }

    @Test
    void logoutEndsTheApiToken() {
        ApiLogoutHandler h = new ApiLogoutHandler(users);
        h.logout(new MockHttpServletRequest(), new MockHttpServletResponse(),
                new ApiSignInToken(new VisitorPrincipal(8L, "Ann", "a@b.co", null), 8L, "1|abc"));
        verify(users).logout(new UserGateway.UserSession(8L, "1|abc"));
        h.logout(new MockHttpServletRequest(), new MockHttpServletResponse(), null);
        verifyNoMoreInteractions(users);
    }
}
