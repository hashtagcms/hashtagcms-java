package org.hashtagcms.api.moduleloaders;

import org.hashtagcms.api.dto.LoadedModule;
import org.hashtagcms.api.dto.ModuleLoaderContext;
import org.hashtagcms.core.model.Module;

import java.util.Map;
import java.util.concurrent.Callable;

/**
 * A callable task that loads a single module asynchronously.
 * This class is used to parallelize module loading operations.
 * 
 * @param moduleLoader The loader to use for loading the module
 * @param module The module to be loaded
 * @param position The position of the module in the layout
 * @param context The module loader context containing execution parameters
 * @param modulePropsMap A map of module properties keyed by module ID
 * @param isCacheDown Flag indicating if the cache should be bypassed
 */
public record LoadModuleTask(ModuleLoader moduleLoader, Module module, Integer position, ModuleLoaderContext context,
                             Map<Long, Map<String, Object>> modulePropsMap, boolean isCacheDown)
        implements Callable<LoadedModule> {

    /**
     * Executes the module loading task.
     * 
     * @return The loaded module with its position set
     * @throws Exception if an error occurs during module loading
     */
    @Override
    public LoadedModule call() throws Exception {
        final LoadedModule loadedModule = moduleLoader.load(module, context, modulePropsMap, isCacheDown);
        loadedModule.setPosition(position);
        return loadedModule;
    }
}
