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
        assertThatThrownBy(() -> c.runMigrate(null, null)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("already installed");
        assertThatThrownBy(() -> c.runSeed(true, null, null, null)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> c.runInstall(false, null, null)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> c.save(null, java.util.Map.of("user_email", "admin@example.com", "user_password", "secret123")))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void installedSiteRejectsEvenTheRightCode() throws Exception {
        InstallController c = controller(dataSourceWithStaffCount(1));
        c.setConfiguredCode("ABCD-EFGH-JKLM");
        assertThatThrownBy(() -> c.runMigrate("ABCD-EFGH-JKLM", null)).hasMessageContaining("already installed");
    }

    @Test
    void notInstalledSiteStillNeedsTheInstallCode() throws Exception {
        InstallController c = controller(dataSourceWithStaffCount(0));
        c.setConfiguredCode("ABCD-EFGH-JKLM");
        assertThatThrownBy(() -> c.runMigrate(null, null)).hasMessageContaining("install code");
        assertThatThrownBy(() -> c.runInstall(false, "WRONG-CODE", null)).hasMessageContaining("install code");
        assertThatThrownBy(() -> c.save(null, java.util.Map.of("user_email", "admin@example.com", "user_password", "secret123")))
                .hasMessageContaining("install code");
        assertThat(c.verify(null, "abcd efgh jklm").getStatusCode().value()).isEqualTo(200);
        assertThat(c.verify("ABCDEFGHJKLM", null).getStatusCode().value()).isEqualTo(200);
    }

    @Test
    void generatedCodesAreRandomAndReadable() {
        String a = InstallController.generateCode();
        assertThat(a).matches("[A-Z2-9]{4}-[A-Z2-9]{4}-[A-Z2-9]{4}");
        assertThat(a).isNotEqualTo(InstallController.generateCode());
    }

    @Test
    void unreachableDatabaseFailsClosed() throws Exception {
        DataSource ds = mock(DataSource.class);
        when(ds.getConnection()).thenThrow(new SQLException("connection refused"));
        InstallController c = controller(ds);
        assertThatThrownBy(() -> c.runMigrate(null, null)).isInstanceOf(ResponseStatusException.class);
        assertThat(c.status().getBody()).asString().contains("installed=true").contains("connected=false");
    }
}
