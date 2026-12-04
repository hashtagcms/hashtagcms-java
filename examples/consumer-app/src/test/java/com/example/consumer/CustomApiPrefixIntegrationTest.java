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
 * Verifies that configuring a custom API prefix (via cms.api.prefix)
 * dynamically moves all API endpoints under the configured prefix.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.MOCK,
        properties = {
                "cms.api.prefix=custom/api/v2"
        }
)
@AutoConfigureMockMvc
class CustomApiPrefixIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void customApiPrefixRoutesCorrectly() throws Exception {
        // Custom prefix should be normalized to /custom/api/v2 and respond
        mockMvc.perform(get("/custom/api/v2/health-check"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("okay"));

        // Default /api should no longer match and return 404
        mockMvc.perform(get("/api/health-check"))
                .andExpect(status().isNotFound());

        // Parity stub route should also live under custom prefix
        mockMvc.perform(get("/custom/api/v2/service/v1/load-module"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("will be available in later version"));
    }
}
