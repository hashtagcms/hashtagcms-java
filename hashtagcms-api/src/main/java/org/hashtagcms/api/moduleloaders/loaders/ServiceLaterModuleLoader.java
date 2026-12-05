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
 * Transforms a CMS Module into a LoadedModule "shell" for client-side execution.
 * This implementation does not fetch module content. Instead, it populates the
 * 'apiUrl' and 'methodType' fields, providing the App or Web frontend with
 * the necessary instructions to load the data independently.
 */
@Component
public class ServiceLaterModuleLoader implements ModuleLoader {

    @Autowired
    private LoadedModuleMapper mapper;

    /**
     * Resolves {@code {{env.*}}} placeholders in the module's API URL before it is
     * handed to the frontend to call, so the client receives a concrete URL.
     */
    @Autowired
    private org.hashtagcms.support.util.PlaceholderResolver placeholderResolver;

    /**
     * Prepares a module for client-side loading by setting up the basic module structure
     * and storing the data handler as api url.
     *
     * @param module The module to be loaded at client-side.
     * @param context The module loader context.
     * @param modulePropsMap Map containing module-specific properties keyed by module ID.
     * @param isCacheDown This parameter is not used in this implementation but kept for interface compatibility
     * @return A LoadedModule with the data handler set for later processing
     */
    @Override
    public LoadedModule load(Module module, ModuleLoaderContext context, Map<Long, Map<String, Object>> modulePropsMap, boolean isCacheDown) {

        final LoadedModule loadedModule = mapper.convertToLoadedModule(module);
        loadedModule.setModuleProps(modulePropsMap.get(module.getId()));
        loadedModule.setApiUrl(placeholderResolver.resolve(module.getDataHandler()));
        loadedModule.setMethodType(module.getMethodType());
        return loadedModule;
    }
}
