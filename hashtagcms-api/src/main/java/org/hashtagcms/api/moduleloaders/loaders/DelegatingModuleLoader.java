package org.hashtagcms.api.moduleloaders.loaders;

import org.hashtagcms.api.dto.LoadedModule;
import org.hashtagcms.api.dto.ModuleLoaderContext;
import org.hashtagcms.api.moduleloaders.ModuleLoader;
import org.hashtagcms.api.moduleloaders.ModuleLoaderService;
import org.hashtagcms.core.model.Module;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * A delegating module loader that routes module loading requests to the appropriate
 * loader based on the data type of module. This serves as a facade to the ModuleLoaderService,
 * providing a simplified interface for loading modules with caching support.
 */
@Component
public class DelegatingModuleLoader implements ModuleLoader {

    @Autowired
    private ModuleLoaderService moduleLoaderService;


    /**
     * Loads a module by delegating to the appropriate loader based on the module type.
     * Supports both cached and direct loading based on the isCacheDown parameter.
     *
     * @param module The module to be loaded
     * @param context The module loader context containing execution parameters
     * @param modulePropsMap Map containing module-specific properties keyed by module ID
     * @param isCacheDown If true, bypasses the cache and loads the module directly;
     *                   if false, uses the cached version if available
     * @return A LoadedModule containing the module data
     */
    @Override
    public LoadedModule load(Module module, ModuleLoaderContext context, Map<Long, Map<String, Object>> modulePropsMap, final boolean isCacheDown) {
        return isCacheDown
                ? moduleLoaderService.loadModule(module, context, modulePropsMap, isCacheDown)
                : moduleLoaderService.loadedModuleCached(module, context, modulePropsMap, isCacheDown) ;
    }
}
