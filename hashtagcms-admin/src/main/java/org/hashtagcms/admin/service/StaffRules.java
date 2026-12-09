package org.hashtagcms.admin.service;

import org.hashtagcms.admin.baseoperations.UserOperations;
import org.hashtagcms.core.config.UserType;
import org.hashtagcms.core.model.Role;
import org.hashtagcms.core.model.Site;
import org.hashtagcms.core.model.User;
import org.hashtagcms.core.repo.jparepos.RoleRepository;
import org.hashtagcms.core.repo.jparepos.UserRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Who may manage which people and roles in the admin panel. One rule: you can only manage people and roles
 * ranked below you.
 *
 * <p>Ranks: 3 super admin (role super-admin or super-duper-admin), 2 admin (role admin), 1 staff (any other role,
 * or user type Staff), 0 everyone else (visitors). A role's rank is 3, 2 or 1 by the same names. As in
 * {@link UserOperations}, role id 1 also counts as super admin and role id 2 as admin.</p>
 *
 * <ul>
 *   <li>A super admin manages everyone and every role, themselves included: they may change their own roles,
 *       sites, user type and module permissions. The one exception keeps the panel reachable: the last super
 *       admin cannot give up their own super admin role or Staff type. Nobody may delete their own account, and
 *       the super admin roles can be neither deleted nor renamed.</li>
 *   <li>Everyone else may not change their own roles, sites, user type or module permissions.</li>
 *   <li>Anyone else may manage a person only when that person's rank, before and after the change, is below
 *       their own, and every site of that person is a site they manage. They may give only roles ranked below
 *       their own, and only sites they manage.</li>
 *   <li>Anyone else may create, edit or delete a role only when its rank, before and after a rename, is below
 *       their own. So an admin manages the staff roles; only a super admin touches the admin roles.</li>
 * </ul>
 *
 * <p>The Author and Role modules still need their usual edit/delete rights first: these rules only narrow them.
 * PHP: {@code HashtagCms\Core\Policies\StaffRules}.</p>
 */
@Service
public class StaffRules {

    public static final int RANK_NONE = 0;
    public static final int RANK_STAFF = 1;
    public static final int RANK_ADMIN = 2;
    public static final int RANK_SUPER = 3;

    public static final Set<String> SUPER_ROLES = Set.of("super-admin", "super-duper-admin");
    public static final Set<String> ADMIN_ROLES = Set.of("admin");

    private final UserOperations userOps;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final ObjectProvider<SiteAccessGuard> siteAccessGuard;

    public StaffRules(UserOperations userOps, UserRepository userRepository, RoleRepository roleRepository,
                      ObjectProvider<SiteAccessGuard> siteAccessGuard) {
        this.userOps = userOps;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.siteAccessGuard = siteAccessGuard;
    }

    public static int roleRank(Long id, String name) {
        String n = name == null ? "" : name.trim().toLowerCase(Locale.ROOT);
        if (SUPER_ROLES.contains(n) || Long.valueOf(1L).equals(id)) return RANK_SUPER;
        if (ADMIN_ROLES.contains(n) || Long.valueOf(2L).equals(id)) return RANK_ADMIN;
        return RANK_STAFF;
    }

    public static int roleRank(Role role) {
        return role == null ? RANK_NONE : roleRank(role.getId(), role.getName());
    }

    static int rankOfRoles(Collection<Role> roles) {
        int rank = RANK_NONE;
        if (roles != null) {
            for (Role r : roles) rank = Math.max(rank, roleRank(r));
        }
        return rank;
    }

    public int userRank(Long userId) {
        if (userId == null) return RANK_NONE;
        User user = userRepository.findById(userId.intValue()).orElse(null);
        if (user == null) return RANK_NONE;
        List<Long> ids = userRepository.findRoleIdsByUserId(userId);
        int rank = (ids == null || ids.isEmpty()) ? RANK_NONE : rankOfRoles(roleRepository.findAllById(ids));
        if (rank == RANK_NONE && user.getUserType() == UserType.Staff) rank = RANK_STAFF;
        return rank;
    }

    private Long me() {
        return userOps.getUserId();
    }

