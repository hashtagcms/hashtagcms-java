package org.hashtagcms.api.cache;

import org.hashtagcms.api.dto.LoadDataRequest;
import org.hashtagcms.api.service.LoadDataService;
import org.hashtagcms.api.service.SiteConfigService;
import org.hashtagcms.core.db.SqliteDataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** Startup cache warm-up: every site's home page in each of its languages and platforms, each for its own site. */
class CacheWarmupTest {

    @TempDir
    Path dir;

    @Test
    void warmsEveryActiveSiteLanguageAndPlatformWithItsOwnSite() throws Exception {
        JdbcTemplate jdbc = new JdbcTemplate(new SqliteDataSource("jdbc:sqlite:" + dir.resolve("cms.db")));
        jdbc.execute("CREATE TABLE sites (id INTEGER PRIMARY KEY, context TEXT, deleted_at TEXT)");
        jdbc.execute("CREATE TABLE langs (id INTEGER PRIMARY KEY, iso_code TEXT, deleted_at TEXT)");
        jdbc.execute("CREATE TABLE lang_site (lang_id INTEGER, site_id INTEGER)");
        jdbc.execute("CREATE TABLE platforms (id INTEGER PRIMARY KEY, link_rewrite TEXT, deleted_at TEXT)");
        jdbc.execute("CREATE TABLE platform_site (platform_id INTEGER, site_id INTEGER)");
        jdbc.update("INSERT INTO sites VALUES (1, 'htcms', NULL), (2, 'blog', NULL), (3, 'gone', '2026-01-01')");
        jdbc.update("INSERT INTO langs VALUES (1, 'en', NULL), (2, 'hi', NULL)");
        jdbc.update("INSERT INTO lang_site VALUES (1, 1), (2, 1), (1, 2), (1, 3)");
        jdbc.update("INSERT INTO platforms VALUES (1, 'web', NULL), (2, 'android', NULL)");
        jdbc.update("INSERT INTO platform_site VALUES (1, 1), (1, 2), (2, 2), (1, 3)");

        LoadDataService loadData = mock(LoadDataService.class);
        SiteConfigService siteConfig = mock(SiteConfigService.class);
        when(loadData.loadDataCached(argThat(r -> "blog".equals(r.getSite()) && "android".equals(r.getPlatform())),
                anyList(), anyMap(), anyBoolean())).thenThrow(new IllegalStateException("no home page"));
        CacheWarmup warmup = new CacheWarmup(jdbc, loadData, siteConfig);

        assertThat(warmup.targets()).containsExactly(
                new CacheWarmup.Target("htcms", "en", "web"),
                new CacheWarmup.Target("htcms", "hi", "web"),
                new CacheWarmup.Target("blog", "en", "web"),
                new CacheWarmup.Target("blog", "en", "android"));
        assertThat(warmup.warm()).isEqualTo(3); // one failure does not stop the rest

        ArgumentCaptor<LoadDataRequest> requests = ArgumentCaptor.forClass(LoadDataRequest.class);
        verify(siteConfig, times(4)).getSiteConfigCached(requests.capture(), eq(false));
        assertThat(requests.getAllValues()).allSatisfy(r -> assertThat(r.getCategory()).isEqualTo("/"))
                .extracting(r -> r.getSite() + "/" + r.getLang() + "/" + r.getPlatform())
                .containsExactly("htcms/en/web", "htcms/hi/web", "blog/en/web", "blog/en/android");
        verify(loadData, times(4)).loadDataCached(any(), anyList(), anyMap(), eq(false));
    }

    @Test
    void notInstalledYetWarmsNothing() {
        JdbcTemplate jdbc = new JdbcTemplate(new SqliteDataSource("jdbc:sqlite:" + dir.resolve("empty.db")));
        CacheWarmup warmup = new CacheWarmup(jdbc, mock(LoadDataService.class), mock(SiteConfigService.class));
        assertThat(warmup.warm()).isZero();
    }
}
