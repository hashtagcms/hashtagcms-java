package org.hashtagcms.support.web;

import jakarta.servlet.http.HttpServletRequest;
import org.hashtagcms.api.dto.SitemapData;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Turns {@link SitemapData} into a sitemap.xml document (PHP {@code SitemapXml}). Each address comes from
 * {@link CanonicalUrl}, so the sitemap lists exactly the URLs the pages name as canonical; with more than one language,
 * each entry also carries its xhtml:link hreflang alternates and an x-default.
 */
public final class SitemapXml {

    private SitemapXml() {
    }

    public static String render(SitemapData data, HttpServletRequest request, boolean hreflang) {
        CanonicalUrl builder = new CanonicalUrl(
                CanonicalUrl.baseFor(data.getDomain(), data.getCanonicalBase(), request),
                nz(data.getDefaultLang()), nz(data.getDefaultPlatform()),
                data.getLangs() == null ? List.of() : data.getLangs(),
                data.getPlatforms() == null ? List.of() : data.getPlatforms(),
                nz(data.getDefaultCategory()));
        String defaultLang = builder.defaultLang();

        StringBuilder out = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
                .append("<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\" xmlns:xhtml=\"http://www.w3.org/1999/xhtml\">\n");
        if (data.getUrls() != null) {
            for (SitemapData.Url entry : data.getUrls()) {
                List<String> langs = entry.getLangs() == null ? List.of() : entry.getLangs();
                String platform = nz(entry.getPlatform());
                String path = nz(entry.getPath());
                Map<String, String> alternates = new LinkedHashMap<>();
                if (hreflang && langs.size() > 1) {
                    for (String l : langs) {
                        alternates.put(l, builder.url(l, platform, path, null));
                    }
                    alternates.put("x-default", builder.url(langs.contains(defaultLang) ? defaultLang : langs.get(0), platform, path, null));
                }
                for (String lang : langs) {
                    out.append("  <url>\n    <loc>").append(e(builder.url(lang, platform, path, null))).append("</loc>\n");
                    if (entry.getLastmod() != null && !entry.getLastmod().isBlank()) {
                        out.append("    <lastmod>").append(e(entry.getLastmod())).append("</lastmod>\n");
                    }
                    alternates.forEach((hl, href) -> out.append("    <xhtml:link rel=\"alternate\" hreflang=\"").append(e(hl))
                            .append("\" href=\"").append(e(href)).append("\"/>\n"));
                    out.append("  </url>\n");
                }
            }
        }
        return out.append("</urlset>\n").toString();
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    private static String e(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&apos;");
    }
}
