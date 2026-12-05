package com.example.consumer.provider;

import org.hashtagcms.api.dto.*;
import org.hashtagcms.api.spi.LoadDataProvider;
import org.apache.http.Header;

import java.util.List;
import java.util.Map;

/**
 * Custom consumer implementation of {@link LoadDataProvider} SPI, demonstrating
 * how a consumer application can replace the default local or remote data providers
 * with their own caching, API aggregation, or custom data source.
 */
public class CustomLoadDataProvider implements LoadDataProvider {

    @Override
    public ContentResponse loadData(LoadDataRequest request,
                                     List<Header> headerList,
                                     Map<String, Object> queryParameters,
                                     boolean isCacheDown) {
        ContentResponse response = new ContentResponse();

        BodyContent bodyContent = BodyContent.builder()
                .skeleton("<div class=\"consumer-custom-content\">Rendered by CustomLoadDataProvider for site: "
                        + request.getSite() + "</div>")
                .build();
        Body body = Body.builder().bodyContent(bodyContent).build();
        Html html = Html.builder().body(body).build();
        response.setHtml(html);

        SiteData site = SiteData.builder()
                .id(999L)
                .name("Consumer Custom Site (" + request.getSite() + ")")
                .build();
        CategoryData cat = CategoryData.builder()
                .id(100L)
                .title("Consumer Custom Page")
                .name(request.getCategory())
                .build();
        // Like a themes row: the directory picks views/fe/<directory>/ and assets/fe/<directory>/.
        ThemeData theme = ThemeData.builder()
                .directory("modern")
                .skeleton("<div class=\"consumer-custom-content\">Rendered by CustomLoadDataProvider for site: "
                        + request.getSite() + "</div>")
                .headerContent("")
                .footerContent("")
                .build();
        MetaData metaData = MetaData.builder()
                .site(site)
                .category(cat)
                .theme(theme)
                .build();
        response.setMetaData(metaData);

        return response;
    }

    @Override
    public ConfigData getSiteConfig(LoadDataRequest request, boolean isCacheDown) {
        ConfigData config = new ConfigData();
        SiteTitleData site = SiteTitleData.builder()
                .id(999L)
                .name("Consumer Custom Site Config")
                .build();
        config.setSite(site);
        return config;
    }
}
