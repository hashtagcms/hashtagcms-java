package org.hashtagcms.api.moduleloaders.loaders;

import org.hashtagcms.api.dto.LoadedModule;
import org.hashtagcms.api.dto.ModuleLoaderContext;
import org.hashtagcms.api.mappers.LoadedModuleMapper;
import org.hashtagcms.api.moduleloaders.ModuleLoader;
import org.hashtagcms.core.model.Module;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 *
 * This loader performs a simple transformation from module entity to LoadedModule
 * without fetching external data or modifying the data handler. It is used when
 * the module's behavior is handled by the frontend (App/Web) components.
 */
@Component
public class CustomModuleLoader implements ModuleLoader {

    @Autowired
    private LoadedModuleMapper mapper;

    /**
     * Maps the module entity to a LoadedModule DTO, add module properties.
     * Adds no data to the module. The behaviour/display is decided by the front-end client.
     *
     * @param module The module to be loaded
     * @param context The module loader context (not used in this base implementation)
     * @param modulePropsMap Map containing module-specific properties keyed by module ID
     * @param isCacheDown This parameter is not used in this base implementation but kept for interface compatibility
     * @return A basic LoadedModule with properties set from the input module and props map
     */
    @Override
    public LoadedModule load(Module module, ModuleLoaderContext context, Map<Long, Map<String, Object>> modulePropsMap, boolean isCacheDown) {
        final LoadedModule loadedModule = mapper.convertToLoadedModule(module);
        loadedModule.setModuleProps(modulePropsMap.get(module.getId()));
        return loadedModule;
    }
}
