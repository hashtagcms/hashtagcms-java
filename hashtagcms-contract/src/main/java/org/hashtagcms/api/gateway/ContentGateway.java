package org.hashtagcms.api.gateway;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Content reads the frontend needs besides page data: finding the site, checking URL segments, and blog lists.
 * Page data and the site config come from {@link org.hashtagcms.api.spi.LoadDataProvider}.
 */
public interface ContentGateway {

    /** The site with this context, if there is one. */
    Optional<SiteRef> siteByContext(String context);

    /**
     * The site serving this domain, if there is one. The domain is matched as stored in {@code sites.domain}, so the
     * caller tries the forms it accepts ({@code https://host}, {@code http://host}, {@code host}).
     *
     * <p>In {@code api} mode the frontend finds its site through {@code htcms.frontend.domains} instead, and this
     * returns empty.</p>
     */
    Optional<SiteRef> siteByDomain(String domain);

    /**
     * The site whose domain is {@code host} when the scheme, port and a leading {@code www.} are ignored
     * ({@link SiteHosts}), for a request whose exact address matches no site. Empty in {@code api} mode.
     */
    default Optional<SiteRef> siteByHost(String host) {
        return Optional.empty();
    }

    /** The site, when the install has exactly one; empty when it has several, and in {@code api} mode. */
    default Optional<SiteRef> onlySite() {
        return Optional.empty();
    }

    /** How many sites there are, or -1 when this gateway can't tell ({@code api} mode). */
    default int siteCount() {
        return -1;
    }

    /** Whether {@code isoCode} is a language of the site, for reading the {@code /{lang}/...} URL prefix. */
    boolean isLanguage(String site, String isoCode);

    /** Whether {@code linkRewrite} is a platform of the site, for reading the {@code /{lang}/{platform}/...} URL prefix. */
    boolean isPlatform(String site, String linkRewrite);

    /**
     * Latest published blog pages, newest first, as the {@code sites/v1/blog/latests} API returns them (PHP
     * {@code PageResource} keys, such as {@code linkRewrite} and {@code categoryLinkRewrite}).
     *
     * @param category one category, a comma list, or {@code null} for {@code blog} plus
     *                 {@code htcms.frontend.more-categories-on-blog-listing}
     * @param limit    rows per page (the API caps it)
     * @param page     1-based page
     */
    List<Map<String, Object>> latestBlogs(String site, String lang, String platform, String category, int limit, int page);

    /** One published blog page by category and link rewrite, with its content, or empty when there is none. */
    Optional<Map<String, Object>> blogStory(String site, String lang, String category, String linkRewrite);
}
