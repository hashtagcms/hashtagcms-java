package org.hashtagcms.admin.service;

import org.hashtagcms.admin.baseoperations.UserOperations;
import org.hashtagcms.core.config.UserType;
import org.hashtagcms.core.model.Role;
import org.hashtagcms.core.model.Site;
import org.hashtagcms.core.model.User;
import org.hashtagcms.core.repo.jparepos.RoleRepository;
import org.hashtagcms.core.repo.jparepos.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** You can only manage people and roles ranked below you (PHP StaffRules parity). */
class StaffRulesTest {

    // roles: 1 super-admin, 2 admin, 3 editor, 7 "Admin" (privileged by name whatever its id)
    private final Map<Long, Role> roles = new HashMap<>();
    private final Map<Long, List<Long>> userRoles = new HashMap<>();
    private final Map<Long, User> users = new HashMap<>();
    private final UserOperations userOps = mock(UserOperations.class);
    private StaffRules rules;
    private UserRepository userRepository;

    private static final long SUPER = 1, ADMIN = 10, EDITOR = 20, EDITOR2 = 21, WIDE = 22, VISITOR = 30, OTHER_ADMIN = 40;

    private Role role(long id, String name) {
        Role r = new Role();
        r.setId(id);
        r.setName(name);
        roles.put(id, r);
        return r;
    }

    private void user(long id, UserType type, List<Long> roleIds, Long... siteIds) {
        User u = new User();
        u.setId(id);
        u.setUserType(type);
        List<Site> sites = new ArrayList<>();
        for (Long s : siteIds) {
            Site site = new Site();
            site.setId(s);
            sites.add(site);
        }
        u.setSites(sites);
        users.put(id, u);
        userRoles.put(id, roleIds);
    }

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        role(1, "super-admin");
        role(2, "admin");
        role(3, "editor");
        role(7, "Admin");
        user(SUPER, UserType.Staff, List.of(1L));
        user(ADMIN, UserType.Staff, List.of(2L), 1L);
        user(OTHER_ADMIN, UserType.Staff, List.of(7L), 1L);
        user(EDITOR, UserType.Staff, List.of(3L), 1L);
        user(EDITOR2, UserType.Staff, List.of(3L), 1L);
        user(WIDE, UserType.Staff, List.of(3L), 1L, 2L);
        user(VISITOR, UserType.Visitor, List.of());

