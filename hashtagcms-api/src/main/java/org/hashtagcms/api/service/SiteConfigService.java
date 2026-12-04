package org.hashtagcms.api.service;

import org.hashtagcms.api.dto.*;
import org.hashtagcms.api.mappers.PlatformDataMapper;
import org.hashtagcms.api.mappers.SiteTitleMapper;
import org.hashtagcms.core.CacheConstant;
import org.hashtagcms.core.exceptions.ErrorCode;
import org.hashtagcms.core.exceptions.ResourceNotFoundException;
import org.hashtagcms.core.model.*;
import org.hashtagcms.core.repo.jparepos.CountryRepository;
import org.hashtagcms.core.repo.jparepos.CurrencySiteRepository;
import org.hashtagcms.core.repo.jparepos.SiteLangRepository;
import org.hashtagcms.core.repo.jparepos.ZoneRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 *
 * Service responsible for retrieving site configuration data containing
 * languages, platforms, categories, countries, zones, currencies, default data (fallback) and site properties
 * supported for given site.
 *
 */
@Service
public class SiteConfigService {

    /**
     * Service for retrieving language-related data.
     */
    @Autowired
    private LangService langService;

    /**
     * Service for retrieving site information.
     */
    @Autowired
    private SiteInfoService siteInfoService;

    /**
     * Repository for accessing site-language relationship data.
     */
    @Autowired
    private SiteLangRepository siteLangRepository;

    /**
     * Service for retrieving platform-related data.
     */
    @Autowired
    private PlatformService platformService;

    /**
     * Service for retrieving category data.
     */
    @Autowired
    private CategoryService categoryService;

    /**
     * Repository for accessing currency-site relationship data.
     */
    @Autowired
    private CurrencySiteRepository currencySiteRepository;

    /**
     * Repository for accessing zone data.
     */
    @Autowired
    private ZoneRepository zoneRepository;

    /**
     * Repository for accessing country data.
     */
    @Autowired
    private CountryRepository countryRepository;

    /**
     * Mapper for converting platform data to DTOs.
     */
    @Autowired
    private PlatformDataMapper platformDataMapper;

    /**
     * Mapper for converting site data to site title DTO.
     */
    @Autowired
    private SiteTitleMapper siteTitleMapper;

    /**
     * Resolves {@code {{env.*}}} placeholders in site-property values against the
     * current environment, so per-environment URLs need not be stored in full.
     */
    @Autowired
    private org.hashtagcms.core.util.PlaceholderResolver placeholderResolver;

    /**
     * Retrieves computed site configuration data from cache if available.
     *
     * <p>This method gathers all necessary configuration data for a site including:
     * - Site information and title
     * - Available languages
     * - Platform data
     * - Categories
     * - Currency information
     * - Zones and countries
     * - Site properties</p>
     *
     * @param request The load data request containing site context, language(iso) code, platform link rewrite, and category(page) link rewrite.
     * @param isCacheDown Flag indicating if the cache is currently down.
     * @return ConfigData.
     *
     */
    // Key is prefixed with 'site=<site>|' so the cache API can evict one site's config
    // entries precisely (see CacheConstant.sitePrefix / SITE_KEY_DELIM).
    @Cacheable(cacheNames = CacheConstant.SITE_CONFIG_CACHE,
            key = "'site=' + #request.site + '|' + #request.lang + '_' + #request.platform",
            unless = "#result == null")
    public ConfigData getSiteConfigCached(final LoadDataRequest request, final boolean isCacheDown) {
        return getSiteConfig(request, isCacheDown);
    }


    /**
     * Computes the complete site configuration data.
     * 
     * <p>This method gathers all necessary configuration data for a site including:
     * - Site information and title
     * - Available languages
     * - Platform data
     * - Categories
     * - Currency information
     * - Zones and countries
     * - Site properties</p>
     *
     * @param request The load data request containing site context, language(iso) code, platform link rewrite, and category(page) link rewrite.
     * @param isCacheDown Flag indicating if the cache is currently down.
     * @return ConfigData
     * @throws ResourceNotFoundException if the requested data is not found for the site.
     * 
     * @see #getSiteConfigCached(LoadDataRequest, boolean)
     */
    public ConfigData getSiteConfig(final LoadDataRequest request, final boolean isCacheDown) {

        List<Lang> langs = langService.getAllLanguages();
        Site site = siteInfoService.getSiteInfo(request.getSite(), isCacheDown);
        long platformId;
        long langId;

        if (request.getLang() != null) {
            langId = langs.stream()
                    .filter(lang -> lang.getIsoCode() != null && lang.getIsoCode().equalsIgnoreCase(request.getLang()))
                    .findFirst()
                    .map(Lang::getId)
                    .orElse(site.getId());
        } else {
            langId = site.getLangId();
        }

        SiteTitleData siteTitleData = siteTitleMapper.convert(site);
        SiteLang siteLang = isCacheDown
                ? siteLangRepository.getSiteLangBySiteIdAndLangId(site.getId(), langId)
                : siteLangRepository.getSiteLangBySiteIdAndLangIdCached(site.getId(), langId);

        if (siteLang != null) {
            siteTitleData.setTitle(siteLang.getTitle());
        }

        DefaultData defaultData = DefaultData.builder()
                .categoryId(site.getCategoryId())
                .langId(langId)
                .platformId(site.getPlatformId())
                .currencyId(site.getCurrencyId())
                .countryId(site.getCountryId())
                .build();

        List<Platform> platforms = platformService.getAllPlatformForSite(site.getId(), isCacheDown);

        if (request.getPlatform() == null) {
            platformId = site.getPlatformId();
        } else {
            platformId = platforms.stream()
                    .filter(p -> p.getLinkRewrite() != null && p.getLinkRewrite().equalsIgnoreCase(request.getPlatform()))
                    .findFirst()
                    .map(Platform::getId)
                    .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.RESOURCE_NOT_FOUND,
                            String.format("No platform with name %s registered for site %s",
                                    request.getPlatform(), request.getSite()))
                    );
        }

        List<CategoryAllData> categories = categoryService.getAllCategories(site.getId(), langId, platformId, isCacheDown);

        CurrencySite currencySite = isCacheDown
                ? currencySiteRepository.findByPkSiteId(site.getId())
                : currencySiteRepository.findByPkSiteIdCached(site.getId());

        List<Zone> zoneList = isCacheDown
                ? zoneRepository.findAllBySiteId(site.getId())
                : zoneRepository.findAllBySiteIdCached(site.getId());
        List<Country> countries = isCacheDown
                ? countryRepository.findByLangIdAndSiteId(langId, site.getId())
                : countryRepository.findByLangIdAndSiteIdCached(langId, site.getId());

        List<SiteProp> siteProps = siteInfoService.getSitePropList(site.getId(), platformId, isCacheDown);
        List<PropData> propData = siteProps.stream()
                .map(siteProp -> new PropData(siteProp.getName(),
                        placeholderResolver.resolve(siteProp.getValue()), siteProp.getGroupName()))
                .toList();

        List<PlatformData> platformData = platforms.stream()
                .map(platform -> platformDataMapper.convert(platform))
                .toList();

        return ConfigData.builder()
                .site(siteTitleData)
                .defaultData(defaultData)
                .lang(langs)
                .categories(categories)
                .zone(zoneList)
                .props(propData)
                .currency(currencySite.getCurrency())
                .countries(countries)
                .platformData(platformData)
                .build();
    }

}
