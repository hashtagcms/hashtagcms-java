package org.hashtagcms.frontend.remote;

import lombok.extern.slf4j.Slf4j;
import org.hashtagcms.api.dto.ConfigData;
import org.hashtagcms.api.dto.ContentResponse;
import org.hashtagcms.api.dto.LangData;
import org.hashtagcms.api.dto.LoadDataRequest;
import org.hashtagcms.api.dto.PlatformData;
import org.hashtagcms.api.gateway.ContentGateway;
import org.hashtagcms.api.gateway.SiteRef;
import org.hashtagcms.api.spi.LoadDataProvider;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * {@link ContentGateway} for a frontend in {@code api} mode.
 *
 * <ul>
 *   <li>Languages and platforms are checked against the site config from the {@link LoadDataProvider} (the
 *       frontend's cached copy of {@code site-configs}), not the database. The lists are kept for a minute per site,
 *       since every request checks its first URL segments.</li>
 *   <li>A site is found by its context only. There is no lookup by domain: {@code htcms.frontend.domains} maps hosts
 *       to sites in {@code api} mode.</li>
 *   <li>Blog lists and stories come from {@code /public/sites/v1/blog/latests} and {@code .../blog/story}.</li>
 * </ul>
 */
@Slf4j
public class HttpContentGateway implements ContentGateway {

    private static final long SEGMENTS_TTL_MILLIS = 60_000;

    private final ApiClient api;
    private final LoadDataProvider loadDataProvider;
    private final String defaultSite;
    private final String defaultLang;
    private final String defaultPlatform;
    private final String defaultStoreId;
    private final LongSupplier clock;
    private final Map<String, Segments> segments = new ConcurrentHashMap<>();

    /** The languages and platforms of a site, and when to look them up again. */
    private record Segments(Set<String> langs, Set<String> platforms, long expiresAt) {
    }

    public HttpContentGateway(ApiClient api, LoadDataProvider loadDataProvider, String defaultSite, String defaultLang,
                              String defaultPlatform, String defaultStoreId) {
        this(api, loadDataProvider, defaultSite, defaultLang, defaultPlatform, defaultStoreId, System::currentTimeMillis);
    }

    HttpContentGateway(ApiClient api, LoadDataProvider loadDataProvider, String defaultSite, String defaultLang,
                       String defaultPlatform, String defaultStoreId, LongSupplier clock) {
        this.api = api;
        this.loadDataProvider = loadDataProvider;
        this.defaultSite = defaultSite == null ? "" : defaultSite.trim();
        this.defaultLang = defaultLang;
        this.defaultPlatform = defaultPlatform;
        this.defaultStoreId = defaultStoreId;
        this.clock = clock;
    }

    /**
     * The site's id from its config, and its theme directory from its home page (both cached copies), for the
     * theme's 404 page.
     */
    @Override
    public Optional<SiteRef> siteByContext(String context) {
        String site = site(context);
        if (site == null) return Optional.empty();
        ConfigData config = config(site);
        if (config == null) return Optional.empty();
        Long id = config.getSite() != null ? config.getSite().getId() : null;
        String directory = null;
        try {
            ContentResponse home = loadDataProvider.loadData(LoadDataRequest.builder()
                    .site(site).lang(defaultLang).platform(defaultPlatform).category("/").storeId(defaultStoreId)
                    .build(), List.of(), new LinkedHashMap<>(), false);
            if (home != null && home.getMetaData() != null && home.getMetaData().getTheme() != null) {
                directory = home.getMetaData().getTheme().getDirectory();
            }
        } catch (Exception e) {
            log.debug("[frontend] no theme for site '{}': {}", site, e.getMessage());
        }
        return Optional.of(new SiteRef(id, site, directory));
    }

    /** Always empty: in {@code api} mode hosts are mapped to sites by {@code htcms.frontend.domains}. */
    @Override
    public Optional<SiteRef> siteByDomain(String domain) {
        return Optional.empty();
    }

    @Override
    public boolean isLanguage(String site, String isoCode) {
        if (isoCode == null || isoCode.isBlank()) return false;
        Segments s = segments(site);
        return s != null && s.langs().contains(isoCode.trim().toLowerCase(Locale.ROOT));
    }

    @Override
    public boolean isPlatform(String site, String linkRewrite) {
        if (linkRewrite == null || linkRewrite.isBlank()) return false;
        Segments s = segments(site);
        return s != null && s.platforms().contains(linkRewrite.trim().toLowerCase(Locale.ROOT));
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> latestBlogs(String site, String lang, String platform, String category, int limit, int page) {
        Map<String, Object> query = new LinkedHashMap<>();
        query.put("site", site(site));
        query.put("lang", lang);
        query.put("platform", platform);
        query.put("category", category);
        query.put("limit", limit);
        query.put("page", page);
        ApiClient.Response response = api.get(ApiClient.BLOG_LATESTS, query, null);
        if (!response.ok()) {
            throw new IllegalStateException("The API answered " + response.status() + " for the blog list: " + response.body());
        }
        Object rows = api.readTree(response);
        return rows instanceof List<?> list ? (List<Map<String, Object>>) list : List.of();
    }

    @Override
    @SuppressWarnings("unchecked")
    public Optional<Map<String, Object>> blogStory(String site, String lang, String category, String linkRewrite) {
        if (linkRewrite == null || linkRewrite.isBlank()) return Optional.empty();
        Map<String, Object> query = new LinkedHashMap<>();
        query.put("site", site(site));
        query.put("lang", lang);
        query.put("category", category);
        query.put("link_rewrite", linkRewrite);
        ApiClient.Response response = api.get(ApiClient.BLOG_STORY, query, null);
        if (response.status() == 404) return Optional.empty();
        if (!response.ok()) {
            throw new IllegalStateException("The API answered " + response.status() + " for the blog story: " + response.body());
        }
        Object row = api.readTree(response);
        return row instanceof Map<?, ?> map ? Optional.of((Map<String, Object>) map) : Optional.empty();
    }

    private Segments segments(String context) {
        String site = site(context);
        if (site == null) return null;
        long now = clock.getAsLong();
        Segments known = segments.get(site);
        if (known != null && known.expiresAt() > now) return known;
        ConfigData config = config(site);
        if (config == null) return known; // keep the last lists while the API is unreachable
        Set<String> langs = new HashSet<>();
        if (config.getLang() != null) {
            for (LangData l : config.getLang()) {
                if (l.getIsoCode() != null) langs.add(l.getIsoCode().toLowerCase(Locale.ROOT));
            }
        }
        Set<String> platforms = new HashSet<>();
        if (config.getPlatformData() != null) {
            for (PlatformData p : config.getPlatformData()) {
                if (p.getLinkRewrite() != null) platforms.add(p.getLinkRewrite().toLowerCase(Locale.ROOT));
            }
        }
        Segments fresh = new Segments(Set.copyOf(langs), Set.copyOf(platforms), now + SEGMENTS_TTL_MILLIS);
        segments.put(site, fresh);
        return fresh;
    }

    private ConfigData config(String site) {
        try {
            return loadDataProvider.getSiteConfig(LoadDataRequest.builder().site(site).build(), false);
        } catch (RuntimeException e) {
            log.debug("[frontend] site config of '{}' not loaded: {}", site, e.getMessage());
            return null;
        }
    }

    /** The context, or {@code htcms.frontend.site} when it is blank; null when both are. */
    private String site(String context) {
        if (context != null && !context.isBlank()) return context.trim();
        return defaultSite.isEmpty() ? null : defaultSite;
    }
}
