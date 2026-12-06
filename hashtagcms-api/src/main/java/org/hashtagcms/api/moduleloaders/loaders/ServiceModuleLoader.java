package org.hashtagcms.api.moduleloaders.loaders;

import org.hashtagcms.api.dto.LoadedModule;
import org.hashtagcms.api.dto.ModuleLoaderContext;
import org.hashtagcms.api.helpers.ModuleLoaderHelper;
import org.hashtagcms.api.mappers.LoadedModuleMapper;
import org.hashtagcms.api.moduleloaders.ModuleLoader;
import org.hashtagcms.core.model.Module;
import io.micrometer.common.util.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Module loader implementation for service-based modules.
 * This loader is responsible for loading modules that fetch data from external services.
 */
@lombok.extern.slf4j.Slf4j
@Component
public class ServiceModuleLoader implements ModuleLoader {

    @Autowired
    private LoadedModuleMapper moduleMapper;

    @Autowired
    private ModuleLoaderHelper moduleLoaderHelper;

    /**
     * Loads a service module by making an HTTP request to the URL specified in the module's data handler.
     * The response from the service is set as the module's data. If the URL is not specified or the request fails,
     * an error message is set in the returned module.
     *
     * @param module The module to be loaded, containing the service URL in its data handler
     * @param context The module loader context containing execution parameters
     * @param modulePropsMap Map containing module-specific properties keyed by module ID
     * @param isCacheDown This parameter is not used in this implementation but kept for interface compatibility
     * @return A LoadedModule containing the service response or an error message if the request fails
     */
    @Override
    public LoadedModule load(Module module, ModuleLoaderContext context, Map<Long, Map<String, Object>> modulePropsMap,
                             boolean isCacheDown) {
        final LoadedModule loadedModule = moduleMapper.convertToLoadedModule(module);
        loadedModule.setModuleProps(modulePropsMap.get(module.getId()));
        String apiUrl = module.getDataHandler();
        try {
            if (StringUtils.isBlank(apiUrl)) {
                throw new IllegalArgumentException("Api url can not br null/blank for URLService module");
            }
            // Always called, whatever individual_cache says: PHP never looks at it here.
            Object data = moduleLoaderHelper.callModuleService(loadedModule, module, context, apiUrl);
            loadedModule.setData(data);
        } catch (Exception ex) {
            loadedModule.setData(null);
            loadedModule.setError(ex.getMessage());
            log.warn("Module not loaded, service module {}", module.getAlias(), ex);
        }
        return loadedModule;
    }
}
