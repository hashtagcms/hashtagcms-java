package org.hashtagcms.testkit.provider;

import org.hashtagcms.api.dto.*;
import org.hashtagcms.api.spi.LoadDataProvider;
import org.apache.http.Header;

import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * In-memory test fake implementing {@link LoadDataProvider}.
 *
 * <p>Allows consumer integration tests to verify frontend and API flows
 * with customizable, deterministic responses without needing a database
 * or live remote API.</p>
 */
public class FakeLoadDataProvider implements LoadDataProvider {

    private ContentResponse defaultContentResponse;
    private ConfigData defaultConfigData;
    private Exception exceptionToThrow;

    private final List<RecordedLoadDataCall> recordedLoadDataCalls = new CopyOnWriteArrayList<>();
    private final List<RecordedSiteConfigCall> recordedSiteConfigCalls = new CopyOnWriteArrayList<>();

    public FakeLoadDataProvider() {
        this.defaultContentResponse = createDefaultContentResponse("<div>Test CMS Content</div>");
        this.defaultConfigData = createDefaultConfigData("Test Site");
    }

    public FakeLoadDataProvider withContentResponse(ContentResponse response) {
        this.defaultContentResponse = response;
        return this;
    }

    public FakeLoadDataProvider withHtmlBody(String bodyHtml) {
        this.defaultContentResponse = createDefaultContentResponse(bodyHtml);
        return this;
    }

    public FakeLoadDataProvider withConfigData(ConfigData config) {
        this.defaultConfigData = config;
        return this;
    }

    public FakeLoadDataProvider willThrow(Exception ex) {
        this.exceptionToThrow = ex;
        return this;
    }

    @Override
    public ContentResponse loadData(LoadDataRequest request,
                                     List<Header> headerList,
                                     Map<String, Object> queryParameters,
                                     boolean isCacheDown) throws Exception {
        recordedLoadDataCalls.add(new RecordedLoadDataCall(request, headerList, queryParameters, isCacheDown));
        if (exceptionToThrow != null) {
            throw exceptionToThrow;
        }
        return defaultContentResponse;
    }

    @Override
    public ConfigData getSiteConfig(LoadDataRequest request, boolean isCacheDown) {
        recordedSiteConfigCalls.add(new RecordedSiteConfigCall(request, isCacheDown));
        return defaultConfigData;
    }

    public List<RecordedLoadDataCall> getRecordedLoadDataCalls() {
        return Collections.unmodifiableList(recordedLoadDataCalls);
    }

    public List<RecordedSiteConfigCall> getRecordedSiteConfigCalls() {
        return Collections.unmodifiableList(recordedSiteConfigCalls);
    }

    public void reset() {
        this.exceptionToThrow = null;
        this.recordedLoadDataCalls.clear();
        this.recordedSiteConfigCalls.clear();
    }

    private static ContentResponse createDefaultContentResponse(String bodyHtml) {
        ContentResponse resp = new ContentResponse();

        BodyContent content = BodyContent.builder().skeleton(bodyHtml).build();
        Body body = Body.builder().bodyContent(content).build();
        Html html = Html.builder().body(body).build();
        resp.setHtml(html);

        SiteData site = SiteData.builder().id(1L).name("Test Site").build();
        CategoryData cat = CategoryData.builder().id(1L).title("Test Page Title").name("home").build();
        ThemeData theme = ThemeData.builder().directory("modern").skeleton(bodyHtml).headerContent("").footerContent("").build();
        MetaData meta = MetaData.builder().site(site).category(cat).theme(theme).build();
        resp.setMetaData(meta);

        return resp;
    }

    private static ConfigData createDefaultConfigData(String siteName) {
        ConfigData config = new ConfigData();
        SiteTitleData site = SiteTitleData.builder().id(1L).name(siteName).build();
        config.setSite(site);
        return config;
    }

    public record RecordedLoadDataCall(
            LoadDataRequest request,
            List<Header> headers,
            Map<String, Object> queryParams,
            boolean isCacheDown) {}

    public record RecordedSiteConfigCall(
            LoadDataRequest request,
            boolean isCacheDown) {}
}
