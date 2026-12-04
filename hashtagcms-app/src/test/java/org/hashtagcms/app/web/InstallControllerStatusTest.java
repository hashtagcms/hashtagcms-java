package org.hashtagcms.app.web;

import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLSyntaxErrorException;
import java.sql.SQLTransientConnectionException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/** The installer only opens when no Staff account exists, and fails closed on errors. */
class InstallControllerStatusTest {

    private static Connection countReturning(long n) throws Exception {
        Connection c = mock(Connection.class);
        PreparedStatement ps = mock(PreparedStatement.class);
        ResultSet rs = mock(ResultSet.class);
        when(c.prepareStatement(anyString())).thenReturn(ps);
        when(ps.executeQuery()).thenReturn(rs);
        when(rs.next()).thenReturn(true);
        when(rs.getLong(1)).thenReturn(n);
        return c;
    }

    @Test
    void installedOnlyWhenAStaffUserExists() throws Exception {
        assertThat(InstallController.hasStaffUser(countReturning(0))).isFalse();
        assertThat(InstallController.hasStaffUser(countReturning(1))).isTrue();
    }

    @Test
    void missingUsersTableMeansNotInstalled() throws Exception {
        Connection c = mock(Connection.class);
        when(c.prepareStatement(anyString())).thenThrow(new SQLSyntaxErrorException("Table 'users' doesn't exist"));
        assertThat(InstallController.hasStaffUser(c)).isFalse();
    }

    @Test
    void otherErrorsFailClosed() throws Exception {
        Connection c = mock(Connection.class);
        when(c.prepareStatement(anyString())).thenThrow(new SQLTransientConnectionException("timeout"));
        assertThat(InstallController.hasStaffUser(c)).isTrue();
    }
}
