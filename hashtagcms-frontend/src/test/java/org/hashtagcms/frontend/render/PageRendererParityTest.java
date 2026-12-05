package org.hashtagcms.frontend.render;

import org.hashtagcms.api.dto.ContentResponse;
import org.hashtagcms.api.dto.HookDataWithModule;
import org.hashtagcms.api.dto.LangData;
import org.hashtagcms.api.dto.MetaData;
import org.hashtagcms.api.dto.ModuleData;
import org.hashtagcms.api.dto.ThemeData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

/** Page rendering as in PHP LayoutManager: festivals, the flash box, skeleton modules and modules inside module views. */
class PageRendererParityTest {

    private PageRenderer renderer;
    private FrontendHelper helper;

    @BeforeEach
    void setUp() {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setCacheable(false);
        SpringTemplateEngine engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        helper = new FrontendHelper();
        ReflectionTestUtils.setField(helper, "contextPath", "");
        ReflectionTestUtils.setField(helper, "themeAssets", "assets/fe/plaintheme");
        renderer = new PageRenderer(engine, helper);
        ReflectionTestUtils.setField(renderer, "contextPath", "");
    }

    private static ModuleData module(String alias, String view, Object data) {
        return ModuleData.builder().alias(alias).viewName(view).dataType("Custom").data(data).position(1).build();
    }

    private static ContentResponse page(String skeleton, List<ModuleData> hookModules, List<ModuleData> skeletonModules) {
        ThemeData theme = new ThemeData();
        theme.setDirectory("plaintheme");
        theme.setSkeleton(skeleton);
        theme.setBodyClass("theme-body");
        theme.setHooks(List.of(HookDataWithModule.builder().placeholder("%{cms.hook.MAIN}%").modules(hookModules).build()));
        theme.setModules(skeletonModules);
        LangData lang = new LangData();
        lang.setIsoCode("en");
        return ContentResponse.builder().metaData(MetaData.builder().theme(theme).lang(lang).build()).build();
    }

    @Test
    void theFirstFestivalSetsTheBodyClassAndBackground() {
        Map<String, Object> diwali = new HashMap<>(Map.of("id", 3, "bodyCss", "diwali", "image", "festival/lamp.png"));
        Map<String, Object> other = new HashMap<>(Map.of("id", 4, "bodyCss", "other"));
        String html = renderer.render(page("<main>%{cms.hook.MAIN}%</main>", List.of(), null),
                Map.of(PageRenderer.FESTIVALS, List.of(diwali, other)));

        assertThat(html).contains("<body class=\"diwali theme-body\" style=\"background-image: url('"
                + helper.media("festival/lamp.png")
                + "');background-repeat: no-repeat;background-attachment: fixed;background-position: center;\">");
    }

    @Test
    void withoutFestivalsTheBodyKeepsTheThemeClassOnly() {
        String html = renderer.render(page("<main>%{cms.hook.MAIN}%</main>", List.of(), null), Map.of());
        assertThat(html).contains("<body class=\"theme-body\">");
    }

    @Test
    void theFlashBoxComesFirstAndTheErrorWins() {
        String empty = renderer.flashBanner(Map.of());
        assertThat(empty).isEqualTo("<div id='__hashtagcms__'></div>");

        String ok = renderer.flashBanner(Map.of(PageRenderer.CMS_MESSAGE, "Saved <b>"));
        assertThat(ok).startsWith("<div id='__hashtagcms__'><div class='alert alert-primary mb-0 appear'>Saved &lt;b&gt; <span")
                .contains("document.getElementById('__hashtagcms__').style.display='none'")
                .contains("<i class='fa fa-times'></i>");

        String error = renderer.flashBanner(Map.of(PageRenderer.CMS_MESSAGE, "Saved", PageRenderer.CMS_MESSAGE_ERROR, "Failed"));
        assertThat(error).contains("<div class='alert-danger alert mb-0 appear'>Failed ").doesNotContain("Saved");

        String typed = renderer.flashBanner(Map.of(PageRenderer.CMS_MESSAGE, Map.of("type", "my-box", "message", "Hi")));
        assertThat(typed).contains("<div class='my-box'>Hi ");

        String page = renderer.render(page("<main>%{cms.hook.MAIN}%</main>", List.of(), null),
                Map.of(PageRenderer.CMS_MESSAGE, "Welcome"));
        assertThat(page).contains("<div id='__hashtagcms__'><div class='alert alert-primary mb-0 appear'>Welcome ");
        assertThat(page.indexOf("__hashtagcms__")).isLessThan(page.indexOf("<main>"));
    }

    @Test
    void aModuleInTheSkeletonIsRendered() {
        String html = renderer.render(page("<main>%{cms.hook.MAIN}%</main><aside>%{cms.module.SIDE}%</aside>%{cms.module.GONE}%",
                List.of(), List.of(module("SIDE", "hello", "side"))), Map.of());
        assertThat(html).contains("<aside><p class=\"hello\">side</p>\n</aside>").doesNotContain("cms.module");
    }

    @Test
    void aModuleInsideAModuleViewIsLoadedAndRenderedOnce() {
        List<List<String>> asked = new ArrayList<>();
        Function<List<String>, List<ModuleData>> loader = aliases -> {
            asked.add(aliases);
            return List.of(module("INNER", "hello", "inner"));
        };
        String html = renderer.render(page("<main>%{cms.hook.MAIN}%</main>", List.of(module("OUTER", "outer", null)), null),
                Map.of(PageRenderer.MODULE_LOADER, loader));

        assertThat(html).contains("<div class=\"outer\">[<p class=\"hello\">inner</p>\n]</div>");
        assertThat(asked).containsExactly(List.of("INNER"));
    }

    @Test
    void aNestedModuleThatCannotBeLoadedRendersEmpty() {
        Function<List<String>, List<ModuleData>> failing = aliases -> {
            throw new IllegalStateException("no such module");
        };
        String html = renderer.render(page("<main>%{cms.hook.MAIN}%</main>", List.of(module("OUTER", "outer", null)), null),
                Map.of(PageRenderer.MODULE_LOADER, failing));
        assertThat(html).contains("<div class=\"outer\">[]</div>");

        String noLoader = renderer.render(page("<main>%{cms.hook.MAIN}%</main>", List.of(module("OUTER", "outer", null)), null), Map.of());
        assertThat(noLoader).contains("<div class=\"outer\">[]</div>");
    }
}
