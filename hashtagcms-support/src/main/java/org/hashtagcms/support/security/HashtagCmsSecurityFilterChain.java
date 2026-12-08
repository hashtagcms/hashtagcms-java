package org.hashtagcms.support.security;

import jakarta.servlet.Filter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.web.SecurityFilterChain;

import java.util.List;

/**
 * A security filter chain that covers only HashtagCMS's own paths, such as the admin panel's. It is kept when the host
 * application defines its own {@link SecurityFilterChain}, and it does not switch off the default chain in
 * {@link WebSecurityConfig} either, so the admin stays protected whatever the host does.
 */
public final class HashtagCmsSecurityFilterChain implements SecurityFilterChain {

    private final SecurityFilterChain delegate;

    public HashtagCmsSecurityFilterChain(SecurityFilterChain delegate) {
        this.delegate = delegate;
    }

    @Override
    public boolean matches(HttpServletRequest request) {
        return delegate.matches(request);
    }

    @Override
    public List<Filter> getFilters() {
        return delegate.getFilters();
    }

    @Override
    public String toString() {
        return "HashtagCmsSecurityFilterChain[" + delegate + "]";
    }
}
