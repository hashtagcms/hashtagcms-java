package org.hashtagcms.api.service;

import org.hashtagcms.api.dto.SitemapData;
import org.hashtagcms.core.model.Category;
import org.hashtagcms.core.model.Lang;
import org.hashtagcms.core.model.Platform;
import org.hashtagcms.core.model.Site;
import org.hashtagcms.core.repo.GenericQueryRepository;
import org.hashtagcms.core.repo.jparepos.CategoryRepository;
import org.hashtagcms.core.repo.jparepos.LangRepository;
import org.hashtagcms.core.repo.jparepos.LangSiteRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * What a site's sitemap lists (PHP {@code SitemapLoader}): every published category linked to the site, on each
 * platform it is linked to, and every published page (category/page) under one of them. Left out: anything that needs
 * a login, is hidden from listings ({@code exclude_in_listing}), is outside its publish_at/expire_at window or is
 * deleted; a category whose URL pattern needs a value ({@code {link_rewrite}} without "?"); and, per language, a row
 * with no text in that language or whose meta robots says noindex. Kept for {@code htcms.seo.sitemap-cache-ttl}.
 */
@Service
public class SitemapService {

    /** The sitemap protocol's limit for one file. */
    public static final int MAX_URLS = 50_000;

    private static final Pattern NEEDS_VALUE = Pattern.compile("\\{[^}?]+}");

    @Autowired
    private GenericQueryRepository queries;

    @Autowired
    private LangRepository langRepository;

    @Autowired(required = false)
    private LangSiteRepository langSiteRepository;

    @Autowired
    private PlatformService platformService;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private CanonicalUrlService canonicalUrlService;

    /** {@code htcms.seo.sitemap-cache-ttl}: how long the data is kept, as a duration (0 = built on every request). */
    private java.time.Duration cacheTtl = java.time.Duration.ofMinutes(60);

    /** Read as text and parsed here, so "60m" also works where the CLI's conversion service only knows ISO-8601. */
    @Value("${htcms.seo.sitemap-cache-ttl:60m}")
    void setCacheTtl(String ttl) {
        this.cacheTtl = org.springframework.boot.convert.DurationStyle.detectAndParse(ttl.trim());
    }

    private record Cached(SitemapData data, long until) {}

    private final Map<Long, Cached> cache = new ConcurrentHashMap<>();

    /** The site's sitemap data, from the cache unless {@code isCacheDown}. */
    public SitemapData load(Site site, boolean isCacheDown) {
        long now = System.currentTimeMillis();
        Cached c = cache.get(site.getId());
        if (!isCacheDown && c != null && c.until() > now) {
            return c.data();
        }
        SitemapData data = build(site, isCacheDown);
        if (!cacheTtl.isZero() && !cacheTtl.isNegative()) {
            cache.put(site.getId(), new Cached(data, now + cacheTtl.toMillis()));
        }
        return data;
    }

    /** Forget every cached sitemap; any change saved in the admin does it. */
    @org.springframework.context.event.EventListener(org.hashtagcms.core.event.CmsDataChanged.class)
    public void clear() {
        cache.clear();
    }

