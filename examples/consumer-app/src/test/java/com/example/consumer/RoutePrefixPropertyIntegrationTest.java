package com.example.consumer;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies that configuring cms.api.route-prefix (the property in hashtagcmsapi.properties)
 * dynamically moves all API endpoints under the configured prefix.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.MOCK,
        properties = {
                "cms.api.route-prefix=api/hashtagcms_v2"
        }
)
@AutoConfigureMockMvc
class RoutePrefixPropertyIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void routePrefixPropertyRoutesCorrectly() throws Exception {
        // cms.api.route-prefix should be normalized to /api/hashtagcms_v2
        mockMvc.perform(get("/api/hashtagcms_v2/health-check"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("okay"));

        // Default /api should no longer match
        mockMvc.perform(get("/api/health-check"))
                .andExpect(status().isNotFound());
    }
}
