package org.hashtagcms.api.service;


import org.hashtagcms.api.constants.Constants;
import org.hashtagcms.api.dto.*;
import org.hashtagcms.api.mappers.LangDataMapper;
import org.hashtagcms.api.mappers.PlatformDataMapper;
import org.hashtagcms.api.mappers.SiteDataMapper;
import org.hashtagcms.api.menuloaders.MenuLoader;
import org.hashtagcms.support.CacheConstant;
import org.hashtagcms.core.model.*;
import io.micrometer.common.util.StringUtils;
import org.apache.http.Header;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 *
 * This service computes content and menu data from the CMS for a specific site, platform, lang, category(page e.g. home),
 * and store to be displayed on the web or app page. It delivers a structured payload organized by themes, hooks, and modules,
 * along with essential metadata such as language, category, and platform-specific configurations.
 *
 */
@Service
public class LoadDataService {

    @Autowired
    private LangService langService;

    @Autowired
    private PlatformService platformService;

    @Autowired
    private SiteInfoService siteInfoService;

    @Autowired
    private CategoryService categoryService;

    @Autowired
    private SiteDataMapper siteDataMapper;

    @Autowired
    private LangDataMapper langDataMapper;

    @Autowired
    private PlatformDataMapper platformDataMapper;

    @Autowired
    private ThemeInfoService themeInfoService;

    @Autowired
    private MenuLoader menuLoader;

    @Autowired
    private ModuleInfoService moduleInfoService;

    @Autowired(required = false)
    private org.hashtagcms.core.repo.jparepos.SiteLangRepository siteLangRepository;

    // Where the theme assets are served, to fill the asset placeholders in the theme and category HTML the answer
    // carries, as PHP's parseStringForPath does. The frontend's settings, so a bundle fills them as it serves them.
    @org.springframework.beans.factory.annotation.Value("${htcms.frontend.assets-base-url:${ASSET_URL:}}")
    private String assetsBaseUrl = "";

    @org.springframework.beans.factory.annotation.Value("${server.servlet.context-path:}")
    private String contextPath = "";

    @org.springframework.beans.factory.annotation.Value("${htcms.frontend.theme-assets-base:assets/fe}")
    private String themeAssetsBase = "assets/fe";

    @org.springframework.beans.factory.annotation.Value("${htcms.frontend.version:}")
    private String assetVersion = "";

    @org.springframework.beans.factory.annotation.Value("${htcms.frontend.media-path:/storage/media}")
    private String mediaPath = "/storage/media";

    @Autowired
    private org.springframework.context.ApplicationEventPublisher eventPublisher;

    @Autowired(required = false)
    private CanonicalUrlService canonicalUrlService;

    /**
     * Retrieves computed content to be displayed on web/app page for given site, platform, category(page e.g. home), lang and store
     * from cache if available.
     *
     * @param request  The load data request containing site context, language(iso) code, platform link rewrite, and category(page) link rewrite.
     * @param headerList List of HTTP headers from the client request
     * @param queryParameters Map of query parameters from the request
     * @param isCacheDown Flag indicating if the cache is currently down
     * @return ContentResponse containing the requested content and metadata
     * @throws Exception if there's an error loading the data or if required services are unavailable
     */
    @Cacheable(cacheNames = CacheConstant.LOAD_DATA_CACHE, keyGenerator = CacheConstant.LOAD_DATA_CACHE_KEY_GENERATOR)
    public ContentResponse loadDataCached(final LoadDataRequest request, final List<Header> headerList,
                                        final Map<String, Object> queryParameters, final boolean isCacheDown) throws Exception {
        return loadData(request, headerList, queryParameters, isCacheDown);
    }



