package org.hashtagcms.support.security;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.core.userdetails.UserDetailsService;

/**
 * Marks the library's own user store (core's database users). The library's sign-in pieces (remember-me on the
 * website and admin chains, "log out other devices", the local principal in {@code api} mode) look it up through
 * {@link #pick(ObjectProvider)}, so an app with a {@link UserDetailsService} of its own next to the library's still
 * starts, and the library keeps reading its own users even when the app's is {@code @Primary}.
 */
public interface CmsUserDetailsService extends UserDetailsService {

    /**
     * The library's user store when there is one; otherwise the app's only {@link UserDetailsService} (or its
     * {@code @Primary} one), as before; {@code null} when there is none, or several with none of them the library's
     * or {@code @Primary}.
     */
    static UserDetailsService pick(ObjectProvider<UserDetailsService> services) {
        if (services == null) {
            return null;
        }
        return services.orderedStream()
                .filter(CmsUserDetailsService.class::isInstance)
                .findFirst()
                .orElseGet(services::getIfUnique);
    }
}
