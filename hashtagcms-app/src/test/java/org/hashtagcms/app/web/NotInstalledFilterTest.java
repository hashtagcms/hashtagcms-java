package org.hashtagcms.app.web;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLSyntaxErrorException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/** Before install, pages answer 503 "Site is not installed" with the installer link, as PHP does (QA audit v5). */
class NotInstalledFilterTest {

    private static DataSource notInstalled() throws Exception {
        DataSource ds = mock(DataSource.class);
        Connection c = mock(Connection.class);
        when(ds.getConnection()).thenReturn(c);
        when(c.prepareStatement(anyString())).thenThrow(new SQLSyntaxErrorException("Table 'users' doesn't exist"));
        return ds;
    }

    private static DataSource installed() throws Exception {
        DataSource ds = mock(DataSource.class);
        Connection c = mock(Connection.class);
        PreparedStatement ps = mock(PreparedStatement.class);
        ResultSet rs = mock(ResultSet.class);
        when(ds.getConnection()).thenReturn(c);
        when(c.prepareStatement(anyString())).thenReturn(ps);
        when(ps.executeQuery()).thenReturn(rs);
        when(rs.next()).thenReturn(true);
        when(rs.getLong(1)).thenReturn(1L);
        return ds;
    }

    private static MockHttpServletRequest get(String path) {
        MockHttpServletRequest r = new MockHttpServletRequest("GET", "/hashtag-cms" + path);
        r.setContextPath("/hashtag-cms");
        return r;
    }

    @Test
    void pagesAnswer503WithTheInstallerLink() throws Exception {
        NotInstalledFilter f = new NotInstalledFilter(notInstalled());
        FilterChain chain = mock(FilterChain.class);
        for (String path : new String[]{"/", "/admin", "/login", "/blog"}) {
            MockHttpServletResponse res = new MockHttpServletResponse();
            f.doFilter(get(path), res, chain);
            assertThat(res.getStatus()).as(path).isEqualTo(503);
            assertThat(res.getContentAsString()).contains("Site is not installed").contains("/hashtag-cms/install");
        }
        verify(chain, never()).doFilter(any(), any());
    }

    @Test
    void installerApiAndStaticFilesPassThrough() throws Exception {
        NotInstalledFilter f = new NotInstalledFilter(notInstalled());
        FilterChain chain = mock(FilterChain.class);
        for (String path : new String[]{"/install", "/install/status", "/api/hashtagcms/site-configs",
                "/assets/be/modern/js/app.js", "/favicon.ico", "/uploads/media/a.png", "/health"}) {
            MockHttpServletResponse res = new MockHttpServletResponse();
            f.doFilter(get(path), res, chain);
            assertThat(res.getStatus()).as(path).isEqualTo(200);
        }
        verify(chain, times(7)).doFilter(any(), any());
    }

    @Test
    void anInstalledSitePassesAndIsNotCheckedAgain() throws Exception {
        DataSource ds = installed();
        NotInstalledFilter f = new NotInstalledFilter(ds);
        FilterChain chain = mock(FilterChain.class);
        f.doFilter(get("/"), new MockHttpServletResponse(), chain);
        f.doFilter(get("/blog"), new MockHttpServletResponse(), chain);
        verify(chain, times(2)).doFilter(any(), any());
        verify(ds, times(1)).getConnection();
    }
}