    /**
     * Computes content and menu to be displayed on web/app page for given site, platform, category(page e.g. home), lang and store.
     *
     * @param request The load data request containing parameters for content retrieval
     * @param headerList List of HTTP headers from the client request
     * @param queryParameters Map of query parameters from the request
     * @param isCacheDown Flag indicating if the cache is currently down
     * @return ContentResponse containing the requested content and metadata
     * @throws Exception if there's an error loading the data or if required services are unavailable
     */
    public ContentResponse loadData(final LoadDataRequest request, final List<Header> headerList,
                                  final Map<String, Object> queryParameters, final boolean isCacheDown) throws Exception {

        final Lang lang = langService.getLangInfo(request.getLang(), isCacheDown);
        final Platform platform = platformService.getPlatformInfo(request.getPlatform(), isCacheDown);
        final Site site = siteInfoService.getSiteInfo(request.getSite(), lang.getId(), isCacheDown);
        // Context values (ids, URL pattern values) are kept apart from the visitor's parameters, as PHP keeps its
        // InfoLoader context vars apart from request()->input(): ?link_rewrite=x can't stand in for a URL value.
        final Map<String, Object> contextVars = new java.util.HashMap<>();
        final CategoryData categoryData = categoryService.getCategoryInfo(lang.getId(), site.getId(),
                contextVars, request.getCategory(), platform.getId(), isCacheDown);

        final List<SiteProp> siteProps = siteInfoService.getSitePropList(site.getId(), platform.getId(), isCacheDown);

        // Use the category's own theme when assigned (category_site.theme_id is
        // nullable), otherwise fall back to the site's default theme.
        Long resolvedThemeId = (categoryData.getThemeId() != null && categoryData.getThemeId() > 0)
                ? categoryData.getThemeId()
                : site.getThemeId();
        if (resolvedThemeId == null || resolvedThemeId <= 0) {
            throw new org.hashtagcms.support.exceptions.ResourceNotFoundException(
                    org.hashtagcms.support.exceptions.ErrorCode.RESOURCE_NOT_FOUND,
                    String.format("No theme assigned to category '%s' or site '%s'",
                            request.getCategory(), request.getSite()));
        }
        final Theme theme = themeInfoService.getThemeInfo(resolvedThemeId, isCacheDown);
        final SiteData siteData = siteDataMapper.convert(site);
        if (siteData.getTitle() == null && siteLangRepository != null) {
            // PHP SiteResource: the site's title in the page's language.
            org.hashtagcms.core.model.SiteLang siteLang = isCacheDown
                    ? siteLangRepository.getSiteLangBySiteIdAndLangId(site.getId(), lang.getId())
                    : siteLangRepository.getSiteLangBySiteIdAndLangIdCached(site.getId(), lang.getId());
            if (siteLang != null) siteData.setTitle(siteLang.getTitle());
        }
        final LangData langData = langDataMapper.convert(lang);

        final ModuleLoaderContext context = createContext(lang, categoryData,
                site, platform, request.getStoreId(), contextVars, headerList);
        context.setRequestParameters(visitorParams(queryParameters));

        if (StringUtils.isNotBlank(categoryData.getThirdPartyMappingKey())) {
            menuLoader.loadMenu(categoryData, context, isCacheDown);
        }

        final ThemeData themeData = themeInfoService.computeThemeData(lang, categoryData, site,
                platform, theme, context, isCacheDown);

        // set modules

        final PlatformData platformData = platformDataMapper.convert(platform);
        final MetaData meta = buildMetaData(siteData, categoryData, langData, platformData, themeData, siteProps);

        // Module flags (PHP ModuleLoader/DataLoader): mandatory modules decide whether the
        // content was found, the first SEO module with data drives the head/meta, and its
        // row's required_login=1 (or the category's) makes the page login-only.
        final List<ModuleData> modules = ModuleFlags.modules(themeData);
        final Map<String, Object> seoRow = ModuleFlags.seoRow(modules);
        meta.setPage(ModuleFlags.pageInfo(seoRow));
        // PHP getHtmlMetaData: the theme's and category's HTML with the asset paths filled in, in meta.theme and html.
        final String themeBase = org.hashtagcms.support.util.AssetPaths.themesBase(assetsBaseUrl, contextPath, themeAssetsBase)
                + "/" + (themeData.getDirectory() == null ? "" : themeData.getDirectory());
        final String favicon = StringUtils.isNotBlank(siteData.getFavicon())
                ? org.hashtagcms.support.util.AssetPaths.media(siteData.getFavicon(), contextPath, mediaPath)
                : themeBase + "/img/favicon.png";
        final Html html = ModuleFlags.html(categoryData, siteData, seoRow, themeData, themeBase, assetVersion, favicon);
        themeData.setHeaderContent(org.hashtagcms.support.util.AssetPaths.fill(themeData.getHeaderContent(), themeBase, assetVersion));
        themeData.setFooterContent(org.hashtagcms.support.util.AssetPaths.fill(themeData.getFooterContent(), themeBase, assetVersion));
        themeData.setSkeleton(org.hashtagcms.support.util.AssetPaths.fill(themeData.getSkeleton(), themeBase, assetVersion));

        // The page's canonical URL and hreflang alternates (PHP meta.canonicalUrl / meta.alternates), the same the
        // server-rendered head prints. A canonical URL set in the admin (html.head.meta.metaCanonical) wins.
        if (canonicalUrlService != null) {
            String override = html != null && html.getHead() != null && html.getHead().getMeta() != null
                    ? html.getHead().getMeta().getMetaCanonical() : null;
            CanonicalUrlService.Canonical canonical = canonicalUrlService.canonicalFor(site, lang.getIsoCode(),
                    platform.getLinkRewrite(), request.getCategory(), override, isCacheDown);
            meta.setCanonicalUrl(canonical.canonicalUrl());
            meta.setAlternates(canonical.alternates());
        }

        ContentResponse response = ContentResponse.builder()
                .html(html)
                .metaData(meta)
                .isContentFound(ModuleFlags.contentFound(modules))
                .isLoginRequired(ModuleFlags.loginRequired(categoryData, modules))
                .totalModules(modules.size())
                .build();
        // PHP parity: fire PageLoaded so host apps can observe/post-process the payload.
        try {
            eventPublisher.publishEvent(new org.hashtagcms.core.event.PageLoadedEvent(response));
        } catch (Exception ignored) {
            // A listener error must never break page loading.
        }
        return response;
    }

