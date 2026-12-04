package org.hashtagcms.app.web;

import org.hashtagcms.core.repo.jparepos.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/** Every state-changing installer endpoint is closed once an admin exists (PHP EnsureNotInstalled). */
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

    @Test
    void installedSiteRejectsMigrateSeedRunAndSave() throws Exception {
        InstallController c = controller(dataSourceWithStaffCount(1));
        assertThatThrownBy(c::runMigrate).isInstanceOf(ResponseStatusException.class).hasMessageContaining("already installed");
        assertThatThrownBy(() -> c.runSeed(true)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> c.runInstall(false)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> c.save("admin@example.com", "secret123")).isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void unreachableDatabaseFailsClosed() throws Exception {
        DataSource ds = mock(DataSource.class);
        when(ds.getConnection()).thenThrow(new SQLException("connection refused"));
        InstallController c = controller(ds);
        assertThatThrownBy(c::runMigrate).isInstanceOf(ResponseStatusException.class);
        assertThat(c.status().getBody()).asString().contains("installed=true").contains("connected=false");
    }
}
