package org.hashtagcms.testkit;

import org.hashtagcms.api.dto.ConfigData;
import org.hashtagcms.api.dto.ContentResponse;
import org.hashtagcms.api.dto.LoadDataRequest;
import org.hashtagcms.testkit.provider.FakeLoadDataProvider;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;

class TestKitComponentsTest {

    @Test
    void testFakeLoadDataProviderDefaultsAndRecording() throws Exception {
        FakeLoadDataProvider provider = new FakeLoadDataProvider();
        LoadDataRequest req = LoadDataRequest.builder()
                .site("test-site")
                .platform("web")
                .lang("en")
                .category("home")
                .build();

        ContentResponse data = provider.loadData(req, Collections.emptyList(), Collections.emptyMap(), false);
        assertNotNull(data);
        assertNotNull(data.getHtml());
        assertNotNull(data.getHtml().getBody());
        assertEquals("<div>Test CMS Content</div>", data.getHtml().getBody().getBodyContent().getSkeleton());

        ConfigData config = provider.getSiteConfig(req, false);
        assertNotNull(config);
        assertNotNull(config.getSite());
        assertEquals("Test Site", config.getSite().getName());

        assertEquals(1, provider.getRecordedLoadDataCalls().size());
        assertEquals(1, provider.getRecordedSiteConfigCalls().size());
        assertEquals("test-site", provider.getRecordedLoadDataCalls().get(0).request().getSite());
    }
}
