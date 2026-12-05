package org.hashtagcms.api.keygenerators.strategies;

import org.hashtagcms.api.dto.ModuleLoaderContext;
import org.hashtagcms.support.CacheConstant;
import org.hashtagcms.core.model.Module;

import java.lang.reflect.Method;

/**
 * Default implementation of the ModuleCacheKeyStrategy interface.
 */
public class DefaultModuleCacheKeyStrategy implements ModuleCacheKeyStrategy {

    /**
     * Generates a cache key for a loaded module.
     * The key format is: "site=[siteId]|[storeId]_[env]_[moduleId]_[langId]_[platformId]_[category]",
     * followed by "_[key]=[value]" for each request value the module's data_key_map uses.
     * The leading {@code site=<siteId>|} prefix lets the cache API evict one site's
     * module-cache entries precisely (see {@link CacheConstant#sitePrefix}). Note the
     * module cache is keyed by the numeric site id, not the site context string.
     *
     * @param env The current environment (e.g., "dev", "prod")
     * @param target The target object (not used in this implementation)
     * @param method The method being invoked (not used in this implementation)
     * @param params Expected parameters in order:
     *               - params[0]: Module instance
     *               - params[1]: ModuleLoaderContext containing execution context
     * @return A string representing the cache key
     * @throws ClassCastException if the parameters are not of the expected types
     * @throws ArrayIndexOutOfBoundsException if required parameters are missing
     */
    @Override
    public String generateKey(String env, Object target, Method method, Object... params) {
        ModuleLoaderContext context = (ModuleLoaderContext) params[1];
        Module module = (Module) params[0];

        return CacheConstant.sitePrefix(context.getSiteId())
                + context.getStoreId() + "_" + env + "_" + module.getId() + "_" + context.getLangId()
                + "_" + context.getPlatformId() + "_" + context.getCategory()
                + requestValues(module, context);
    }

    /** Keys the context fields above already cover. */
    private static final java.util.Set<String> IN_KEY = java.util.Set.of(
            "site_id", "lang_id", "platform_id", "category_id", "iso_code", "platform_name", "store_id");

    /**
     * The request values the module's query depends on (its data_key_map), such as the
     * sub page in {@code /blog/<post>}: without them every post of a category would share
     * one cache entry, and each post would show whichever one was cached first.
     */
    private static String requestValues(Module module, ModuleLoaderContext context) {
        String keyMap = module.getDataKeyMap();
        java.util.Map<String, Object> params = context.getQueryParameters();
        if (keyMap == null || keyMap.isBlank() || params == null || params.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (String raw : keyMap.split(",")) {
            String key = raw.trim();
            if (key.isEmpty() || IN_KEY.contains(key) || !params.containsKey(key)) {
                continue;
            }
            sb.append('_').append(key).append('=').append(params.get(key));
        }
        return sb.toString();
    }

}
