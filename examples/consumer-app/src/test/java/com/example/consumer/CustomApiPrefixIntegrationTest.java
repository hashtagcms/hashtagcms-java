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
 * Verifies that configuring a custom API prefix (via htcms.api.route-prefix)
 * dynamically moves all API endpoints under the configured prefix.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.MOCK,
        properties = {
                "htcms.api.route-prefix=custom/api/v2"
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

        // The default /api/hashtagcms should no longer match
        mockMvc.perform(get("/api/hashtagcms/health-check"))
                .andExpect(status().isNotFound());

        // load-module also lives under the custom prefix (400 without a module name, as in PHP)
        mockMvc.perform(get("/custom/api/v2/public/service/v1/load-module"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Module alias is missing"));
    }
}
