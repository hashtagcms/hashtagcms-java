package com.example.consumer;

import com.example.consumer.controller.CustomCountryController;
import com.example.consumer.eloquent.ArticleWrapper;
import com.example.consumer.model.Article;
import com.example.consumer.repository.ArticleRepository;
import org.hashtagcms.core.eloquent.Operator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
class ConsumerAppIntegrationTest {

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ArticleRepository articleRepository;

    @Autowired
    private ArticleWrapper articleWrapper;

    @Test
    void contextLoads() {
        assertNotNull(applicationContext, "ApplicationContext should load successfully");
    }

    @Test
    void defaultApiPrefixRoutesHealthCheck() throws Exception {
        mockMvc.perform(get("/api/hashtagcms/health-check"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("okay"));
    }

    @Test
    void theFrontendsExtraRoutesAnswerByDefault() throws Exception {
        // htcms.frontend.public-routes.enabled is true unless set (LibraryRoutesSwitchedOffIntegrationTest turns it off).
        mockMvc.perform(get("/health")).andExpect(status().isOk());
    }

    @Test
    void controllerOverrideReplacesShippedCountryController() throws Exception {
        // The point of this test: the consumer's bean replaces the shipped controller.
        Object countryController = applicationContext.getBean("countryController");
        assertNotNull(countryController);
        assertInstanceOf(CustomCountryController.class, countryController,
                "Bean 'countryController' should be the consumer's CustomCountryController override");

        // The shipped @Bean is guarded by @ConditionalOnMissingBean(name="countryController"),
        // so once the consumer defines that bean the shipped one must back off entirely:
        assertFalse(countryController instanceof org.hashtagcms.admin.controller.CountryController,
                "the bean must NOT be the shipped CountryController");
        assertEquals(0,
                applicationContext.getBeanNamesForType(org.hashtagcms.admin.controller.CountryController.class).length,
                "no bean of the shipped CountryController type should remain — it backed off");

        assertTrue(java.util.Arrays.stream(CustomCountryController.class.getMethods())
                        .anyMatch(m -> m.getName().equals("customAction")),
                "Override should expose the custom-action handler");

        // NOTE: hitting GET /admin/country/custom-action over MockMvc is intentionally
        // not asserted here — that path is protected by both Spring Security (/admin/**)
        // and the AdminPermissionInterceptor, so it requires an authenticated admin with
        // the 'country' module permission. Exercising it needs a seeded/permissioned user
        // (a security-integration concern), not this controller-override unit check.
    }

    @Test
    void extendedEloquentModelWorksWithCrudTimeProp() {
        Article article = new Article();
        article.setTitle("Building with HashtagCMS");
        article.setContent("Extending Eloquent models in consumer applications.");
        article.setAuthor("Marghoob");
        article.setSiteId(1L);

        Article saved = articleRepository.save(article);
        assertNotNull(saved.getId());
        assertNotNull(saved.getCreatedAt(), "CrudTimeProp should automatically set createdAt");
        assertNotNull(saved.getUpdatedAt(), "CrudTimeProp should automatically set updatedAt");
        assertEquals(saved.getId(), saved.getPrimaryKey(), "BaseEntity getPrimaryKey should resolve reflectively");

        // Query using EloquentWrapper V3 fluent read() builder
        List<Map<String, Object>> found = articleWrapper.read()
                .where("title", Operator.EQUALS, "Building with HashtagCMS")
                .get();

        assertFalse(found.isEmpty(), "Eloquent query should find the persisted article");
        assertEquals("Building with HashtagCMS", found.get(0).get("title"));
        assertEquals("Marghoob", found.get(0).get("author"));
    }
}
