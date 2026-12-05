package org.hashtagcms.admin.baseoperations;

import org.hashtagcms.core.model.CMSPermission;
import org.hashtagcms.core.repo.jparepos.CMSModulesRepository;
import org.hashtagcms.core.repo.jparepos.UserRepository;
import org.hashtagcms.core.security.CustomUserDetails;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Component
public class UserOperations {

    @Autowired
    private UserRepository userRepository;

    public boolean isAdmin() {
        return isSuperAdmin() || currentUser().map(u -> {
            var user = u.getUser();
            if (user == null || user.getRoles() == null) return false;
            return user.getRoles().stream().anyMatch(r ->
                    "admin".equalsIgnoreCase(r.getName()) || (r.getId() != null && (r.getId() == 1L || r.getId() == 2L))
            );
        }).orElse(false);
    }

    /**
     * PHP {@code User::isContributor()} and not an admin: a contributor may only manage records
     * they created ({@code insert_by}, else {@code user_id}).
     */
    public boolean isContributorOnly() {
        if (isAdmin()) return false;
        return currentUser().map(u -> {
            var user = u.getUser();
            if (user == null || user.getRoles() == null) return false;
            return user.getRoles().stream().anyMatch(r -> "contributor".equalsIgnoreCase(r.getName()));
        }).orElse(false);
    }

    public Set<String> getUserRights() {
        if (isSuperAdmin() || isAdmin()) {
            return Set.of("read", "edit", "delete", "approve", "publish");
        }
        return currentUser().map(u -> userRepository.getUserRightsByEmail(u.getUsername())).orElse(Set.of());
    }

    public List<CMSPermission> getAllowedModules() {
        return currentUser().map(u -> userRepository.getUserModules(u.getUserId()))
                .orElse(Collections.emptyList());
    }

    public Optional<CustomUserDetails> currentUser() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return (auth != null && auth.getPrincipal() instanceof CustomUserDetails u) ? Optional.of(u) : Optional.empty();
    }

    public Long getUserId() {
        return currentUser().map(CustomUserDetails::getUserId).orElse(null);
    }

    public boolean isSuperAdmin() {
        return currentUser().map(u -> {
            var user = u.getUser();
            if (user == null || user.getRoles() == null) return false;
            return user.getRoles().stream().anyMatch(r ->
                    "super-admin".equalsIgnoreCase(r.getName()) ||
                    "super-duper-admin".equalsIgnoreCase(r.getName()) ||
                    (r.getId() != null && r.getId() == 1L)
            );
        }).orElse(false);
    }
}
