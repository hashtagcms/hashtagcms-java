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
 * Module loader implementation for URL-based service modules.
 * This loader is responsible for loading modules that fetch data from external
 * HTTP endpoints with dynamic parameters.
 */
@lombok.extern.slf4j.Slf4j
@Component
public class UrlServiceModuleLoader implements ModuleLoader {

    @Autowired
    private LoadedModuleMapper moduleMapper;

    @Autowired
    private ModuleLoaderHelper moduleLoaderHelper;

    /**
     * Loads a module by making an HTTP request to the URL specified in the module's data handler.
     * The response from the URL is set as the module's data. If the URL is not specified or the request fails,
     * an error message is set in the returned module.
     *
     * @param module The module to be loaded
     * @param context The module loader context containing execution parameters
     * @param modulePropsMap Map containing module-specific properties keyed by module ID
     * @param isCacheDown If true, indicates that caching should be bypassed
     * @return A LoadedModule containing the module data or an error message if loading fails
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
            Object data = moduleLoaderHelper.callModuleService(loadedModule, module, context, apiUrl);
            loadedModule.setData(data);
        } catch (Exception ex) {
            loadedModule.setData(null);
            loadedModule.setError(ex.getMessage());
            log.warn("Module not loaded, url service module {}", module.getAlias(), ex);
        }
        return loadedModule;
    }
}
