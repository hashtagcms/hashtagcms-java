package com.example.consumer;

import org.hashtagcms.api.spi.LoadDataProvider;
import org.hashtagcms.testkit.provider.FakeLoadDataProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
@Import(FrontendWithFakeProviderTest.TestConfig.class)
class FrontendWithFakeProviderTest {

    @TestConfiguration
    static class TestConfig {
        @Bean
        @Primary
        public FakeLoadDataProvider testFakeLoadDataProvider() {
            return new FakeLoadDataProvider()
                    .withHtmlBody("<div class=\"mocked-banner\">TestKit Banner</div>");
        }
    }

    @Autowired
    private FakeLoadDataProvider fakeLoadDataProvider;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void rendersHomeViewAgainstFakeLoadDataProvider() throws Exception {
        fakeLoadDataProvider.reset();

        mockMvc.perform(get("/?site=mysite&lang=en&category=tech"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("TestKit Banner")));

        assertEquals(1, fakeLoadDataProvider.getRecordedLoadDataCalls().size());
        assertEquals("mysite", fakeLoadDataProvider.getRecordedLoadDataCalls().get(0).request().getSite());
        assertEquals("tech", fakeLoadDataProvider.getRecordedLoadDataCalls().get(0).request().getCategory());
    }
}