    SitemapData build(Site site, boolean isCacheDown) {
        // The site's languages in id order (every language when none is linked, as the canonical builder does).
        Set<Long> linked = new HashSet<>();
        if (langSiteRepository != null) {
            langSiteRepository.findByPkSiteIdAndDeletedAtIsNull(site.getId()).forEach(ls -> linked.add(ls.getPk().getLangId()));
        }
        Map<Long, String> langs = new LinkedHashMap<>();
        langRepository.findAll().stream().filter(l -> l.getId() != null && (linked.isEmpty() || linked.contains(l.getId())))
                .sorted(Comparator.comparing(Lang::getId)).forEach(l -> langs.put(l.getId(), l.getIsoCode()));
        String defaultLang = langRepository.findAll().stream().filter(l -> Objects.equals(l.getId(), site.getLangId()))
                .map(Lang::getIsoCode).findFirst().orElse("");

        Map<Long, String> platforms = new LinkedHashMap<>();
        String defaultPlatform = "";
        List<Platform> sitePlatforms;
        try {
            sitePlatforms = platformService.getAllPlatformForSite(site.getId(), isCacheDown);
        } catch (RuntimeException none) {
            sitePlatforms = List.of();
        }
        for (Platform p : sitePlatforms) {
            platforms.put(p.getId(), p.getLinkRewrite());
            if (Objects.equals(p.getId(), site.getPlatformId())) {
                defaultPlatform = p.getLinkRewrite();
            }
        }
        String defaultCategory = site.getCategoryId() == null ? "" : categoryRepository.findById(site.getCategoryId())
                .map(Category::getLinkRewrite).orElse("");

        Map<String, SitemapData.Url> urls = new LinkedHashMap<>();
        if (!platforms.isEmpty() && !langs.isEmpty()) {
            LocalDateTime now = LocalDateTime.now();
            List<Map<String, Object>> categories = queries.runQuery(
                    "select c.id as id, c.link_rewrite as link_rewrite, c.link_rewrite_pattern as link_rewrite_pattern,"
                            + " c.updated_at as updated_at, c.publish_at as publish_at, c.expire_at as expire_at,"
                            + " cs.platform_id as platform_id, cs.exclude_in_listing as exclude_in_listing"
                            + " from category_site cs join categories c on c.id = cs.category_id"
                            + " where cs.site_id = :siteId and cs.deleted_at is null and c.deleted_at is null"
                            + " and c.publish_status = 1 and c.required_login = 0 and cs.platform_id in (:platformIds)"
                            + " order by cs.position, c.id",
                    Map.of("siteId", site.getId(), "platformIds", new ArrayList<>(platforms.keySet())));
            categories = categories.stream().filter(r -> live(r, now)).toList();

            Map<Long, List<String>> categoryLangs = indexableLangs("category_langs", "category_id",
                    categories.stream().map(r -> num(r.get("id"))).distinct().toList(), langs);
            Map<Long, Map<Long, String>> platformsOfCategory = new LinkedHashMap<>();
            for (Map<String, Object> r : categories) {
                long id = num(r.get("id"));
                long platformId = num(r.get("platform_id"));
                platformsOfCategory.computeIfAbsent(id, k -> new LinkedHashMap<>()).put(platformId, str(r.get("link_rewrite")));
                if (num(r.get("exclude_in_listing")) == 1 || needsValue(str(r.get("link_rewrite_pattern")))) {
                    continue;
                }
                add(urls, platforms.get(platformId), str(r.get("link_rewrite")), categoryLangs.get(id), r.get("updated_at"));
            }

            if (!platformsOfCategory.isEmpty()) {
                List<Map<String, Object>> pages = queries.runQuery(
                        "select p.id as id, p.category_id as category_id, p.platform_id as platform_id,"
                                + " p.link_rewrite as link_rewrite, p.updated_at as updated_at, p.publish_at as publish_at,"
                                + " p.expire_at as expire_at from pages p"
                                + " where p.site_id = :siteId and p.category_id in (:categoryIds) and p.deleted_at is null"
                                + " and p.publish_status = 1 and p.required_login = 0"
                                + " and (p.exclude_in_listing is null or p.exclude_in_listing = 0)"
                                + " and p.link_rewrite is not null and p.link_rewrite <> ''"
                                + " order by p.category_id, p.position, p.id",
                        Map.of("siteId", site.getId(), "categoryIds", new ArrayList<>(platformsOfCategory.keySet())));
                pages = pages.stream().filter(r -> live(r, now)).toList();
                Map<Long, List<String>> pageLangs = indexableLangs("page_langs", "page_id",
                        pages.stream().map(r -> num(r.get("id"))).toList(), langs);
                for (Map<String, Object> p : pages) {
                    Map<Long, String> on = platformsOfCategory.get(num(p.get("category_id")));
                    if (on == null) {
                        continue;
                    }
                    Object pagePlatform = p.get("platform_id");
                    for (Map.Entry<Long, String> e : on.entrySet()) {
                        if (pagePlatform != null && num(pagePlatform) != e.getKey()) {
                            continue;
                        }
                        String path = trimSlashes(e.getValue()) + "/" + str(p.get("link_rewrite"));
                        add(urls, platforms.get(e.getKey()), path, pageLangs.get(num(p.get("id"))), p.get("updated_at"));
                    }
                }
            }
        }

        return SitemapData.builder()
                .domain(site.getDomain())
                .canonicalBase(canonicalUrlService.canonicalBase(site))
                .defaultLang(defaultLang)
                .defaultPlatform(defaultPlatform)
                .defaultCategory(defaultCategory)
                .langs(new ArrayList<>(langs.values()))
                .platforms(new ArrayList<>(platforms.values()))
                .urls(new ArrayList<>(urls.values()))
                .build();
    }

