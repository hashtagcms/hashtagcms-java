package org.hashtagcms.support;


public class CacheConstant {

    public static final String LOAD_DATA_CACHE = "LOAD_DATA";
    public static final String JPA_REPOSITORY_CACHE = "JPA_REPOSITORY";
    public static final String LOAD_DATA_MODULE_CACHE = "LOAD_DATA_MODULE_CACHE";
    public static final String SITE_CONFIG_CACHE = "SITE_CONFIG_CACHE";

    public static final String HASH_CODE_KEY_GENERATOR = "hashCodeKeyGenerator";
    public static final String MODULE_CACHE_KEY_GENERATOR = "moduleCacheKeyGenerator";
    public static final String LOAD_DATA_CACHE_KEY_GENERATOR = "loadDataCacheKeyGenerator";

    /**
     * Delimiter closing the site segment of a site-scoped cache key. Chosen so it does
     * not appear in site contexts/ids, keeping the site prefix unambiguously matchable.
     */
    public static final String SITE_KEY_DELIM = "|";

    /**
     * Leading segment for every site-scoped cache key (SITE_CONFIG, LOAD_DATA, module
     * cache): {@code site=<site>|}. Making the site the key <em>prefix</em> lets the
     * cache-management API evict exactly one site's entries by matching
     * {@code <cacheName>::site=<site>|*} instead of clearing the whole cache.
     *
     * @param site the site identifier this cache is keyed by — the site <b>context</b>
     *             string for SITE_CONFIG/LOAD_DATA, or the numeric site id for the
     *             module cache.
     */
    public static String sitePrefix(Object site) {
        return "site=" + site + SITE_KEY_DELIM;
    }

}
