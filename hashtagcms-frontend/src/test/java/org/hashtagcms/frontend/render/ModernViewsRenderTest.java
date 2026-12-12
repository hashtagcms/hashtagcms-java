package org.hashtagcms.frontend.render;

import org.hashtagcms.api.dto.CategoryData;
import org.hashtagcms.api.dto.ModuleData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.util.*;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModernViewsRenderTest {

    private SpringTemplateEngine templateEngine;
    private FrontendHelper helper;

    @BeforeEach
    void setUp() {
        templateEngine = new SpringTemplateEngine();
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setCharacterEncoding("UTF-8");
        templateEngine.setTemplateResolver(resolver);

        helper = new FrontendHelper();
        ReflectionTestUtils.setField(helper, "contextPath", "/hashtag-cms");
        ReflectionTestUtils.setField(helper, "themeAssets", "assets/fe/modern");
    }

    private Context createContext(Object data) {
        Context ctx = new Context(Locale.ENGLISH);
        ctx.setVariable("data", data);
        ctx.setVariable("h", helper);
        ctx.setVariable("module", ModuleData.builder().alias("TEST_MODULE").build());
        return ctx;
    }

    @Test
    void rendersCategoryText() {
        Context ctx = createContext(null);
        CategoryData cat = CategoryData.builder()
                .name("Technology")
                .title("Tech News & Innovation")
                .content("<p>Welcome to our tech category.</p>")
                .build();
        ctx.setVariable("category", cat);

        String out = templateEngine.process("views/fe/modern/category-text", ctx);
        assertNotNull(out);
        assertTrue(out.contains("Technology"));
        assertTrue(out.contains("Tech News &amp; Innovation"));
        assertTrue(out.contains("<p>Welcome to our tech category.</p>"));
    }

    @Test
    void rendersInfo() {
        Context ctx = createContext(null);
        String out = templateEngine.process("views/fe/modern/info", ctx);
        assertNotNull(out);
        assertTrue(out.contains("Developer First"));
        assertTrue(out.contains("HYBRID ENGINE") || out.contains("hybrid_engine") || out.contains("Hybrid Engine"));
    }

    @Test
    void rendersSocial() {
        List<Map<String, Object>> list = List.of(
                Map.of("name", "github", "value", "https://github.com/hashtagcms"),
                Map.of("name", "twitter", "value", "https://twitter.com/hashtagcms")
        );
        Context ctx = createContext(list);
        String out = templateEngine.process("views/fe/modern/social", ctx);
        assertNotNull(out);
        assertTrue(out.contains("https://github.com/hashtagcms"));
        assertTrue(out.contains("social-github"));
    }

    @Test
    void rendersStoriesWithData() {
        List<Map<String, Object>> stories = List.of(
                Map.of("title", "First Story", "category_link_rewrite", "news", "link_rewrite", "first-story",
                        "description", "<p>Featured description</p>", "author", "John Doe", "created_at", "2026-09-01"),
                Map.of("title", "Second Story", "category_link_rewrite", "news", "link_rewrite", "second-story",
                        "description", "<p>Card description</p>", "author", "Jane Doe", "created_at", "2026-09-02")
        );
        Context ctx = createContext(stories);
        String out = templateEngine.process("views/fe/modern/stories", ctx);
        assertNotNull(out);
        assertTrue(out.contains("First Story"));
        assertTrue(out.contains("Second Story"));
        assertTrue(out.contains("news/first-story"));
    }

    @Test
    void rendersStoriesEmpty() {
        Context ctx = createContext(Collections.emptyList());
        String out = templateEngine.process("views/fe/modern/stories", ctx);
        assertNotNull(out);
        assertTrue(out.contains("No stories found"));
    }

    @Test
    void rendersBlogTeaser() {
        Context ctx = createContext(null);
        String out = templateEngine.process("views/fe/modern/blog", ctx);
        assertNotNull(out);
        assertTrue(out.contains("blog_post_1.jpg"));
    }

    @Test
    void rendersWhyChooseUs() {
        Context ctx = createContext(null);
        String out = templateEngine.process("views/fe/modern/why-choose-us", ctx);
        assertNotNull(out);
        assertTrue(out.contains("Innovation First") || out.contains("innovation_first"));
    }

    @Test
    void rendersCopyright() {
        Context ctx = createContext(null);
        String out = templateEngine.process("views/fe/modern/copyright", ctx);
        assertNotNull(out);
        assertTrue(out.contains("HashtagCMS"));
    }

    @Test
    void rendersAuthResetPassword() {
        Context ctx = createContext(null);
        ctx.setVariable("token", "sample-token-123");
        ctx.setVariable("email", "test@example.com");
        String out = templateEngine.process("views/fe/modern/auth/passwords/reset", ctx);
        assertNotNull(out);
        assertTrue(out.contains("sample-token-123"));
        assertTrue(out.contains("test@example.com"));
    }

    @Test
    void rendersAuthVerify() {
        Context ctx = createContext(null);
        String out = templateEngine.process("views/fe/modern/auth/verify", ctx);
        assertNotNull(out);
        assertTrue(out.contains("Verify"));
    }

    @Test
    void rendersLottie() {
        Context ctx = createContext(null);
        Map<String, Object> attrs = new java.util.HashMap<>();
        attrs.put("background", "transparent");
        attrs.put("speed", 1);
        attrs.put("mode", "normal");
        attrs.put("direction", 1);
        attrs.put("autoplay", true);
        attrs.put("loop", false);
        attrs.put("controls", false);
        attrs.put("hover", false);
        Map<String, Object> styles = Map.of("width", "100%", "height", "100%", "position", "fixed", "top", "0",
                "left", "0", "zIndex", 9999999);
        ctx.setVariable("festivals", List.of(
                Map.of("id", 1, "lottie", "anim.json", "lottieHideOnComplete", true, "lottieAttributes", attrs, "lottieStyles", styles),
                Map.of("id", 2, "lottie", "", "lottieAttributes", attrs, "lottieStyles", styles)));
        String out = templateEngine.process("views/fe/modern/_layout_/lottie", ctx);
        assertNotNull(out);
        // PHP lottie.blade.php: one player per festival with a lottie file; true flags are bare attributes
        assertTrue(out.contains("lottiePlayer_1"), out);
        assertTrue(!out.contains("lottiePlayer_2"), "a festival without a lottie file gets no player: " + out);
        assertTrue(out.contains("autoplay"), out);
        assertTrue(!out.contains(" loop"), out);
        assertTrue(out.contains("mode=\"normal\""), out);
        assertTrue(out.contains("z-index:9999999;"), out);
    }

    @Test
    void rendersServicesIndex() {
        Context ctx = createContext("<p>Service Content</p>");
        ctx.setVariable("withCss", true);
        ctx.setVariable("withJs", true);
        ctx.setVariable("siteProps", Map.of("siteId", 1));
        String out = templateEngine.process("views/fe/modern/_services_/index", ctx);
        assertNotNull(out);
        assertTrue(out.contains("<p>Service Content</p>"));
        assertTrue(out.contains("app.css"));
        assertTrue(out.contains("app.js"));
    }

    @Test
    void rendersLayoutIndex() {
        Context ctx = createContext(null);
        ctx.setVariable("title", "Page Title");
        ctx.setVariable("bodyContent", "<main>Hello World</main>");
        String out = templateEngine.process("views/fe/modern/_layout_/index", ctx);
        assertNotNull(out);
        assertTrue(out.contains("Page Title"));
        assertTrue(out.contains("<main>Hello World</main>"));
        assertTrue(out.contains("HashtagCMS"));        assertTrue(out.contains("dir=\"ltr\""));
    }

    @Test
    void layoutIsRightToLeftForAnRtlLanguage() {
        Context ctx = createContext(null);
        ctx.setVariable("dir", "rtl");
        ctx.setVariable("bodyContent", "<main>x</main>");
        assertTrue(templateEngine.process("views/fe/modern/_layout_/index", ctx).contains("dir=\"rtl\""));
    }
}

