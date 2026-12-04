package org.hashtagcms.api.menuloaders;

import org.hashtagcms.api.dto.CategoryData;
import org.hashtagcms.api.dto.ModuleLoaderContext;

/**
 * Default implementation of the {@link MenuLoader} interface.
 * This implementation returns an empty string as the default menu content.
 * It serves as a fallback when no other menu loader is configured.
 */
public class DefaultMenuLoader implements MenuLoader {

    /**
     * Loads a menu for the given category data and context.
     * This implementation returns an empty string as the default menu content.
     *
     * @param categoryData The category data for which to load the menu
     * @param context The module loader context containing execution parameters
     * @param isCacheDown Flag indicating if the cache should be bypassed
     * @return An empty string as the default menu content
     */
    @Override
    public Object loadMenu(CategoryData categoryData, ModuleLoaderContext context, boolean isCacheDown) {
        return "";
    }

}
