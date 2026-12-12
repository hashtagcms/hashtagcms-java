package org.hashtagcms.api.service;

import jakarta.servlet.http.HttpServletRequest;
import org.hashtagcms.api.dto.AlternateLink;
import org.hashtagcms.core.model.Category;
import org.hashtagcms.core.model.Lang;
import org.hashtagcms.core.model.Platform;
import org.hashtagcms.core.model.Site;
import org.hashtagcms.core.model.SiteProp;
import org.hashtagcms.core.repo.jparepos.CategoryRepository;
import org.hashtagcms.core.repo.jparepos.LangRepository;
import org.hashtagcms.core.repo.jparepos.LangSiteRepository;
import org.hashtagcms.core.repo.jparepos.SitePropRepository;
import org.hashtagcms.support.web.CanonicalUrl;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * The load-data API's {@code meta.canonicalUrl} and {@code meta.alternates} (PHP {@code DataLoader::canonicalFor}),
 * built with {@link CanonicalUrl} from the site's languages, platforms, defaults and its {@code canonical_base} prop.
 */
@Service
public class CanonicalUrlService {

    /** The canonical URL and the hreflang links of one page. */
    public record Canonical(String canonicalUrl, List<AlternateLink> alternates) {}

    @Autowired
    private LangRepository langRepository;

    @Autowired(required = false)
    private LangSiteRepository langSiteRepository;

    @Autowired
    private PlatformService platformService;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private SitePropRepository sitePropRepository;

    /** {@code htcms.seo.hreflang}: hreflang links on (default) or off. */
    @org.springframework.beans.factory.annotation.Value("${htcms.seo.hreflang:true}")
    private boolean hreflang = true;

    /**
     * The canonical URL and alternates of {@code pagePath} in {@code lang} on {@code platform}. A canonical URL set in
     * the admin ({@code override}) wins, and then there are no alternates.
     */
    public Canonical canonicalFor(Site site, String lang, String platform, String pagePath, String override, boolean isCacheDown) {
        CanonicalUrl builder = builderFor(site, isCacheDown);
        String o = override == null ? "" : override.trim();
        if (!o.isEmpty()) {
            String url = o.matches("^[a-zA-Z][a-zA-Z0-9+.-]*://.*") ? o : builder.base() + "/" + o.replaceAll("^/+", "");
            return new Canonical(url, List.of());
        }
        return new Canonical(builder.url(lang, platform, pagePath),
                hreflang ? builder.alternates(platform, pagePath, null) : List.of());
    }

    /** The URL builder for a site, with the current request (if any) for the base. */
    public CanonicalUrl builderFor(Site site, boolean isCacheDown) {
        List<Lang> all = langRepository.findAll();
        Set<Long> linked = new HashSet<>();
        if (langSiteRepository != null) {
            langSiteRepository.findByPkSiteIdAndDeletedAtIsNull(site.getId()).forEach(ls -> linked.add(ls.getPk().getLangId()));
        }
        List<String> langCodes = new ArrayList<>();
        all.stream().filter(l -> l.getId() != null && (linked.isEmpty() || linked.contains(l.getId())))
                .sorted(Comparator.comparing(Lang::getId)).forEach(l -> langCodes.add(l.getIsoCode()));
        String defaultLang = all.stream().filter(l -> Objects.equals(l.getId(), site.getLangId()))
                .map(Lang::getIsoCode).findFirst().orElse("");

        List<Platform> platforms;
        try {
            platforms = platformService.getAllPlatformForSite(site.getId(), isCacheDown);
        } catch (RuntimeException none) {
            platforms = List.of();
        }
        List<String> platformCodes = new ArrayList<>();
        String defaultPlatform = "";
        for (Platform p : platforms) {
            platformCodes.add(p.getLinkRewrite());
            if (Objects.equals(p.getId(), site.getPlatformId())) {
                defaultPlatform = p.getLinkRewrite();
            }
        }
        String defaultCategory = site.getCategoryId() == null ? "" : categoryRepository.findById(site.getCategoryId())
                .map(Category::getLinkRewrite).orElse("");

        return new CanonicalUrl(CanonicalUrl.baseFor(site.getDomain(), canonicalBase(site), currentRequest()),
                defaultLang, defaultPlatform, langCodes, platformCodes, defaultCategory);
    }

    /** The site's {@code canonical_base} prop (public or not; the default platform's first), or null. */
    public String canonicalBase(Site site) {
        SiteProp found = null;
        for (SiteProp p : sitePropRepository.findBySiteId(site.getId())) {
            if (CanonicalUrl.BASE_PROP.equals(p.getName())) {
                if (found == null || Objects.equals(p.getPlatformId(), site.getPlatformId())) {
                    found = p;
                }
            }
        }
        return found != null ? found.getValue() : null;
    }

    private static HttpServletRequest currentRequest() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes sra) {
            return sra.getRequest();
        }
        return null;
    }
}
