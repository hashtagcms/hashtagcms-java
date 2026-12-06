package com.example.consumer;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies that configuring htcms.api.route-prefix (the property in hashtagcmsapi.properties)
 * dynamically moves all API endpoints under the configured prefix.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.MOCK,
        properties = {
                "htcms.api.route-prefix=api/hashtagcms_v2"
        }
)
@AutoConfigureMockMvc
class RoutePrefixPropertyIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void routePrefixPropertyRoutesCorrectly() throws Exception {
        // htcms.api.route-prefix should be normalized to /api/hashtagcms_v2
        mockMvc.perform(get("/api/hashtagcms_v2/health-check"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("okay"));

        // The default /api/hashtagcms should no longer match
        mockMvc.perform(get("/api/hashtagcms/health-check"))
                .andExpect(status().isNotFound());
    }
}