    /**
     * Why the signed-in user may not save this person, or null when allowed. {@code targetId} is null for a new
     * person; {@code roleIds} and {@code siteIds} are the new roles and sites, or null when not being changed;
     * {@code userType} the new user type ("Staff" or "Visitor"), or null when unchanged.
     */
    public String userSaveDenied(Long targetId, List<Long> roleIds, List<Long> siteIds, String userType) {
        Long me = me();
        if (me == null) return "Unauthenticated.";
        User target = targetId == null ? null : userRepository.findById(targetId.intValue()).orElse(null);
        int myRank = userRank(me);
        if (target != null && Objects.equals(targetId, me)) {
            String currentType = target.getUserType() == null ? null : target.getUserType().name();
            boolean typeChanges = userType != null && !userType.equals(currentType);
            if (myRank == RANK_SUPER) {
                return lastSuperAdminDenied(me, roleIds, typeChanges ? userType : currentType);
            }
            if (roleIds != null || siteIds != null || typeChanges) {
                return "You cannot change your own roles, sites or user type.";
            }
            return null;
        }
        if (myRank == RANK_SUPER) return null;

        if (target != null) {
            String denied = manageDenied(myRank, targetId);
            if (denied != null) return denied;
        }

        List<Role> newRoles;
        if (roleIds != null) {
            newRoles = roleIds.isEmpty() ? List.of() : roleRepository.findAllById(roleIds);
        } else if (target != null) {
            List<Long> current = userRepository.findRoleIdsByUserId(targetId);
            newRoles = (current == null || current.isEmpty()) ? List.of() : roleRepository.findAllById(current);
        } else {
            newRoles = List.of();
        }
        int newRank = rankOfRoles(newRoles);
        if (newRank >= myRank) {
            return myRank >= RANK_ADMIN ? "Only a super admin can give admin roles." : "You can only give roles ranked below your own.";
        }
        String type = userType != null ? userType
                : (target != null && target.getUserType() != null ? target.getUserType().name() : null);
        if (newRank == RANK_NONE && "Staff".equals(type) && RANK_STAFF >= myRank) {
            return "You can only manage people ranked below you.";
        }

        SiteAccessGuard guard = siteAccessGuard.getIfAvailable();
        if (siteIds != null && guard != null && !siteIds.stream().allMatch(guard::canAccessSite)) {
            return "You can only give sites you manage.";
        }
        return null;
    }

    /** Why the signed-in user may not delete this person, or null when allowed. */
    public String userDeleteDenied(Long targetId) {
        Long me = me();
        if (me == null) return "Unauthenticated.";
        if (Objects.equals(targetId, me)) return "You cannot delete your own account.";
        int myRank = userRank(me);
        return myRank == RANK_SUPER ? null : manageDenied(myRank, targetId);
    }

    /** Why the signed-in user may not change this person's module permissions, or null when allowed. */
    public String modulePermissionsDenied(Long targetId) {
        Long me = me();
        if (me == null) return "Unauthenticated.";
        int myRank = userRank(me);
        if (myRank == RANK_SUPER) return null;
        if (Objects.equals(targetId, me)) return "You cannot change your own permissions.";
        return manageDenied(myRank, targetId);
    }

    /**
     * A super admin editing their own account: refused only when they are the last super admin and the change
     * would take away their super admin role or their Staff type, which would leave nobody able to run the panel.
     */
    private String lastSuperAdminDenied(Long me, List<Long> roleIds, String newType) {
        boolean keepsSuperRole = roleIds == null
                || rankOfRoles(roleIds.isEmpty() ? List.of() : roleRepository.findAllById(roleIds)) == RANK_SUPER;
        boolean staysStaff = newType == null || "Staff".equals(newType);
        if (keepsSuperRole && staysStaff) return null;
        if (userRepository.countOtherSuperAdmins(me) > 0) return null;
        return "You are the only super admin, so you cannot remove your own super admin role or Staff type."
                + " Make someone else a super admin first.";
    }

    /** Why the signed-in user may not create ({@code existing} null) or save this role as {@code newName}. */
    public String roleSaveDenied(Role existing, String newName) {
        String name = newName == null ? "" : newName.trim();
        if (existing != null && roleRank(existing) == RANK_SUPER
                && !name.equalsIgnoreCase(existing.getName() == null ? "" : existing.getName().trim())) {
            return "The super admin role cannot be renamed.";
        }
        Long me = me();
        if (me == null) return "Unauthenticated.";
        int myRank = userRank(me);
        if (myRank == RANK_SUPER) return null;
        if (existing != null && roleRank(existing) >= myRank) {
            return myRank >= RANK_ADMIN ? "Only a super admin can edit an admin role." : "You can only change roles ranked below your own.";
        }
        if (roleRank(null, name) >= myRank) {
            return myRank >= RANK_ADMIN ? "Only a super admin can create or rename a role to " + name + "."
                    : "You can only change roles ranked below your own.";
        }
        return null;
    }

    /** Why the signed-in user may not delete this role, or null when allowed. */
    public String roleDeleteDenied(Role role) {
        if (roleRank(role) == RANK_SUPER) return "The super admin role cannot be deleted.";
        Long me = me();
        if (me == null) return "Unauthenticated.";
        int myRank = userRank(me);
        if (myRank == RANK_SUPER || roleRank(role) < myRank) return null;
        return myRank >= RANK_ADMIN ? "Only a super admin can delete an admin role." : "You can only delete roles ranked below your own.";
    }

    /** The target must rank below the signed-in user, and every site of the target must be one they manage. */
    private String manageDenied(int myRank, Long targetId) {
        int targetRank = userRank(targetId);
        if (targetRank >= myRank) {
            return targetRank >= RANK_ADMIN ? "Only a super admin can manage an admin." : "You can only manage people ranked below you.";
        }
        SiteAccessGuard guard = siteAccessGuard.getIfAvailable();
        if (guard != null) {
            Set<Long> theirs = new HashSet<>();
            userRepository.findById(targetId.intValue()).ifPresent(u -> {
                if (u.getSites() != null) for (Site s : u.getSites()) theirs.add(s.getId());
            });
            if (!theirs.stream().allMatch(guard::canAccessSite)) {
                return "This person also works on sites you do not manage.";
            }
        }
        return null;
    }
}
