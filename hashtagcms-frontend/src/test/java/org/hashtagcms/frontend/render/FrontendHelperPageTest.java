package org.hashtagcms.frontend.render;

import org.hashtagcms.api.dto.*;
import org.hashtagcms.core.model.Lang;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** PHP helper functions that need the page: site props, config data, shared data, language URL; plus dates and CDN assets. */
class FrontendHelperPageTest {

    private static FrontendHelper helper() {
        FrontendHelper h = new FrontendHelper();
        ReflectionTestUtils.setField(h, "contextPath", "/app");
        ReflectionTestUtils.setField(h, "themeAssets", "assets/fe/modern");
        return h;
    }

    private static MetaData meta() {
        SiteData site = new SiteData();
        site.setId(1L);
        site.setContext("htcms");
        PlatformData platform = new PlatformData();
        platform.setId(2L);
        platform.setName("Web");
        platform.setLinkRewrite("web");
        return MetaData.builder()
                .site(site)
                .platform(platform)
                .lang(LangData.builder().id(1L).name("English").isoCode("en").build())
                .category(CategoryData.builder().id(5L).name("Blog").linkRewrite("blog").build())
                .page(PageInfo.builder().id(9L).linkRewrite("hello").name("Hello").build())
                .props(List.of(KeyValuePair.builder().name("theme_color").value("blue").build()))
                .build();
    }

    @Test
    void relativeDatesLikeCarbonFromNow() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 5, 12, 0, 0);
        assertThat(FrontendHelper.fromNow(now.minusSeconds(30), now)).isEqualTo("30 seconds ago");
        assertThat(FrontendHelper.fromNow(now.minusMinutes(1), now)).isEqualTo("1 minute ago");
        assertThat(FrontendHelper.fromNow(now.minusHours(5), now)).isEqualTo("5 hours ago");
        assertThat(FrontendHelper.fromNow(now.minusDays(2).minusHours(3), now)).isEqualTo("2 days ago");
        assertThat(FrontendHelper.fromNow(now.minusDays(15), now)).isEqualTo("2 weeks ago");
        assertThat(FrontendHelper.fromNow(now.minusMonths(3), now)).isEqualTo("3 months ago");
        assertThat(FrontendHelper.fromNow(now.minusYears(2).minusDays(10), now)).isEqualTo("2 years ago");
        assertThat(FrontendHelper.fromNow(now.plusDays(3), now)).isEqualTo("3 days from now");
        assertThat(FrontendHelper.fromNow("2026-12-05 11:00:00", now)).isEqualTo("1 hour ago");
        assertThat(FrontendHelper.fromNow("2026-12-01", now)).isEqualTo("4 days ago");
        assertThat(FrontendHelper.fromNow(java.sql.Timestamp.valueOf(now.minusMinutes(10)), now)).isEqualTo("10 minutes ago");
        assertThat(FrontendHelper.fromNow(null, now)).isEmpty();
        assertThat(FrontendHelper.fromNow("not a date", now)).isEqualTo("not a date");
    }

    @Test
    void assetsComeFromTheCdnForTheHostOrTheDefaultOne() {
        FrontendHelper h = helper();
        assertThat(h.css("app.css")).isEqualTo("/app/assets/fe/modern/css/app.css");
        h.setAssetsBaseUrl("https://cdn.example.com/");
        h.setAssetsBaseUrlByDomain("www.b.com=https://cdn-b.example.com, bad");
        assertThat(h.css("app.css")).isEqualTo("https://cdn.example.com/assets/fe/modern/css/app.css");
        assertThat(h.withHost("WWW.B.COM").js("app.js")).isEqualTo("https://cdn-b.example.com/assets/fe/modern/js/app.js");
        assertThat(h.withHost("www.c.com").resource("img/x.png")).isEqualTo("https://cdn.example.com/assets/fe/modern/img/x.png");
        assertThat(h.resource("")).isEmpty();
    }

    @Test
    void languageUrlKeepsPlatformAndCategory() {
        FrontendHelper h = helper().withPage(new PageState(meta(), null, List.of()));
        assertThat(h.languageUrl("hi")).isEqualTo("/app/hi/web/blog");
        assertThat(h.languageUrl("hi", "/")).isEqualTo("/app/hi/web");
        assertThat(h.languageUrl("hi", "about/us")).isEqualTo("/app/hi/web/about/us");
    }

    @Test
    void sitePropsHavePhpKeys() {
        Map<String, Object> p = helper().withPage(new PageState(meta(), null, List.of())).siteProps();
        assertThat(p).containsEntry("siteId", 1L).containsEntry("siteContext", "htcms").containsEntry("language", "English")
                .containsEntry("categoryId", 5L).containsEntry("categoryLinkRewrite", "blog").containsEntry("pageId", 9L)
                .containsEntry("pageLinkRewrite", "hello").containsEntry("platformName", "Web")
                .containsEntry("props", Map.of("theme_color", "blue"));
        assertThat(helper().siteProps()).containsEntry("pageId", -1L).containsEntry("pageName", "");
    }

    @Test
    void configDataByPhpKey() {
        Lang en = new Lang();
        en.setIsoCode("en");
        ConfigData config = ConfigData.builder().lang(List.of(en)).build();
        FrontendHelper h = helper().withPage(new PageState(meta(), config, List.of()));
        assertThat(h.configData("langs")).isEqualTo(List.of(en));
        assertThat(h.configData("nope")).isNull();
        assertThat(h.configData()).isSameAs(config);
        assertThat(helper().configData("langs")).isNull();
    }

    @Test
    void sharedDataOnlyFromSharedModulesWithData() {
        ModuleData shared = new ModuleData();
        shared.setAlias("MODULE_STORY");
        shared.setShared((byte) 1);
        shared.setData(List.of(Map.of("id", 1)));
        ModuleData notShared = new ModuleData();
        notShared.setAlias("MODULE_OTHER");
        notShared.setData(List.of(Map.of("id", 2)));
        ModuleData empty = new ModuleData();
        empty.setAlias("MODULE_EMPTY");
        empty.setShared((byte) 1);
        empty.setData(List.of());
        FrontendHelper h = helper().withPage(new PageState(meta(), null, List.of(shared, notShared, empty)));
        assertThat(h.sharedData("MODULE_STORY")).isEqualTo(List.of(Map.of("id", 1)));
        assertThat(h.sharedData("MODULE_OTHER")).isNull();
        assertThat(h.sharedData("MODULE_EMPTY")).isNull();
        assertThat(helper().sharedData("MODULE_STORY")).isNull();
    }
}
