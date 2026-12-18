package org.hashtagcms.frontend.render;

import org.hashtagcms.api.dto.ContentResponse;
import org.hashtagcms.api.dto.HookDataWithModule;
import org.hashtagcms.api.dto.MetaData;
import org.hashtagcms.api.dto.ModuleData;
import org.hashtagcms.api.dto.ThemeData;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link PageRenderer#renderModules}: the API's format=html, the modules as the page shows them and nothing else. */
class PageRendererModulesTest {

    private PageRenderer renderer() {
        FrontendHelper helper = new FrontendHelper();
        ReflectionTestUtils.setField(helper, "contextPath", "");
        ReflectionTestUtils.setField(helper, "themeAssets", "assets/fe/modern");
        PageRenderer r = new PageRenderer(null, helper);
        ReflectionTestUtils.setField(r, "contextPath", "");
        return r;
    }

    private static ModuleData staticModule(String alias, String html) {
        return ModuleData.builder().alias(alias).dataType("Static").data(html).build();
    }

    private static ContentResponse page(List<ModuleData> modules) {
        ThemeData theme = new ThemeData();
        theme.setDirectory("classic");
        theme.setSkeleton("<main>%{cms.hook.HOOK_BODY}%</main>");
        theme.setHooks(List.of(HookDataWithModule.builder().alias("HOOK_BODY")
                .placeholder("%{cms.hook.HOOK_BODY}%").modules(modules).build()));
        return ContentResponse.builder().metaData(MetaData.builder().theme(theme).build()).build();
    }

    @Test
    void rendersTheModulesInOrderWithTheirAssetPathsAndNoLayout() {
        ModuleData a = staticModule("MODULE_A", "<img src=\"%{image_path}%/a.png\">");
        ModuleData b = staticModule("MODULE_B", "<p>B %{cms.module.MODULE_NOT_LOADED}%</p>");
        String html = renderer().renderModules(page(List.of(a, b)), List.of(a, b));

        assertEquals("<img src=\"/assets/fe/classic/img/a.png\"><p>B </p>", html);
    }

    @Test
    void theModuleHtmlIsWhatTheWholePageShows() {
        ModuleData a = staticModule("MODULE_A", "<section>%{css_path}%/x.css</section>");
        ContentResponse page = page(List.of(a));
        PageRenderer r = renderer();

        String fragment = r.renderModules(page, List.of(a));
        assertTrue(r.render(page).contains("<main>" + fragment + "</main>"), fragment);
    }

    @Test
    void noModulesOrNoThemeIsEmpty() {
        assertEquals("", renderer().renderModules(page(List.of()), List.of()));
        assertEquals("", renderer().renderModules(ContentResponse.builder().build(), List.of()));
        assertEquals("", renderer().renderModules(null, null));
    }
}