        userRepository = mock(UserRepository.class);
        when(userRepository.findById(anyInt())).thenAnswer(inv -> Optional.ofNullable(users.get(((Integer) inv.getArgument(0)).longValue())));
        when(userRepository.findRoleIdsByUserId(anyLong())).thenAnswer(inv -> userRoles.getOrDefault((Long) inv.getArgument(0), List.of()));
        RoleRepository roleRepository = mock(RoleRepository.class);
        when(roleRepository.findAllById(any())).thenAnswer(inv -> {
            List<Role> out = new ArrayList<>();
            for (Object id : (Iterable<Object>) inv.getArgument(0)) if (roles.containsKey((Long) id)) out.add(roles.get((Long) id));
            return out;
        });
        SiteAccessGuard guard = mock(SiteAccessGuard.class);
        // The signed-in non-super users manage site 1 only.
        when(guard.canAccessSite(any())).thenAnswer(inv -> "1".equals(String.valueOf((Object) inv.getArgument(0))));
        ObjectProvider<SiteAccessGuard> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(guard);
        rules = new StaffRules(userOps, userRepository, roleRepository, provider);
    }

    private void signedInAs(long id) {
        when(userOps.getUserId()).thenReturn(id);
    }

    @Test
    void anAdminManagesStaffOnTheirSitesButNoAdmin() {
        signedInAs(ADMIN);
        assertThat(rules.userDeleteDenied(EDITOR)).isNull();
        assertThat(rules.userDeleteDenied(WIDE)).contains("sites you do not manage");
        assertThat(rules.userDeleteDenied(OTHER_ADMIN)).isEqualTo("Only a super admin can manage an admin.");
        assertThat(rules.userDeleteDenied(SUPER)).isEqualTo("Only a super admin can manage an admin.");
        assertThat(rules.userDeleteDenied(ADMIN)).isEqualTo("You cannot delete your own account.");
        assertThat(rules.userSaveDenied(EDITOR, List.of(2L), null, null)).isEqualTo("Only a super admin can give admin roles.");
        assertThat(rules.userSaveDenied(EDITOR, List.of(7L), null, null)).isEqualTo("Only a super admin can give admin roles.");
        assertThat(rules.userSaveDenied(null, List.of(3L), List.of(1L), "Staff")).isNull();
        assertThat(rules.userSaveDenied(null, List.of(3L), List.of(2L), "Staff")).isEqualTo("You can only give sites you manage.");
        assertThat(rules.modulePermissionsDenied(EDITOR)).isNull();
        assertThat(rules.modulePermissionsDenied(ADMIN)).isEqualTo("You cannot change your own permissions.");
    }

    @Test
    void nobodyChangesTheirOwnRolesSitesOrType() {
        signedInAs(ADMIN);
        assertThat(rules.userSaveDenied(ADMIN, null, null, "Staff")).isNull();
        assertThat(rules.userSaveDenied(ADMIN, List.of(1L), null, null)).contains("your own");
        assertThat(rules.userSaveDenied(ADMIN, null, null, "Visitor")).contains("your own");
    }

    @Test
    void aSuperAdminChangesTheirOwnAccountButTheLastOneKeepsSuperAdmin() {
        signedInAs(SUPER);
        when(userRepository.countOtherSuperAdmins(SUPER)).thenReturn(0L);
        // Own sites, roles that keep super admin, own permissions: allowed.
        assertThat(rules.userSaveDenied(SUPER, List.of(1L, 3L), List.of(1L, 2L), "Staff")).isNull();
        assertThat(rules.userSaveDenied(SUPER, null, List.of(2L), null)).isNull();
        assertThat(rules.modulePermissionsDenied(SUPER)).isNull();
        // The last super admin can't drop the super admin role or become a visitor.
        assertThat(rules.userSaveDenied(SUPER, List.of(3L), null, null)).startsWith("You are the only super admin");
        assertThat(rules.userSaveDenied(SUPER, List.of(), null, null)).startsWith("You are the only super admin");
        assertThat(rules.userSaveDenied(SUPER, null, null, "Visitor")).startsWith("You are the only super admin");
        // With another super admin around, they can.
        when(userRepository.countOtherSuperAdmins(SUPER)).thenReturn(1L);
        assertThat(rules.userSaveDenied(SUPER, List.of(3L), null, "Visitor")).isNull();
        // Still nobody deletes their own account.
        assertThat(rules.userDeleteDenied(SUPER)).isEqualTo("You cannot delete your own account.");
    }

    @Test
    void anEditorManagesOnlyVisitors() {
        signedInAs(EDITOR);
        assertThat(rules.userDeleteDenied(EDITOR2)).isEqualTo("You can only manage people ranked below you.");
        assertThat(rules.userDeleteDenied(VISITOR)).isNull();
        assertThat(rules.userSaveDenied(null, List.of(3L), null, "Staff")).isEqualTo("You can only give roles ranked below your own.");
        assertThat(rules.userSaveDenied(VISITOR, null, null, "Staff")).isEqualTo("You can only manage people ranked below you.");
        assertThat(rules.roleSaveDenied(roles.get(3L), "editor")).isEqualTo("You can only change roles ranked below your own.");
        assertThat(rules.roleDeleteDenied(roles.get(3L))).isEqualTo("You can only delete roles ranked below your own.");
    }

    @Test
    void rolesFollowTheSameRanks() {
        signedInAs(ADMIN);
        assertThat(rules.roleSaveDenied(null, "super-admin")).startsWith("Only a super admin");
        assertThat(rules.roleSaveDenied(roles.get(3L), " Admin ")).startsWith("Only a super admin");
        assertThat(rules.roleSaveDenied(roles.get(2L), "admin")).isEqualTo("Only a super admin can edit an admin role.");
        assertThat(rules.roleSaveDenied(roles.get(7L), "Admin")).isEqualTo("Only a super admin can edit an admin role.");
        assertThat(rules.roleSaveDenied(roles.get(3L), "writer")).isNull();
        assertThat(rules.roleSaveDenied(null, "writer")).isNull();
        assertThat(rules.roleDeleteDenied(roles.get(2L))).isEqualTo("Only a super admin can delete an admin role.");
        assertThat(rules.roleDeleteDenied(roles.get(3L))).isNull();
    }

    @Test
    void aSuperAdminDoesAllButDeleteThemselvesOrTheSuperAdminRole() {
        signedInAs(SUPER);
        assertThat(rules.userDeleteDenied(ADMIN)).isNull();
        assertThat(rules.userDeleteDenied(SUPER)).isEqualTo("You cannot delete your own account.");
        assertThat(rules.userSaveDenied(ADMIN, List.of(1L), List.of(2L), null)).isNull();
        assertThat(rules.roleSaveDenied(roles.get(2L), "admin")).isNull();
        assertThat(rules.roleSaveDenied(roles.get(1L), "super-admin")).isNull();
        assertThat(rules.roleSaveDenied(roles.get(1L), "boss")).isEqualTo("The super admin role cannot be renamed.");
        assertThat(rules.roleDeleteDenied(roles.get(1L))).isEqualTo("The super admin role cannot be deleted.");
        assertThat(rules.roleDeleteDenied(roles.get(2L))).isNull();
    }
}
