package org.hashtagcms.api.gateway;

import org.hashtagcms.api.service.BlogLatestService;
import org.hashtagcms.core.model.Site;
import org.hashtagcms.core.model.Theme;
import org.hashtagcms.core.repo.jparepos.LangRepository;
import org.hashtagcms.core.repo.jparepos.PlatformRepository;
import org.hashtagcms.core.repo.jparepos.SiteRepository;
import org.hashtagcms.core.repo.jparepos.ThemeRepository;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/** {@link ContentGateway} for a frontend in the same process as the API: the API's repositories and services. */
public class DatabaseContentGateway implements ContentGateway {

    private final SiteRepository siteRepository;
    private final ThemeRepository themeRepository;
    private final LangRepository langRepository;
    private final PlatformRepository platformRepository;
    private final BlogLatestService blogLatestService;
    private final DatabaseSites sites;

    public DatabaseContentGateway(SiteRepository siteRepository, ThemeRepository themeRepository,
                                  LangRepository langRepository, PlatformRepository platformRepository,
                                  BlogLatestService blogLatestService) {
        this.siteRepository = siteRepository;
        this.themeRepository = themeRepository;
        this.langRepository = langRepository;
        this.platformRepository = platformRepository;
        this.blogLatestService = blogLatestService;
        this.sites = new DatabaseSites(siteRepository);
    }

    @Override
    public Optional<SiteRef> siteByContext(String context) {
        if (context == null || context.isBlank()) return Optional.empty();
        return Optional.ofNullable(siteRepository.findByContext(context)).map(this::ref);
    }

    @Override
    public Optional<SiteRef> siteByDomain(String domain) {
        if (domain == null || domain.isBlank()) return Optional.empty();
        return Optional.ofNullable(siteRepository.findByDomain(domain)).map(this::ref);
    }

    @Override
    public Optional<SiteRef> siteByHost(String host) {
        String wanted = SiteHosts.normalize(host);
        if (wanted.isEmpty()) return Optional.empty();
        return liveSites().stream().filter(s -> wanted.equals(SiteHosts.normalize(s.getDomain())))
                .min(java.util.Comparator.comparing(Site::getId)).map(this::ref);
    }

    @Override
    public Optional<SiteRef> onlySite() {
        List<Site> all = liveSites();
        return all.size() == 1 ? Optional.of(ref(all.get(0))) : Optional.empty();
    }

    @Override
    public int siteCount() {
        return liveSites().size();
    }

    private List<Site> liveSites() {
        return siteRepository.findAll().stream().filter(s -> s.getDeletedAt() == null).toList();
    }

    /** Languages are global in the database, so the site is not needed. */
    @Override
    public boolean isLanguage(String site, String isoCode) {
        if (isoCode == null || isoCode.isBlank()) {
            return false;
        }
        org.hashtagcms.core.model.Lang lang = langRepository.findByIsoCodeCached(isoCode);
        if (lang == null) {
            return false;
        }
        // PHP LanguageResolver: only a language of this site is a language segment (/fr/... on an English-only site
        // is a category path). A site with no language linked yet takes any language, as the URL builder does.
        java.util.Set<Long> linked = siteLangIds(site);
        return linked.isEmpty() || linked.contains(lang.getId());
    }

    private org.hashtagcms.core.repo.jparepos.LangSiteRepository langSiteRepository;

    /** The site's language links, when the app has them (language segments are then the site's languages only). */
    public void setLangSiteRepository(org.hashtagcms.core.repo.jparepos.LangSiteRepository langSiteRepository) {
        this.langSiteRepository = langSiteRepository;
    }

    private record LangIds(java.util.Set<Long> ids, long until) {}

    private final java.util.Map<String, LangIds> siteLangs = new java.util.concurrent.ConcurrentHashMap<>();

    /** The ids of the site's linked languages, kept for a minute (asked on every request). */
    private java.util.Set<Long> siteLangIds(String site) {
        if (langSiteRepository == null) {
            return java.util.Set.of();
        }
        String context = sites.contextOrDefault(site);
        if (context == null || context.isBlank()) {
            return java.util.Set.of();
        }
        long now = System.currentTimeMillis();
        LangIds cached = siteLangs.get(context);
        if (cached != null && cached.until() > now) {
            return cached.ids();
        }
        Site s = siteRepository.findByContextCached(context);
        java.util.Set<Long> ids = new java.util.HashSet<>();
        if (s != null) {
            langSiteRepository.findByPkSiteIdAndDeletedAtIsNull(s.getId()).forEach(ls -> ids.add(ls.getPk().getLangId()));
        }
        siteLangs.put(context, new LangIds(ids, now + 60_000));
        return ids;
    }

    /** Platforms are global in the database, so the site is not needed. */
    @Override
    public boolean isPlatform(String site, String linkRewrite) {
        return linkRewrite != null && !linkRewrite.isBlank() && platformRepository.findByLinkRewriteCached(linkRewrite) != null;
    }

    @Override
    public List<Map<String, Object>> latestBlogs(String site, String lang, String platform, String category, int limit, int page) {
        return blogLatestService.latest(sites.contextOrDefault(site), lang, platform, category, limit, page);
    }

    @Override
    public Optional<Map<String, Object>> blogStory(String site, String lang, String category, String linkRewrite) {
        return blogLatestService.story(sites.contextOrDefault(site), lang, category, linkRewrite);
    }

    private SiteRef ref(Site site) {
        String directory = null;
        if (site.getThemeId() != null && themeRepository != null) {
            Theme theme = themeRepository.findThemeByIdCached(site.getThemeId());
            directory = theme != null ? theme.getDirectory() : null;
        }
        return new SiteRef(site.getId(), site.getContext(), directory);
    }
}
