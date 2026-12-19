package org.hashtagcms.api.controller;

import org.hashtagcms.core.event.UserVisitEvent;
import org.hashtagcms.core.model.Contact;
import org.hashtagcms.core.model.Site;
import org.hashtagcms.core.model.Subscriber;
import org.hashtagcms.core.repo.jparepos.ContactRepository;
import org.hashtagcms.core.repo.jparepos.SiteRepository;
import org.hashtagcms.core.repo.jparepos.SubscriberRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ApiCommonControllerTest {

    private ContactRepository contactRepository;
    private SubscriberRepository subscriberRepository;
    private SiteRepository siteRepository;
    private ApplicationEventPublisher eventPublisher;
    private ApiCommonController controller;

    @BeforeEach
    void setUp() {
        contactRepository = mock(ContactRepository.class);
        subscriberRepository = mock(SubscriberRepository.class);
        siteRepository = mock(SiteRepository.class);
        eventPublisher = mock(ApplicationEventPublisher.class);
        controller = new ApiCommonController(contactRepository, subscriberRepository, siteRepository, eventPublisher);
    }

    private Site sampleSite() {
        Site s = new Site();
        s.setId(1L);
        s.setContext("hashtagcms");
        return s;
    }

    @Test
    void submitContactSuccess() {
        when(siteRepository.findByContext("hashtagcms")).thenReturn(sampleSite());
        ResponseEntity<?> r = controller.contact("Alice", "alice@example.com", "1234567890", "Hello!", null, "hashtagcms", null, null, null);
        assertThat(r.getStatusCode().value()).isEqualTo(200);
        verify(contactRepository).save(any(Contact.class));
    }

    @Test
    void submitContactMissingFieldsIs400() {
        ResponseEntity<?> r = controller.contact("", "", null, "", null, null, null, null, null);
        assertThat(r.getStatusCode().value()).isEqualTo(400);
        verify(contactRepository, never()).save(any());
    }

    @Test
    void subscribeNewEmailSuccess() {
        when(siteRepository.findByContext("hashtagcms")).thenReturn(sampleSite());
        when(subscriberRepository.countByEmailAndSiteIdAndDeletedAtIsNull("news@example.com", 1L)).thenReturn(0L);

        ResponseEntity<?> r = controller.subscribe("news@example.com", 1L, null, null, null, null);
        assertThat(r.getStatusCode().value()).isEqualTo(200);
        verify(subscriberRepository).save(any(Subscriber.class));
    }

    @Test
    void subscribeExistingEmailAnswersLikeANewOne() {
        when(siteRepository.findByContext("hashtagcms")).thenReturn(sampleSite());
        when(subscriberRepository.countByEmailAndSiteIdAndDeletedAtIsNull("news@example.com", 1L)).thenReturn(1L);

        ResponseEntity<?> r = controller.subscribe("news@example.com", 1L, null, null, null, null);
        assertThat(r.getStatusCode().value()).isEqualTo(200);
        @SuppressWarnings("unchecked")
        Map<String, Object> body = (Map<String, Object>) r.getBody();
        // The same answer as a new subscription, so nobody can tell which emails are on the list.
        assertThat(body.get("message")).isEqualTo("Thank you.");
        verify(subscriberRepository, never()).save(any());
    }

    @Test
    void publishAnalyticsDispatchesEvents() {
        ResponseEntity<?> r = controller.publishAnalytics("10", "20", null);
        assertThat(r.getStatusCode().value()).isEqualTo(200);
        verify(eventPublisher, times(2)).publishEvent(any(UserVisitEvent.class));
    }

    @Test
    void healthCheckReturnsOkay() {
        ResponseEntity<Map<String, Object>> r = controller.healthCheck();
        assertThat(r.getStatusCode().value()).isEqualTo(200);
        assertThat(r.getBody()).containsEntry("result", "okay");
    }

    @Test
    void loadModuleAndHookNeedAName() throws Exception {
        ResponseEntity<?> mod = controller.loadModule(null, null, null, null, null, null, null);
        assertThat(mod.getStatusCode().value()).isEqualTo(400);
        assertThat(((Map<?, ?>) mod.getBody()).get("message")).isEqualTo("Module alias is missing");

        ResponseEntity<?> hook = controller.loadHook(null, null, " ", null, null, null, null);
        assertThat(hook.getStatusCode().value()).isEqualTo(400);
        assertThat(((Map<?, ?>) hook.getBody()).get("message")).isEqualTo("Hook alias is missing");
    }

    /** A page with one hook (two modules, out of position order) and one module placed straight in the skeleton. */
    private org.hashtagcms.api.dto.ContentResponse page() {
        org.hashtagcms.api.dto.ModuleData header = org.hashtagcms.api.dto.ModuleData.builder().alias("MODULE_HEADER").position(1).build();
        org.hashtagcms.api.dto.ModuleData second = org.hashtagcms.api.dto.ModuleData.builder().alias("MODULE_SECOND").position(2).build();
        org.hashtagcms.api.dto.ModuleData first = org.hashtagcms.api.dto.ModuleData.builder().alias("MODULE_FIRST").position(1).build();
        org.hashtagcms.api.dto.HookDataWithModule hook = org.hashtagcms.api.dto.HookDataWithModule.builder()
                .alias("HOOK_BODY").modules(List.of(second, first)).build();
        org.hashtagcms.api.dto.ThemeData theme = org.hashtagcms.api.dto.ThemeData.builder()
                .modules(List.of(header)).hooks(List.of(hook)).build();
        org.hashtagcms.api.dto.ContentResponse page = new org.hashtagcms.api.dto.ContentResponse();
        page.setMetaData(org.hashtagcms.api.dto.MetaData.builder().theme(theme).build());
        return page;
    }

    /** The controller wired to a load-data that answers {@link #page()}, and to {@code renderer} (null: no frontend). */
    private void wirePage(org.hashtagcms.api.spi.ModuleHtmlRenderer renderer) throws Exception {
        LoadDataController loadData = mock(LoadDataController.class);
        when(loadData.loadDataMobile(any(), any(), any())).thenReturn(ResponseEntity.ok(page()));
        org.springframework.test.util.ReflectionTestUtils.setField(controller, "loadDataController", loadData);
        org.springframework.test.util.ReflectionTestUtils.setField(controller, "objectMapper", tools.jackson.databind.json.JsonMapper.builder().build());
        org.springframework.test.util.ReflectionTestUtils.setField(controller, "moduleHtmlRenderer", renderer);
    }

    /** A renderer that prints each module's alias, so the test sees which modules it got and in which order. */
    private static final org.hashtagcms.api.spi.ModuleHtmlRenderer ALIASES = (page, modules) ->
            modules.stream().map(m -> "<div>" + m.getAlias() + "</div>").reduce("", String::concat);

    @Test
    @SuppressWarnings("unchecked")
    void loadModuleAndHookAreJsonOnlyWithoutFormatHtml() throws Exception {
        wirePage(ALIASES);
        for (String format : new String[]{null, "json", ""}) {
            Map<String, Object> mod = (Map<String, Object>) controller.loadModule(null, null, "MODULE_HEADER", format, null, null, null).getBody();
            assertThat(mod).containsOnlyKeys("module");
            Map<String, Object> hook = (Map<String, Object>) controller.loadHook(null, null, "HOOK_BODY", format, null, null, null).getBody();
            assertThat(hook).containsOnlyKeys("hook");
        }
    }

    @Test
    void formatHtmlAnswersTheRenderedModuleOrHookAloneAsHtml() throws Exception {
        wirePage(ALIASES);
        ResponseEntity<?> mod = controller.loadModule(null, null, "MODULE_FIRST", "html", null, null, null);
        assertThat(mod.getStatusCode().value()).isEqualTo(200);
        assertThat(mod.getHeaders().getContentType().toString()).startsWith("text/html");
        assertThat(mod.getBody()).isEqualTo("<div>MODULE_FIRST</div>");

        // A hook renders its modules in position order, as the website does; format is not case sensitive.
        ResponseEntity<?> hook = controller.loadHook(null, null, "HOOK_BODY", "HTML", null, null, null);
        assertThat(hook.getHeaders().getContentType().toString()).startsWith("text/html");
        assertThat(hook.getBody()).isEqualTo("<div>MODULE_FIRST</div><div>MODULE_SECOND</div>");
    }

    @Test
    @SuppressWarnings("unchecked")
    void onlyThePublicModuleAndHookFieldsAreAnswered() throws Exception {
        wirePage(ALIASES);
        Map<String, Object> mod = (Map<String, Object>) ((Map<String, Object>) controller
                .loadModule(null, null, "MODULE_FIRST", null, null, null, null).getBody()).get("module");
        assertThat(mod).containsOnlyKeys("id", "name", "alias", "viewName", "dataType", "data", "moduleProps");
        assertThat(mod.get("alias")).isEqualTo("MODULE_FIRST");

        Map<String, Object> hook = (Map<String, Object>) ((Map<String, Object>) controller
                .loadHook(null, null, "HOOK_BODY", null, null, null, null).getBody()).get("hook");
        assertThat(hook).containsOnlyKeys("id", "name", "alias", "direction", "modules");
        for (Object m : (List<Object>) hook.get("modules")) {
            assertThat((Map<String, Object>) m).containsOnlyKeys("id", "name", "alias", "viewName", "dataType", "data", "moduleProps");
        }
    }

    @Test
    void withCssAndWithJsWrapTheHtmlInTheThemeAndCategoryAssets() {
        Map<String, Object> meta = Map.of(
                "theme", Map.of("headerContent", "<meta name=\"x\"><link rel=\"stylesheet\" href=\"/theme.css\"><style>.t{}</style>",
                        "footerContent", "<script src=\"/theme.js\"></script>"),
                "category", Map.of("headerContent", "<link rel=\"stylesheet\" href=\"/category.css\">",
                        "footerContent", "<script>var c = 1;</script>"));
        assertThat(ApiCommonController.withAssets(meta, "<div>M</div>", "true", "true")).isEqualTo(
                "<link rel=\"stylesheet\" href=\"/theme.css\">\n<style>.t{}</style>\n<link rel=\"stylesheet\" href=\"/category.css\">\n"
                        + "<div>M</div>\n<script src=\"/theme.js\"></script>\n<script>var c = 1;</script>");
        assertThat(ApiCommonController.withAssets(meta, "<div>M</div>", "", null)).startsWith("<link").doesNotContain("<script");
        assertThat(ApiCommonController.withAssets(meta, "<div>M</div>", "false", "0")).isEqualTo("<div>M</div>");
        assertThat(ApiCommonController.withAssets(meta, "<div>M</div>", null, null)).isEqualTo("<div>M</div>");
    }

    @Test
    void withCssAndWithJsAddCssAndJsNodesToTheJson() {
        Map<String, Object> meta = Map.of(
                "theme", Map.of("headerContent", "<meta name=\"x\"><link rel=\"stylesheet\" href=\"/theme.css\" media=\"print\"><style>.t{}</style>",
                        "footerContent", "<script src='/theme.js' defer></script>"),
                "category", Map.of("headerContent", "<link rel=stylesheet href=/category.css integrity=\"sha384-x\">",
                        "footerContent", "<script type=\"module\">var c = 1;</script>"));
        Map<String, Object> answer = ApiCommonController.withAssetNodes(meta, new java.util.LinkedHashMap<>(Map.of("module", Map.of())), "true", "true");
        assertThat(answer).containsOnlyKeys("module", "css", "js");
        assertThat(answer.get("css")).isEqualTo(List.of(
                Map.of("href", "/theme.css", "media", "print"),
                Map.of("inline", ".t{}"),
                Map.of("href", "/category.css", "integrity", "sha384-x")));
        assertThat(answer.get("js")).isEqualTo(List.of(
                Map.of("src", "/theme.js", "defer", true),
                Map.of("inline", "var c = 1;", "type", "module")));
        assertThat(ApiCommonController.withAssetNodes(meta, new java.util.LinkedHashMap<>(Map.of("hook", Map.of())), null, "1"))
                .containsOnlyKeys("hook", "js");
        assertThat(ApiCommonController.withAssetNodes(meta, new java.util.LinkedHashMap<>(Map.of("module", Map.of())), "false", "0"))
                .containsOnlyKeys("module");
    }

    @Test
    void formatHtmlKeepsTheErrors() throws Exception {
        wirePage(ALIASES);
        assertThat(controller.loadModule(null, null, "NO_SUCH", "html", null, null, null).getStatusCode().value()).isEqualTo(404);
        assertThat(controller.loadHook(null, null, "NO_SUCH", "html", null, null, null).getStatusCode().value()).isEqualTo(404);
        assertThat(controller.loadModule(null, null, null, "html", null, null, null).getStatusCode().value()).isEqualTo(400);
    }

    @Test
    void formatHtmlWithoutTheFrontendIs501AndJsonStillWorks() throws Exception {
        wirePage(null);
        ResponseEntity<?> r = controller.loadModule(null, null, "MODULE_HEADER", "html", null, null, null);
        assertThat(r.getStatusCode().value()).isEqualTo(501);
        assertThat(controller.loadHook(null, null, "HOOK_BODY", "html", null, null, null).getStatusCode().value()).isEqualTo(501);
        assertThat(controller.loadModule(null, null, "MODULE_HEADER", null, null, null, null).getStatusCode().value()).isEqualTo(200);
    }

    @Test
    void contactWithBadEmailOrTooLongFieldsIs400() {
        when(siteRepository.findByContext("hashtagcms")).thenReturn(sampleSite());
        assertThat(controller.contact("Alice", "not-an-email", null, "Hi", null, "hashtagcms", null, null, null)
                .getStatusCode().value()).isEqualTo(400);
        assertThat(controller.contact("x".repeat(256), "alice@example.com", null, "Hi", null, "hashtagcms", null, null, null)
                .getStatusCode().value()).isEqualTo(400);
        assertThat(controller.contact("Alice", "alice@example.com", "1".repeat(17), "Hi", null, "hashtagcms", null, null, null)
                .getStatusCode().value()).isEqualTo(400);
        verify(contactRepository, never()).save(any());
    }

    @Test
    void contactCommentHasScriptBlocksRemoved() {
        when(siteRepository.findByContext("hashtagcms")).thenReturn(sampleSite());
        controller.contact("Alice", "alice@example.com", null, "Hello <script>alert(1)</script> there", null, "hashtagcms", null, null, null);
        org.mockito.ArgumentCaptor<Contact> saved = org.mockito.ArgumentCaptor.forClass(Contact.class);
        verify(contactRepository).save(saved.capture());
        assertThat(saved.getValue().getComment()).doesNotContain("script").contains("Hello").contains("there");
    }

    @Test
    void contactFieldsKeepPlainTextOnly() {
        // The admin contacts list shows these values as HTML: a link in the name covered the whole admin page.
        when(siteRepository.findByContext("hashtagcms")).thenReturn(sampleSite());
        controller.contact("<a href=\"https://evil.example\" style=\"position:fixed;inset:0\">Session expired</a>",
                "alice@example.com", null, "Hi <img src=x onerror=\"alert(1)\">there", null, "hashtagcms", null, null, null);
        org.mockito.ArgumentCaptor<Contact> saved = org.mockito.ArgumentCaptor.forClass(Contact.class);
        verify(contactRepository).save(saved.capture());
        assertThat(saved.getValue().getName()).isEqualTo("Session expired");
        assertThat(saved.getValue().getComment()).isEqualTo("Hi there");
    }

    @Test
    void withoutASiteIs400InsteadOfTheFirstSite() {
        when(siteRepository.findAll()).thenReturn(List.of(sampleSite()));
        assertThat(controller.contact("Alice", "alice@example.com", null, "Hi", null, null, null, null, null)
                .getStatusCode().value()).isEqualTo(400);
        assertThat(controller.subscribe("news@example.com", null, null, null, null, null).getStatusCode().value()).isEqualTo(400);
        assertThat(controller.subscribe("news@example.com", null, "unknown-site", null, null, null).getStatusCode().value()).isEqualTo(400);
        verify(contactRepository, never()).save(any());
        verify(subscriberRepository, never()).save(any());
    }

    @Test
    void subscribeWithBadEmailIs400() {
        assertThat(controller.subscribe("a@b", 1L, null, null, null, null).getStatusCode().value()).isEqualTo(400);
        assertThat(controller.subscribe("@example.com", 1L, null, null, null, null).getStatusCode().value()).isEqualTo(400);
        verify(subscriberRepository, never()).save(any());
    }

    @Test
    void publishAnalyticsWithNonIntegerIdsIs422() {
        assertThat(controller.publishAnalytics("abc", null, null).getStatusCode().value()).isEqualTo(422);
        assertThat(controller.publishAnalytics(null, null, Map.of("pageId", "1.5")).getStatusCode().value()).isEqualTo(422);
        assertThat(controller.publishAnalytics(null, null, Map.of("pageId", 7)).getStatusCode().value()).isEqualTo(200);
        verify(eventPublisher, times(1)).publishEvent(any(UserVisitEvent.class));
    }
}
