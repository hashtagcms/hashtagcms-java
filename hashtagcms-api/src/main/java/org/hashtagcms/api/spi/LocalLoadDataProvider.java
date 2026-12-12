package org.hashtagcms.api.spi;

import org.hashtagcms.api.dto.ConfigData;
import org.hashtagcms.api.dto.ContentResponse;
import org.hashtagcms.api.dto.LoadDataRequest;
import org.hashtagcms.api.service.LoadDataService;
import org.hashtagcms.api.service.SiteConfigService;
import org.apache.http.Header;
import org.springframework.beans.factory.annotation.Value;

import java.util.List;
import java.util.Map;

/**
 * Default, in-process {@link LoadDataProvider}: resolves page/config data directly
 * from the database via the API services (with the module's own caching). This is
 * the provider used in the bundle and in any app that includes the API module,
 * unless a consumer supplies their own {@code LoadDataProvider} bean.
 */
public class LocalLoadDataProvider implements LoadDataProvider {

    private final LoadDataService loadDataService;
    private final SiteConfigService siteConfigService;

    @Value("${htcms.cache.enabled:true}")
    private boolean cacheEnabled;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.hashtagcms.api.service.SitemapService sitemapService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.hashtagcms.core.repo.jparepos.SiteRepository siteRepository;

    public LocalLoadDataProvider(LoadDataService loadDataService, SiteConfigService siteConfigService) {
        this.loadDataService = loadDataService;
        this.siteConfigService = siteConfigService;
    }

    @Override
    public ContentResponse loadData(LoadDataRequest request, List<Header> headerList,
                                    Map<String, Object> queryParameters, boolean isCacheDown) throws Exception {
        return cacheEnabled
                ? loadDataService.loadDataCached(request, headerList, queryParameters, isCacheDown)
                : loadDataService.loadData(request, headerList, queryParameters, true);
    }

    @Override
    public ConfigData getSiteConfig(LoadDataRequest request, boolean isCacheDown) {
        return cacheEnabled
                ? siteConfigService.getSiteConfigCached(request, isCacheDown)
                : siteConfigService.getSiteConfig(request, true);
    }

    @Override
    public List<org.hashtagcms.api.dto.ModuleData> loadModules(LoadDataRequest request, List<Header> headerList,
                                                             Map<String, Object> queryParameters, List<String> aliases) throws Exception {
        return loadDataService.loadModules(request, headerList, queryParameters, aliases, !cacheEnabled);
    }

    @Override
    public org.hashtagcms.api.dto.SitemapData sitemap(String site, boolean isCacheDown) {
        if (sitemapService == null || siteRepository == null || site == null || site.isBlank()) {
            return null;
        }
        org.hashtagcms.core.model.Site found = siteRepository.findByContext(site);
        return found == null ? null : sitemapService.load(found, isCacheDown || !cacheEnabled);
    }
}