    /**
     * Loads modules by alias, with their data, in the context of the page the request selects. Used for a
     * {@code %{cms.module.<alias>}%} placeholder inside a module's view (PHP {@code LayoutManager::getParsedViewData}).
     *
     * @return the loaded modules; empty when {@code aliases} is empty
     */
    public List<ModuleData> loadModules(final LoadDataRequest request, final List<Header> headerList,
                                        final Map<String, Object> queryParameters, final List<String> aliases,
                                        final boolean isCacheDown) throws Exception {
        if (aliases == null || aliases.isEmpty()) {
            return List.of();
        }
        final Map<String, Object> params = new java.util.HashMap<>();
        final Lang lang = langService.getLangInfo(request.getLang(), isCacheDown);
        final Platform platform = platformService.getPlatformInfo(request.getPlatform(), isCacheDown);
        final Site site = siteInfoService.getSiteInfo(request.getSite(), lang.getId(), isCacheDown);
        final CategoryData categoryData = categoryService.getCategoryInfo(lang.getId(), site.getId(),
                params, request.getCategory(), platform.getId(), isCacheDown);
        final ModuleLoaderContext context = createContext(lang, categoryData, site, platform, request.getStoreId(),
                params, headerList);
        context.setRequestParameters(visitorParams(queryParameters));
        return moduleInfoService.loadModuleData(site, platform, lang, aliases, context, isCacheDown);
    }

    /**
     * Private Helper Method.
     * Builds the metadata object containing site, category, language, platform and theme with hooks and modules.
     *
     * @param siteData The site data to include in the metadata
     * @param categoryData The category data to include in the metadata
     * @param langData The language data to include in the metadata
     * @param platformData The platform data to include in the metadata
     * @param themeData The theme data to include in the metadata
     * @param sitePropList List of site properties to include in the metadata
     * @return MetaData object containing all the provided information
     */
    private MetaData buildMetaData(final SiteData siteData, final CategoryData categoryData,
                                 final LangData langData, final PlatformData platformData,
                                 final ThemeData themeData, final List<SiteProp> sitePropList) {
        List<KeyValuePair> props = sitePropList.stream().map(siteProp -> new KeyValuePair(siteProp.getName(), siteProp.getValue(), siteProp.getGroupName()))
                .toList();

        return MetaData.builder()
                .site(siteData)
                .category(categoryData)
                .lang(langData)
                .platform(platformData)
                .theme(themeData)
                .props(props)
                .build();
    }

    /**
     * Private Helper Method.
     * Creates a module loader context with all necessary parameters for module loading.
     * This context is used by modules to access request-specific information.
     *
     * @param lang The language information
     * @param category The category data
     * @param site The site information
     * @param platform The platform information
     * @param storeId The store identifier
     * @param requestParams Map of request parameters
     * @param headers List of HTTP headers
     * @return ModuleLoaderContext containing all the provided information
     * @throws IllegalArgumentException if any required parameters are null or blank
     */
    private ModuleLoaderContext createContext(final Lang lang, final CategoryData category,
                                            final Site site, final Platform platform,
                                            final String storeId,
                                            final Map<String, Object> requestParams,
                                            final List<Header> headers) {
        if (StringUtils.isBlank(lang.getIsoCode()) || StringUtils.isBlank(platform.getName())
        || StringUtils.isBlank(category.getLinkRewrite())) {
            throw new IllegalArgumentException("Null Or Blank method arguments");
        }

        requestParams.put(Constants.LANG_ID, lang.getId());
        requestParams.put(Constants.SITE_ID, site.getId());
        requestParams.put(Constants.ISO_CODE, lang.getIsoCode());
        requestParams.put(Constants.CATEGORY_ID, category.getId());
        requestParams.put(Constants.PLATFORM_ID, platform.getId());
        requestParams.put(Constants.PLATFORM_NAME, platform.getName());
        requestParams.put(Constants.STORE_ID, storeId == null ? "" : storeId); // optional, as in the PHP API

        return ModuleLoaderContext.builder()
                .langId(lang.getId())
                .categoryId(category.getId())
                .platformId(platform.getId())
                .siteId(site.getId())
                .headerList(headers)
                .category(category.getLinkRewrite())
                .lang(lang.getIsoCode())
                .platform(platform.getName())
                .queryParameters(requestParams)
                .build();
    }

    /** The visitor's parameters, unchanged (a copy, so nothing a loader does reaches the caller's map). */
    private static Map<String, Object> visitorParams(Map<String, Object> queryParameters) {
        return queryParameters == null ? Map.of() : java.util.Collections.unmodifiableMap(new java.util.HashMap<>(queryParameters));
    }

}
