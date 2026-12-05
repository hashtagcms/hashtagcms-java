package org.hashtagcms.frontend.security;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.io.Serial;
import java.util.Collection;
import java.util.List;

/**
 * A visitor signed in through the API (frontend in {@code api} mode, with no local user store). Kept in the HTTP
 * session with the rest of the security context, so it holds no password.
 */
public final class VisitorPrincipal implements UserDetails, org.hashtagcms.support.security.CmsPrincipal {

    @Serial
    private static final long serialVersionUID = 1L;

    private final Long id;
    private final String name;
    private final String email;
    private final String userType;

    public VisitorPrincipal(Long id, String name, String email, String userType) {
        this.id = id;
        this.name = name;
        this.email = email;
        this.userType = userType;
    }

    public Long getId() {
        return id;
    }

    @Override
    public Long getUserId() {
        return id;
    }

    @Override
    public String getDisplayName() {
        return name;
    }

    @Override
    public boolean isStaff() {
        return "Staff".equals(userType);
    }

    public String getName() {
        return name;
    }

    public String getEmail() {
        return email;
    }

    /** {@code Visitor}, {@code Staff}, or null when the API didn't say. */
    public String getUserType() {
        return userType;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_USER"));
    }

    @Override
    public String getPassword() {
        return null;
    }

    @Override
    public String getUsername() {
        return email;
    }
}
