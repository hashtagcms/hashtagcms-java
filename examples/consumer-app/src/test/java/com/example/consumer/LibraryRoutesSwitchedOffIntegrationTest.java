package com.example.consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.hashtagcms.api.spi.LoadDataProvider;
import org.hashtagcms.api.gateway.ContentGateway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.test.web.servlet.MockMvc;

/**
 * {@code htcms.api.routes.enabled=false} and {@code htcms.frontend.public-routes.enabled=false}: an app that draws
 * pages from the database but publishes nothing else. The API's and the frontend's extra routes do not answer (their
 * controllers are not made), and the services and gateways behind them are still there to call in-process.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.MOCK,
        properties = {
                "htcms.api.routes.enabled=false",
                "htcms.frontend.public-routes.enabled=false"
        }
)
@AutoConfigureMockMvc
class LibraryRoutesSwitchedOffIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ApplicationContext context;

    @Test
    void theApiRoutesDoNotAnswer() throws Exception {
        mockMvc.perform(get("/api/hashtagcms/health-check")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/hashtagcms/public/sites/v1/load-data").param("site", "htcms")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/hashtagcms/public/configs/v1/site-configs").param("site", "htcms")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/hashtagcms/private/cache/v1/keys")).andExpect(status().isNotFound());
    }

    @Test
    void theFrontendsExtraRoutesDoNotAnswer() throws Exception {
        mockMvc.perform(get("/sitemap.xml")).andExpect(status().isNotFound());
        mockMvc.perform(get("/health")).andExpect(status().isNotFound());
        mockMvc.perform(get("/blog/latest")).andExpect(status().isNotFound());
        mockMvc.perform(get("/password/reset/abc")).andExpect(status().isNotFound());
    }

    @Test
    void noHandlerIsMappedToTheirPaths() {
        java.util.Set<String> mapped = new java.util.HashSet<>();
        context.getBeansOfType(org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping.class).values()
                .forEach(m -> m.getHandlerMethods().keySet().forEach(info -> mapped.addAll(info.getPatternValues())));
        for (String path : new String[]{"/register", "/profile", "/profile/store", "/password/email", "/password/reset",
                "/common/contact", "/common/newsletter", "/comment/saveComment", "/analytics/publish", "/kpi/publish",
                "/sitemap.xml", "/health", "/cms/cache/clear", "/api/hashtagcms/public/user/v1/login",
                "/api/hashtagcms/public/sites/v1/load-data", "/api/hashtagcms/private/cache/v1/keys", "/api/hashtagcms/**"}) {
            assertThat(mapped).as(path).doesNotContain(path);
        }
        assertThat(mapped).as("the page renderer's root").contains("/");
    }

    @Test
    void noControllerOfEitherGroupIsMade() {
        for (Class<?> type : new Class<?>[]{
                org.hashtagcms.api.controller.LoadDataController.class, org.hashtagcms.api.controller.ConfigController.class,
                org.hashtagcms.api.controller.ApiCommonController.class, org.hashtagcms.api.controller.ApiAuthController.class,
                org.hashtagcms.api.controller.ApiPasswordController.class, org.hashtagcms.api.controller.ApiCommentController.class,
                org.hashtagcms.api.controller.CacheController.class, org.hashtagcms.api.controller.ApiFallbackController.class,
                org.hashtagcms.frontend.controller.AuthController.class, org.hashtagcms.frontend.controller.PasswordController.class,
                org.hashtagcms.frontend.controller.ProfileController.class, org.hashtagcms.frontend.controller.FrontendFormController.class,
                org.hashtagcms.frontend.controller.AnalyticsController.class, org.hashtagcms.frontend.controller.BlogController.class,
                org.hashtagcms.frontend.controller.SitemapController.class, org.hashtagcms.frontend.controller.HealthController.class}) {
            assertThat(context.getBeanNamesForType(type)).as(type.getSimpleName()).isEmpty();
        }
        assertThat(context.getBeanNamesForType(org.hashtagcms.frontend.controller.HomeController.class))
                .as("the page renderer stays").isNotEmpty();
    }

    @Test
    void theServicesAndGatewaysAreStillThereToCall() {
        assertThat(context.getBean(LoadDataProvider.class)).isNotNull();
        assertThat(context.getBean(org.hashtagcms.api.service.LoadDataService.class)).isNotNull();
        assertThat(context.getBean(org.hashtagcms.frontend.service.PasswordResetService.class)).isNotNull();
        ContentGateway content = context.getBean(ContentGateway.class);
        assertThat(content.siteByContext("no-such-site")).isEmpty();
    }
}
