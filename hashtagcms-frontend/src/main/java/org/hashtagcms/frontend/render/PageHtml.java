package org.hashtagcms.frontend.render;

import org.hashtagcms.api.dto.ContentResponse;
import org.hashtagcms.api.dto.Html;
import org.hashtagcms.api.dto.HtmlContent;
import org.hashtagcms.api.dto.Links;
import org.hashtagcms.api.dto.ThemeData;
import org.hashtagcms.support.util.AssetPaths;

import java.util.ArrayList;
import java.util.List;

/**
 * A page's theme and extra HTML, ready for the frontend to fill with its own asset paths.
 *
 * <p>Both APIs (PHP's {@code DataLoader::getHtmlMetaData}, and the Java one built the same way) send the theme's
 * head, footer and skeleton in {@code meta.theme} with the asset placeholders filled in with the API's own asset
 * path, and repeat the theme's head and footer in {@code html.head.headerContent} and {@code html.body.footer}, after
 * a generator tag and before the category's and the SEO module's HTML. This reads that answer without changing it
 * (it may be a cached object):</p>
 *
 * <ul>
 *   <li>the extras are what follows the theme's own HTML, so nothing is added twice;</li>
 *   <li>the API's asset paths go back to placeholders, so the frontend serves its own copy of the theme's assets.
 *       The API's asset folder is the first of the candidates found in the HTML, with the default favicon's folder
 *       ({@code <folder>/img/favicon.png} in {@code html.head.links}) tried first.</li>
 * </ul>
 *
 * <p>An answer that sends only the extras in {@code html} (older Java APIs) and the placeholders unfilled reads the
 * same way.</p>
 *
 * @param themeHead    the theme's head HTML
 * @param themeFooter  the theme's footer HTML
 * @param skeleton     the theme's skeleton
 * @param headExtras   the category's and SEO module's head HTML
 * @param footerExtras the category's and SEO module's footer HTML
 */
public record PageHtml(String themeHead, String themeFooter, String skeleton, String headExtras, String footerExtras) {

    /**
     * The start of the generator tag both APIs put first in the head HTML (any content: {@code HashtagCMS (...)} now,
     * {@code #CMS (...)} from an API before PHP 3.1.4).
     */
    static final String GENERATOR = "<meta name=\"generator\" content=\"";

    private static final String DEFAULT_FAVICON = "/img/favicon.png";

    /**
     * @param page       the page data
     * @param candidates asset folders the API may have filled the paths with, without the theme directory's
     *                   trailing slash, for example {@code /assets/hashtagcms/fe/modern}; blanks are skipped
     */
    public static PageHtml of(ContentResponse page, List<String> candidates) {
        ThemeData theme = page != null && page.getMetaData() != null ? page.getMetaData().getTheme() : null;
        String themeHead = theme == null ? "" : nullToEmpty(theme.getHeaderContent());
        String themeFooter = theme == null ? "" : nullToEmpty(theme.getFooterContent());
        String skeleton = theme == null ? "" : nullToEmpty(theme.getSkeleton());
        Html html = page == null ? null : page.getHtml();

        String head = join(html != null && html.getHead() != null ? html.getHead().getHeaderContent() : null);
        if (head.startsWith(GENERATOR)) {
            int end = head.indexOf('>');
            head = end < 0 ? "" : head.substring(end + 1);
        }
        String footer = join(html != null && html.getBody() != null && html.getBody().getBodyFooter() != null
                ? html.getBody().getBodyFooter().getFooterContent() : null);
        String headExtras = after(head, themeHead);
        String footerExtras = after(footer, themeFooter);

        List<String> bases = new ArrayList<>();
        String favicon = faviconHref(html);
        if (favicon != null && favicon.endsWith(DEFAULT_FAVICON)) {
            bases.add(favicon.substring(0, favicon.length() - DEFAULT_FAVICON.length()));
        }
        if (candidates != null) bases.addAll(candidates);
        String all = themeHead + themeFooter + skeleton + headExtras + footerExtras;
        String base = null;
        for (String b : bases) {
            String t = b == null ? "" : b.trim().replaceAll("/+$", "");
            if (!t.isEmpty() && all.contains(t)) {
                base = t;
                break;
            }
        }
        return new PageHtml(AssetPaths.unfill(themeHead, base), AssetPaths.unfill(themeFooter, base),
                AssetPaths.unfill(skeleton, base), AssetPaths.unfill(headExtras, base), AssetPaths.unfill(footerExtras, base));
    }

    /** What follows the theme's own HTML; all of it when it does not start with the theme's. */
    private static String after(String html, String themeHtml) {
        String rest = !themeHtml.isEmpty() && html.startsWith(themeHtml) ? html.substring(themeHtml.length()) : html;
        return rest.isBlank() ? "" : rest;
    }

    private static String faviconHref(Html html) {
        List<Links> links = html != null && html.getHead() != null ? html.getHead().getLinks() : null;
        if (links == null) return null;
        for (Links l : links) {
            if (l != null && l.getRel() != null && l.getRel().contains("icon")) return l.getHref();
        }
        return null;
    }

    private static String join(List<HtmlContent> parts) {
        if (parts == null) return "";
        StringBuilder sb = new StringBuilder();
        for (HtmlContent p : parts) {
            if (p != null && p.getHtml() != null) sb.append(p.getHtml());
        }
        return sb.toString();
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }
}
