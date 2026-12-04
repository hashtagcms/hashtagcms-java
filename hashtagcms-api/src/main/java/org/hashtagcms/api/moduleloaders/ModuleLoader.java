package org.hashtagcms.api.moduleloaders;

import org.hashtagcms.api.dto.LoadedModule;
import org.hashtagcms.api.dto.ModuleLoaderContext;
import org.hashtagcms.core.model.Module;

import java.util.Map;

/**
 * Interface defining the contract for module loaders in the CMS.
 * Implementations of this interface are responsible for loading and processing
 * different types of modules based on its configuration and context.
 */
public interface ModuleLoader {

    /**
     * Loads and processes a module based on its configuration and context.
     *
     * @param module The module to be loaded
     * @param context The module loader context containing execution parameters
     * @param modulePropsMap Map containing module-specific properties keyed by module ID
     * @param isCacheDown If true, indicates that the loader should bypass any caching mechanisms
     * @return A LoadedModule containing the processed module data and meta data
     */
    LoadedModule load(Module module, ModuleLoaderContext context, Map<Long, Map<String, Object>> modulePropsMap, boolean isCacheDown);
}
