package org.hashtagcms.admin.service;

import org.hashtagcms.core.model.CMSModules;
import org.hashtagcms.core.model.CMSPermission;
import org.hashtagcms.core.repo.jparepos.CMSModulesRepository;
import org.hashtagcms.core.repo.jparepos.CMSPermissionRepository;
import org.hashtagcms.core.repo.jparepos.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * The admin policy against PHP's {@code Viewer::checkPolicy} / {@code BaseCmsPolicy}, with the roles
 * of the seed ({@code PermissionRoleTableSeeder}): Editor and Contributor hold every right, Approver
 * read/approve/publish, ReadOnly read only.
 */
class PermissionServicePolicyTest {

    private static final Set<String> ALL = Set.of("read", "edit", "delete", "approve", "publish");
    private static final Set<String> APPROVER = Set.of("read", "approve", "publish");
    private static final Set<String> READ_ONLY_ROLE = Set.of("read");

    private final UserRepository users = mock(UserRepository.class);
    private final CMSModulesRepository modules = mock(CMSModulesRepository.class);
    private final CMSPermissionRepository grants = mock(CMSPermissionRepository.class);
    private final SiteAccessGuard guard = mock(SiteAccessGuard.class);
    private final PermissionService policy = new PermissionService();

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(policy, "userRepository", users);
        ReflectionTestUtils.setField(policy, "cmsModulesRepository", modules);
        ReflectionTestUtils.setField(policy, "cmsPermissionRepository", grants);
        ReflectionTestUtils.setField(policy, "siteAccessGuard", guard);
        CMSModules page = new CMSModules();
        page.setId(9L);
        when(modules.findByControllerName("page")).thenReturn(page);
        when(guard.isOwnerIfContributor(any())).thenReturn(true);
    }

    private void user(long id, Set<String> rights, Boolean readonlyGrant) {
        when(users.findRoleIdsByUserId(id)).thenReturn(List.of(3L));
        when(users.findRoleNamesByUserId(id)).thenReturn(List.of("editor"));
        when(users.getUserRightsByUserId(id)).thenReturn(rights);
        CMSPermission.CMSPermissionId key = new CMSPermission.CMSPermissionId();
        key.setUserId(id);
        key.setModuleId(9L);
        when(grants.findById(key)).thenReturn(readonlyGrant == null ? Optional.empty()
                : Optional.of(CMSPermission.builder().id(key).readonly(readonlyGrant).build()));
    }

    @Test
    void editorWithAWritableGrantCanDoEverything() {
        user(7L, ALL, false);
        for (String action : ALL) {
            assertThat(policy.can(7L, "page", action)).as(action).isTrue();
        }
    }

    @Test
    void readOnlyGrantStillDownloadsByDefault() {
        user(7L, Set.of("read", "download", "export"), true);
        assertThat(policy.can(7L, "page", "download")).isTrue();
        assertThat(policy.can(7L, "page", "export")).isFalse();
    }

    @Test
    void readOnlyActionsComeFromTheSettings() {
        org.hashtagcms.admin.config.AdminProperties props = new org.hashtagcms.admin.config.AdminProperties();
        props.getPermissions().setReadOnlyActions(List.of("read", "export"));
        ReflectionTestUtils.setField(policy, "adminProperties", props);
        user(7L, Set.of("read", "download", "export"), true);
        assertThat(policy.can(7L, "page", "export")).isTrue();
        assertThat(policy.can(7L, "page", "download")).isFalse();
    }

    @Test
    void downloadNeedsTheDownloadRight() {
        user(7L, Set.of("read"), false);
        assertThat(policy.can(7L, "page", "download")).isFalse();
    }

    @Test
    void readOnlyGrantAllowsReadOnly() {
        user(7L, ALL, true);
        assertThat(policy.can(7L, "page", "read")).isTrue();
        assertThat(policy.can(7L, "page", "edit")).isFalse();
        assertThat(policy.can(7L, "page", "delete")).isFalse();
        assertThat(policy.can(7L, "page", "publish")).isFalse();
        assertThat(policy.can(7L, "page", "approve")).isFalse();
        assertThat(policy.can(7L, "page", "export")).isFalse();
    }

    @Test
    void approverCanPublishButNotEditOrDelete() {
        user(7L, APPROVER, false);
        assertThat(policy.can(7L, "page", "publish")).isTrue();
        assertThat(policy.can(7L, "page", "approve")).isTrue();
        assertThat(policy.can(7L, "page", "edit")).isFalse();
        assertThat(policy.can(7L, "page", "delete")).isFalse();
    }

    @Test
    void readOnlyRoleCanOnlyRead() {
        user(7L, READ_ONLY_ROLE, false);
        assertThat(policy.can(7L, "page", "read")).isTrue();
        assertThat(policy.can(7L, "page", "edit")).isFalse();
        assertThat(policy.can(7L, "page", "delete")).isFalse();
    }

    @Test
    void readNeedsTheReadRight() {
        user(7L, Set.of("edit"), false);
        assertThat(policy.can(7L, "page", "read")).isFalse();
    }

    @Test
    void noGrantNoAccess() {
        user(7L, ALL, null);
        assertThat(policy.can(7L, "page", "read")).isFalse();
    }

    @Test
    void anyPermissionNameWorks() {
        user(7L, Set.of("read", "export"), false);
        assertThat(policy.can(7L, "page", "export")).isTrue();
    }

    @Test
    void contributorMustOwnTheRecord() {
        user(7L, ALL, false);
        Object theirs = new Object();
        Object someoneElses = new Object();
        when(guard.isOwnerIfContributor(theirs)).thenReturn(true);
        when(guard.isOwnerIfContributor(someoneElses)).thenReturn(false);
        assertThat(policy.can(7L, "page", "delete", theirs)).isTrue();
        assertThat(policy.can(7L, "page", "delete", someoneElses)).isFalse();
    }

    @Test
    void adminIsFoundByRoleNameToo() {
        when(users.findRoleIdsByUserId(5L)).thenReturn(List.of(12L));
        when(users.findRoleNamesByUserId(5L)).thenReturn(List.of("Admin"));
        assertThat(policy.can(5L, "page", "delete")).isTrue();
        verifyNoInteractions(grants);
    }

    @Test
    void modulePolicyDecidesForItsModule() {
        user(7L, ALL, false);
        policy.setModulePolicies(List.of(new ModulePolicy() {
            public String module() { return "page"; }
            public boolean allows(PolicyCheck check) {
                return !"delete".equals(check.action()) && check.standard();
            }
        }));
        assertThat(policy.can(7L, "page", "edit")).isTrue();
        assertThat(policy.can(7L, "page", "delete")).isFalse();
    }

    @Test
    void modulePolicyIsNotAskedForAdmins() {
        when(users.findRoleIdsByUserId(1L)).thenReturn(List.of(1L));
        policy.setModulePolicies(List.of(new ModulePolicy() {
            public String module() { return "page"; }
            public boolean allows(PolicyCheck check) { return false; }
        }));
        assertThat(policy.can(1L, "page", "delete")).isTrue();
    }
}
