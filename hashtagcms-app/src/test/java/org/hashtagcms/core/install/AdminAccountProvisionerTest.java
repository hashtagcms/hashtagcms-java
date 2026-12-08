package org.hashtagcms.core.install;

import org.hashtagcms.core.config.UserType;
import org.hashtagcms.core.model.User;
import org.hashtagcms.core.repo.jparepos.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AdminAccountProvisionerTest {

    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);

    @Test
    void createsStaffAdminWithGivenPasswordAndSuperAdminRole() {
        UserRepository repo = mock(UserRepository.class);
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(repo.getUserByEmail("boss@site.test")).thenReturn(Optional.empty());
        when(repo.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(42L);
            return u;
        });

        AdminAccountProvisioner.Result r = AdminAccountProvisioner.provision(repo, jdbc, encoder, " boss@site.test ", "s3cret-pass");

        assertThat(r.created()).isTrue();
        assertThat(r.generatedPassword()).isNull();
        verify(repo).save(argThat(u -> u.getUserType() == UserType.Staff
                && "boss@site.test".equals(u.getEmail())
                && encoder.matches("s3cret-pass", u.getPassword())));
        verify(jdbc).update(startsWith("INSERT INTO role_user"), eq(42L), eq(AdminAccountProvisioner.SUPER_ADMIN_ROLE_ID), eq(42L));
    }

    @Test
    void generatesRandomPasswordWhenNoneGiven() {
        UserRepository repo = mock(UserRepository.class);
        User existing = User.builder().email("a@b.test").userType(UserType.Visitor).password("old").build();
        existing.setId(7L);
        when(repo.getUserByEmail("a@b.test")).thenReturn(Optional.of(existing));
        when(repo.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        AdminAccountProvisioner.Result r = AdminAccountProvisioner.provision(repo, mock(JdbcTemplate.class), encoder, "a@b.test", "  ");

        assertThat(r.created()).isFalse();
        assertThat(r.generatedPassword()).hasSize(AdminAccountProvisioner.GENERATED_PASSWORD_LENGTH);
        assertThat(encoder.matches(r.generatedPassword(), existing.getPassword())).isTrue();
        assertThat(existing.getUserType()).isEqualTo(UserType.Staff);
        assertThat(AdminAccountProvisioner.generatePassword()).isNotEqualTo(AdminAccountProvisioner.generatePassword());
    }

    @Test
    void rejectsBlankEmail() {
        assertThatThrownBy(() -> AdminAccountProvisioner.provision(mock(UserRepository.class), mock(JdbcTemplate.class), encoder, " ", "x"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void seedDataShipsNoUserAccounts() throws Exception {
        var resolver = new PathMatchingResourcePatternResolver();
        for (String table : new String[]{"users", "role_user", "site_user", "cms_permissions"}) {
            assertThat(resolver.getResources("classpath*:db/seed/" + table + ".json"))
                    .as("db/seed/%s.json must not ship accounts or grants", table)
                    .isEmpty();
        }
    }
}
