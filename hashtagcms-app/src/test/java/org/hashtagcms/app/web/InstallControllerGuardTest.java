package org.hashtagcms.app.web;

import jakarta.servlet.http.Cookie;
import org.hashtagcms.app.install.InstallClaim;
import org.hashtagcms.core.repo.jparepos.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * Every state-changing installer endpoint is closed once an admin exists (PHP EnsureNotInstalled), and before that
 * only the browser that opened the installer first may use it (PHP EnsureInstallClaim).
 */
class InstallControllerGuardTest {

    private static DataSource dataSourceWithStaffCount(long n) throws Exception {
        DataSource ds = mock(DataSource.class);
        Connection c = mock(Connection.class);
        PreparedStatement ps = mock(PreparedStatement.class);
        ResultSet rs = mock(ResultSet.class);
        when(ds.getConnection()).thenReturn(c);
        when(c.prepareStatement(anyString())).thenReturn(ps);
        when(ps.executeQuery()).thenReturn(rs);
        when(rs.next()).thenReturn(true);
        when(rs.getLong(1)).thenReturn(n);
        return ds;
    }

    private static InstallController controller(DataSource ds) {
        return new InstallController(ds, new ObjectMapper(), mock(UserRepository.class));
    }

    private static InstallController controller(DataSource ds, Path claimFile) {
        InstallController c = controller(ds);
        c.useClaim(new InstallClaim(claimFile, Duration.ofMinutes(30), Clock.systemUTC()));
        return c;
    }

    private static MockHttpServletRequest withClaim(String token) {
        MockHttpServletRequest r = new MockHttpServletRequest();
        if (token != null) r.setCookies(new Cookie(InstallClaim.COOKIE, token));
        return r;
    }

    @Test
    void installedSiteRejectsMigrateSeedRunAndSave() throws Exception {
        InstallController c = controller(dataSourceWithStaffCount(1));
        assertThatThrownBy(() -> c.runMigrate(null)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("already installed");
        assertThatThrownBy(() -> c.runSeed(true, null)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> c.runInstall(false, null)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> c.save(null, Map.of("user_email", "admin@example.com", "user_password", "secret123")))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void installedSiteRejectsEvenTheClaimOwner(@TempDir Path dir) throws Exception {
        InstallController c = controller(dataSourceWithStaffCount(1), dir.resolve("claim"));
        String token = c.claim().take().orElseThrow();
        assertThatThrownBy(() -> c.runMigrate(withClaim(token))).hasMessageContaining("already installed");
    }

    @Test
    void onlyTheBrowserThatOpenedTheInstallerFirstMayRunIt(@TempDir Path dir) throws Exception {
        InstallController c = controller(dataSourceWithStaffCount(0), dir.resolve("claim"));
        String first = c.claim().take().orElseThrow();
        assertThat(c.claim().take()).isEmpty();

        assertThatThrownBy(() -> c.runMigrate(withClaim(null))).hasMessageContaining("in progress");
        assertThatThrownBy(() -> c.runInstall(false, withClaim("someone-else"))).hasMessageContaining("in progress");
        assertThatThrownBy(() -> c.runSeed(false, withClaim(null))).hasMessageContaining("in progress");
        assertThatThrownBy(() -> c.save(withClaim(null), Map.of("user_email", "admin@example.com", "user_password", "secret123")))
                .hasMessageContaining("in progress");
        // The owner gets past the guard (the save itself then checks its input).
        assertThat(c.save(withClaim(first), Map.of("user_email", "not-an-email", "user_password", "x"))
                .getStatusCode().value()).isEqualTo(400);
    }

    @Test
    void unreachableDatabaseFailsClosed() throws Exception {
        DataSource ds = mock(DataSource.class);
        when(ds.getConnection()).thenThrow(new SQLException("connection refused"));
        InstallController c = controller(ds);
        assertThatThrownBy(() -> c.runMigrate(null)).isInstanceOf(ResponseStatusException.class);
        assertThat(c.status().getBody()).asString().contains("installed=true").contains("connected=false");
    }
}
