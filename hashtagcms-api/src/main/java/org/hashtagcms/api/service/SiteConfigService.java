package org.hashtagcms.api.service;

import org.hashtagcms.api.dto.*;
import org.hashtagcms.api.mappers.PlatformDataMapper;
import org.hashtagcms.api.mappers.SiteTitleMapper;
import org.hashtagcms.support.CacheConstant;
import org.hashtagcms.support.exceptions.ErrorCode;
import org.hashtagcms.support.exceptions.ResourceNotFoundException;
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

    @Autowired(required = false)
    private org.hashtagcms.core.repo.jparepos.LangSiteRepository langSiteRepository;

    @Autowired(required = false)
    private CanonicalUrlService canonicalUrlService;

    @Autowired(required = false)
    private org.hashtagcms.core.repo.jparepos.FestivalRepository festivalRepository;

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

    @Autowired(required = false)
    private org.hashtagcms.core.repo.jparepos.CountryLangRepository countryLangRepository;

    @Autowired
    private org.hashtagcms.api.mappers.LangDataMapper langDataMapper;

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
    private org.hashtagcms.support.util.PlaceholderResolver placeholderResolver;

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
                // PHP: the site's default language (not the requested one), which the canonical URL leaves out.
                .langId(site.getLangId() != null ? site.getLangId() : langId)
                .platformId(site.getPlatformId())
                .currencyId(site.getCurrencyId())
                .countryId(site.getCountryId())
                .themeId(site.getThemeId() == null ? 0 : site.getThemeId())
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

        List<CurrencySite> currencySites = isCacheDown
                ? currencySiteRepository.findAllByPkSiteId(site.getId())
                : currencySiteRepository.findAllByPkSiteIdCached(site.getId());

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

        // The canonical URL base (site prop canonical_base) is part of the config even when it is not public, as in PHP,
        // where the site config carries every prop: the frontend builds its canonical links from it.
        if (canonicalUrlService != null && propData.stream().noneMatch(pd -> org.hashtagcms.support.web.CanonicalUrl.BASE_PROP.equals(pd.getName()))) {
            String canonicalBase = canonicalUrlService.canonicalBase(site);
            if (canonicalBase != null && !canonicalBase.isBlank()) {
                propData = new java.util.ArrayList<>(propData);
                propData.add(new PropData(org.hashtagcms.support.web.CanonicalUrl.BASE_PROP, canonicalBase, "seo"));
            }
        }

        List<PlatformData> platformData = platforms.stream()
                .map(platform -> platformDataMapper.convert(platform))
                .toList();

        // PHP: defaultData.category is the site's default category.
        categories.stream().filter(c -> c.getId() != null && site.getCategoryId() != null && c.getId().equals(site.getCategoryId()))
                .findFirst().ifPresent(defaultData::setCategory);

        return ConfigData.builder()
                .site(siteTitleData)
                .defaultData(defaultData)
                .lang(siteLanguages(langs, site.getId()).stream().map(langDataMapper::convert).toList())
                .categories(categories)
                .zone(zoneList.stream().map(SiteConfigService::zoneData).toList())
                .props(propData)
                .currencies(currencySites.stream().map(SiteConfigService::currencyData)
                        .filter(java.util.Objects::nonNull).toList())
                .countries(countryData(countries, langId))
                .platformData(platformData)
                .festivals(festivals(site.getId()))
                .build();
    }


    /**
     * The site's languages (PHP {@code $siteData->language}: lang_site), by id; every language when none is linked.
     * They drive the language switcher and the hreflang links, so a language the site does not offer is left out.
     */
    private List<Lang> siteLanguages(List<Lang> all, Long siteId) {
        if (langSiteRepository == null || siteId == null) {
            return all;
        }
        java.util.Set<Long> linked = new java.util.HashSet<>();
        langSiteRepository.findByPkSiteIdAndDeletedAtIsNull(siteId).forEach(ls -> linked.add(ls.getPk().getLangId()));
        if (linked.isEmpty()) {
            return all;
        }
        return all.stream().filter(l -> l.getId() != null && linked.contains(l.getId()))
                .sorted(java.util.Comparator.comparing(Lang::getId)).toList();
    }

    /** PHP {@code ZoneResource}. */
    static ZoneData zoneData(Zone zone) {
        return ZoneData.builder().id(zone.getId()).name(zone.getName()).build();
    }

    /** PHP {@code CurrencyResource}: the currency plus the site's rate and markup from {@code currency_site}. */
    static CurrencyData currencyData(CurrencySite currencySite) {
        if (currencySite == null || currencySite.getCurrency() == null) return null;
        Currency c = currencySite.getCurrency();
        return CurrencyData.builder()
                .id(c.getId()).name(c.getName()).isoCode(c.getIsoCode()).isoCodeNum(c.getIsoCodeNum())
                .sign(c.getSign()).blank(c.getBlank()).format(c.getFormat()).decimals(c.getDecimals())
                .conversionRate(c.getConversionRate())
                .conversionRateForSite(currencySite.getConversionRate() != null ? currencySite.getConversionRate().doubleValue() : null)
                .markup(currencySite.getMarkup())
                .markupType(currencySite.getMarkupType())
                .build();
    }

    /** PHP {@code CountryResource}: each country with its name in the given language. */
    List<CountryData> countryData(List<Country> countries, long langId) {
        java.util.Map<Long, String> names = new java.util.HashMap<>();
        if (countryLangRepository != null && !countries.isEmpty()) {
            for (CountryLang cl : countryLangRepository.findByCountryLangIdLangId(langId)) {
                if (cl.getCountryLangId() != null) names.put(cl.getCountryLangId().getCountryId(), cl.getName());
            }
        }
        return countries.stream().map(c -> CountryData.builder()
                .id(c.getId())
                .name(names.get(c.getId()))
                .zoneId(c.getZone() != null ? c.getZone().getId() : null)
                .currencyId(c.getCurrency() != null ? c.getCurrency().getId() : null)
                .isoCode(c.getIsoCode())
                .callPrefix(c.getCallPrefix())
                .containsStates(c.getContainsStates())
                .needIdentificationNumber(c.getNeedIdentificationNumber())
                .needZipCode(c.getNeedZipCode())
                .zipCodeFormat(c.getZipCodeFormat())
                .displayTaxLabel(c.getDisplayTaxLabel())
                .build()).toList();
    }

    /** The site's festivals showing today, in PHP's {@code FestivalResource} shape. */
    List<java.util.Map<String, Object>> festivals(Long siteId) {
        if (festivalRepository == null || siteId == null) return List.of();
        java.util.Date today = java.sql.Timestamp.valueOf(java.time.LocalDate.now().atStartOfDay());
        return festivalRepository.findShowing(siteId, today).stream().map(SiteConfigService::festivalView).toList();
    }

    /** PHP {@code FestivalResource::toArray}. */
    static java.util.Map<String, Object> festivalView(org.hashtagcms.core.model.Festival f) {
        java.util.Map<String, Object> attributes = new java.util.LinkedHashMap<>();
        attributes.put("background", f.getBackground());
        attributes.put("speed", f.getSpeed());
        attributes.put("mode", f.getPlayMode());
        attributes.put("autoplay", isOne(f.getAutoplay()));
        attributes.put("loop", isOne(f.getLoop()));
        attributes.put("controls", isOne(f.getControls()));
        attributes.put("hover", isOne(f.getHover()));
        attributes.put("direction", f.getDirection());
        java.util.Map<String, Object> styles = new java.util.LinkedHashMap<>();
        styles.put("width", f.getWidth());
        styles.put("height", f.getHeight());
        styles.put("position", f.getPositionCss());
        styles.put("top", f.getTop());
        styles.put("left", f.getLeft());
        styles.put("zIndex", f.getZIndex());
        java.util.Map<String, Object> view = new java.util.LinkedHashMap<>();
        view.put("id", f.getId());
        view.put("name", f.getName());
        view.put("image", f.getImage());
        view.put("bodyCss", f.getBodyCss());
        view.put("lottie", f.getLottie());
        view.put("lottieAttributes", attributes);
        view.put("lottieStyles", styles);
        view.put("lottieHideOnComplete", isOne(f.getHideOnComplete()));
        view.put("startDate", dateTime(f.getStartDate()));
        view.put("endDate", dateTime(f.getEndDate()));
        view.put("position", f.getPosition());
        view.put("extra", f.getExtra());
        return view;
    }

    /** The column's value as PHP's resource gives it from MySQL/PostgreSQL: {@code 2026-12-08 00:00:00}. */
    private static String dateTime(java.util.Date value) {
        if (value == null) return null;
        return java.time.LocalDateTime.ofInstant(value.toInstant(), java.time.ZoneId.systemDefault())
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
    }

    private static boolean isOne(Integer value) {
        return value != null && value == 1;
    }
}
