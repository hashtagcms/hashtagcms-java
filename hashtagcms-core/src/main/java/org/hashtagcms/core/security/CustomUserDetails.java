package org.hashtagcms.core.security;
import org.hashtagcms.core.model.User;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;

@Slf4j
public class CustomUserDetails implements UserDetails, org.hashtagcms.support.security.CmsPrincipal {

    private final User user;

    public CustomUserDetails(User user) {
        this.user = user;
    }


    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of();
    }

    @Override
    public String getPassword() {
        return user.getPassword();
    }

    @Override
    public String getUsername() {
        return user.getEmail();
    }

    @Override
    public boolean isAccountNonExpired() {
        return user.getDeletedAt() == null;
    }

    @Override
    public Long getUserId() {
        return user.getId();
    }

    @Override
    public String getDisplayName() {
        return user.getName();
    }

    @Override
    public boolean isStaff() {
        return user.getUserType() == org.hashtagcms.core.config.UserType.Staff;
    }

    public User getUser() {
        return user;
    }



}
