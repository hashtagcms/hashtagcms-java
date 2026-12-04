package com.example.consumer;

import com.example.consumer.provider.CustomLoadDataProvider;
import hashtag.cms.api.spi.LoadDataProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
@TestPropertySource(properties = "cms.consumer.custom-provider.enabled=true")
class ProviderSwapIntegrationTest {

    @Autowired
    private LoadDataProvider loadDataProvider;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void customProviderReplacesShippedProviders() throws Exception {
        assertNotNull(loadDataProvider);
        assertInstanceOf(CustomLoadDataProvider.class, loadDataProvider,
                "CustomLoadDataProvider should be active when enabled via property");

        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .string(org.hamcrest.Matchers.containsString("Rendered by CustomLoadDataProvider")));
    }
}
