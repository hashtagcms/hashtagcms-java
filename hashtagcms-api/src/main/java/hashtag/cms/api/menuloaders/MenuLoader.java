package hashtag.cms.api.menuloaders;

import hashtag.cms.api.dto.CategoryData;
import hashtag.cms.api.dto.ModuleLoaderContext;

/**
 * Interface for loading menu content.
 * 
 * <p>Menu loaders can be customized to provide different menu rendering strategies
 * for different parts of the application.</p>
 */
public interface MenuLoader {

    /**
     * Loads and returns menu content for the specified category.
     * 
     * @param categoryData The category data for which to generate the menu
     * @param context The module loader context containing execution parameters
     * @param isCacheDown Flag indicating if the cache should be bypassed
     * @return The generated menu content
     */
    Object loadMenu(CategoryData categoryData, ModuleLoaderContext context, boolean isCacheDown);
}