    /** True for a URL pattern with a required value, such as {@code {link_rewrite}} (but not {@code {link_rewrite?}}). */
    public static boolean needsValue(String pattern) {
        return pattern != null && NEEDS_VALUE.matcher(pattern).find();
    }

    private Map<Long, List<String>> indexableLangs(String table, String key, List<Long> ids, Map<Long, String> langs) {
        Map<Long, List<String>> out = new HashMap<>();
        if (ids.isEmpty() || langs.isEmpty()) {
            return out;
        }
        List<Map<String, Object>> rows = queries.runQuery("select " + key + " as owner_id, lang_id as lang_id,"
                        + " meta_robots as meta_robots from " + table
                        + " where " + key + " in (:ids) and lang_id in (:langIds) and deleted_at is null",
                Map.of("ids", ids, "langIds", new ArrayList<>(langs.keySet())));
        Map<Long, Set<Long>> found = new HashMap<>();
        for (Map<String, Object> r : rows) {
            if (str(r.get("meta_robots")).toLowerCase(Locale.ROOT).contains("noindex")) {
                continue;
            }
            found.computeIfAbsent(num(r.get("owner_id")), k -> new HashSet<>()).add(num(r.get("lang_id")));
        }
        found.forEach((id, langIds) -> {
            List<String> ordered = new ArrayList<>();
            langs.forEach((langId, iso) -> {
                if (langIds.contains(langId)) {
                    ordered.add(iso);
                }
            });
            out.put(id, ordered);
        });
        return out;
    }

    private static void add(Map<String, SitemapData.Url> urls, String platform, String path, List<String> langs, Object updatedAt) {
        if (platform == null || langs == null || langs.isEmpty() || urls.size() >= MAX_URLS) {
            return;
        }
        String p = trimSlashes(path == null ? "" : path.replaceAll("/{2,}", "/"));
        String lastmod = day(updatedAt);
        SitemapData.Url existing = urls.get(platform + "|" + p);
        if (existing != null) {   // the same address twice: merge
            LinkedHashSet<String> merged = new LinkedHashSet<>(existing.getLangs());
            merged.addAll(langs);
            existing.setLangs(new ArrayList<>(merged));
            if (lastmod != null && (existing.getLastmod() == null || lastmod.compareTo(existing.getLastmod()) > 0)) {
                existing.setLastmod(lastmod);
            }
            return;
        }
        urls.put(platform + "|" + p, new SitemapData.Url(platform, p, new ArrayList<>(langs), lastmod));
    }

    private static boolean live(Map<String, Object> row, LocalDateTime now) {
        LocalDateTime publishAt = time(row.get("publish_at"));
        LocalDateTime expireAt = time(row.get("expire_at"));
        return (publishAt == null || !publishAt.isAfter(now)) && (expireAt == null || expireAt.isAfter(now));
    }

    static LocalDateTime time(Object v) {
        if (v == null) return null;
        if (v instanceof LocalDateTime t) return t;
        if (v instanceof java.sql.Timestamp t) return t.toLocalDateTime();
        if (v instanceof java.util.Date d) return new java.sql.Timestamp(d.getTime()).toLocalDateTime();
        if (v instanceof OffsetDateTime o) return o.toLocalDateTime();
        if (v instanceof java.time.Instant i) return LocalDateTime.ofInstant(i, java.time.ZoneId.systemDefault());
        String s = v.toString().trim();
        if (s.isEmpty()) return null;
        if (s.matches("\\d{10,}")) {   // epoch milliseconds (SQLite)
            return LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(Long.parseLong(s)), java.time.ZoneId.systemDefault());
        }
        try {
            String iso = s.replace(' ', 'T');
            return LocalDateTime.parse(iso.length() > 19 ? iso.substring(0, 19) : iso.length() == 10 ? iso + "T00:00:00" : iso);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String day(Object v) {
        LocalDateTime t = time(v);
        return t == null ? null : t.format(DateTimeFormatter.ISO_LOCAL_DATE);
    }

    private static long num(Object v) {
        if (v instanceof Number n) return n.longValue();
        if (v instanceof Boolean b) return b ? 1 : 0;
        try {
            return v == null ? 0 : Long.parseLong(v.toString().trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static String str(Object v) {
        return v == null ? "" : v.toString();
    }

    private static String trimSlashes(String s) {
        return s.replaceAll("^/+", "").replaceAll("/+$", "");
    }
}
