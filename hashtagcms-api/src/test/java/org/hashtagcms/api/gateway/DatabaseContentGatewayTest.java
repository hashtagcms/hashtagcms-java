package org.hashtagcms.api.gateway;

import org.hashtagcms.api.service.BlogLatestService;
import org.hashtagcms.core.model.Lang;
import org.hashtagcms.core.model.Site;
import org.hashtagcms.core.model.Theme;
import org.hashtagcms.core.repo.jparepos.LangRepository;
import org.hashtagcms.core.repo.jparepos.PlatformRepository;
import org.hashtagcms.core.repo.jparepos.SiteRepository;
import org.hashtagcms.core.repo.jparepos.ThemeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/** The database content gateway: site lookups carry the theme directory; a blank site is site 1; blogs via the API service. */
class DatabaseContentGatewayTest {

    private SiteRepository sites;
    private LangRepository langs;
    private BlogLatestService blogs;
    private DatabaseContentGateway gateway;

    @BeforeEach
    void setUp() {
        sites = mock(SiteRepository.class);
        ThemeRepository themes = mock(ThemeRepository.class);
        langs = mock(LangRepository.class);
        blogs = mock(BlogLatestService.class);
        Site acme = new Site();
        acme.setId(4L);
        acme.setContext("acme");
        acme.setThemeId(2L);
        Theme theme = new Theme();
        theme.setDirectory("modern");
        when(sites.findByContext("acme")).thenReturn(acme);
        when(sites.findByDomain("https://acme.test")).thenReturn(acme);
        when(themes.findThemeByIdCached(2L)).thenReturn(theme);
        Site first = new Site();
        first.setId(1L);
        first.setContext("default-ctx");
        when(sites.findById(1L)).thenReturn(Optional.of(first));
        gateway = new DatabaseContentGateway(sites, themes, langs, mock(PlatformRepository.class), blogs);
    }

    @Test
    void siteLookupsCarryTheThemeDirectory() {
        assertThat(gateway.siteByContext("acme")).contains(new SiteRef(4L, "acme", "modern"));
        assertThat(gateway.siteByDomain("https://acme.test")).contains(new SiteRef(4L, "acme", "modern"));
        assertThat(gateway.siteByContext("")).isEmpty();
        assertThat(gateway.siteByDomain("https://other.test")).isEmpty();
    }

    @Test
    void languagesAreCheckedByIsoCode() {
        when(langs.findByIsoCodeCached("hi")).thenReturn(new Lang());
        assertThat(gateway.isLanguage(null, "hi")).isTrue();
        assertThat(gateway.isLanguage(null, "zz")).isFalse();
        assertThat(gateway.isLanguage(null, " ")).isFalse();
    }

    @Test
    void blogsComeFromTheApiServiceAndABlankSiteIsSiteOne() {
        when(blogs.latest("default-ctx", "en", "web", null, 10, 1)).thenReturn(List.of());
        gateway.latestBlogs("", "en", "web", null, 10, 1);
        verify(blogs).latest("default-ctx", "en", "web", null, 10, 1);
        gateway.blogStory("acme", "en", "blog", "hello");
        verify(blogs).story("acme", "en", "blog", "hello");
    }
}
