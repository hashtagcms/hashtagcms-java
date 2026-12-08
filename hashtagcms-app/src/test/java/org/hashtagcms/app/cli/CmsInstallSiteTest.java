package org.hashtagcms.app.cli;

import org.hashtagcms.core.db.SqliteDataSource;
import org.hashtagcms.core.repo.jparepos.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.ObjectMapper;

import java.nio.file.Path;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/** PHP cms:install --admin-email also names the site and sets its domain and context, once. */
class CmsInstallSiteTest {

    @TempDir
    Path dir;

    private CmsInstallCommands commands(SqliteDataSource ds) {
        CmsInstallCommands c = new CmsInstallCommands(ds, new ObjectMapper(), mock(UserRepository.class));
        ReflectionTestUtils.setField(c, "bcryptRounds", 4);
        return c;
    }

    @Test
    void configuresTheSeededSiteOnce() {
        SqliteDataSource ds = new SqliteDataSource("jdbc:sqlite:" + dir.resolve("cms.db"));
        CmsInstallCommands c = commands(ds);
        c.install("en", false, false, null, null, "Admin", null, null, null, null);
        JdbcTemplate jdbc = new JdbcTemplate(ds);
        assertThat(jdbc.queryForObject("SELECT value FROM site_props WHERE site_id = 1 AND name = 'site_installed'", String.class))
                .isEqualTo("0");

        StringBuilder out = new StringBuilder();
        c.configureSite(out, "My Site", null, "https://www.example.com", null);
        Map<String, Object> site = jdbc.queryForMap("SELECT name, domain, context FROM sites WHERE id = 1");
        assertThat(site.get("name")).isEqualTo("My Site");
        assertThat(site.get("domain")).isEqualTo("https://www.example.com");
        assertThat((String) site.get("context")).hasSize(36).isNotEqualTo("4a1743d6-063e-4472-b746-e227f9ce8e8f");
        assertThat(jdbc.queryForObject("SELECT title FROM site_langs WHERE site_id = 1", String.class)).isEqualTo("My Site");
        assertThat(jdbc.queryForObject("SELECT value FROM site_props WHERE site_id = 1 AND name = 'site_installed'", String.class))
                .isEqualTo("1");

        StringBuilder again = new StringBuilder();
        c.configureSite(again, "Other", "Other", "https://other.example.com", "ctx");
        assertThat(again).contains("already configured");
        assertThat(jdbc.queryForObject("SELECT name FROM sites WHERE id = 1", String.class)).isEqualTo("My Site");
    }

    @Test
    void createsTheSiteInstalledRowWhenItIsMissing() {
        SqliteDataSource ds = new SqliteDataSource("jdbc:sqlite:" + dir.resolve("missing.db"));
        CmsInstallCommands c = commands(ds);
        c.install("en", false, false, null, null, "Admin", null, null, null, null);
        JdbcTemplate jdbc = new JdbcTemplate(ds);
        jdbc.update("DELETE FROM site_props WHERE name = 'site_installed'");

        c.configureSite(new StringBuilder(), "My Site", null, "https://www.example.com", null);

        assertThat(jdbc.queryForList("SELECT value FROM site_props WHERE site_id = 1 AND name = 'site_installed'", String.class))
                .containsExactly("1");
    }

    @Test
    void defaultDomainComesFromAppUrlElseThisServer() {
        CmsInstallCommands c = commands(new SqliteDataSource("jdbc:sqlite:" + dir.resolve("d.db")));
        ReflectionTestUtils.setField(c, "serverPort", 8082);
        assertThat(c.defaultDomain()).isEqualTo("http://localhost:8082");
        ReflectionTestUtils.setField(c, "appUrl", "https://cms.example.com:8443/hashtag-cms/");
        assertThat(c.defaultDomain()).isEqualTo("https://cms.example.com:8443");
    }
}
