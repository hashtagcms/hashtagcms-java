package org.hashtagcms.api.moduleloaders.config;

import org.hashtagcms.api.constants.Constants;
import org.hashtagcms.api.moduleloaders.ModuleLoader;
import org.hashtagcms.api.moduleloaders.loaders.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Map;

/**
 * Configuration class for module loaders.
 */
@Configuration
public class ModuleLoaderConfig {

    @Autowired
    private CustomModuleLoader customModuleLoader;

    @Autowired
    private QueryModuleLoader queryModuleLoader;

    @Autowired
    private ServiceLaterModuleLoader serviceLaterModuleLoader;

    @Autowired
    private StaticModuleLoader staticModuleLoader;

    @Autowired
    private UrlServiceModuleLoader urlServiceModuleLoader;

    @Autowired
    private ServiceModuleLoader serviceModuleLoader;

    @Autowired
    private QueryServiceModuleLoader queryServiceModuleLoader;

    /**
     * Creates and returns a map of module loaders keyed by module data types.
     * This bean is registered with the name specified in {@link Constants#MODULE_LOADER_MAPPING}.
     *
     * @return An unmodifiable map containing all available module loaders
     */
    @Bean(name = Constants.MODULE_LOADER_MAPPING)
    public Map<ModuleDataType, ModuleLoader> moduleLoaders() {
        return Map.of(
                ModuleDataType.CUSTOM, customModuleLoader,
                ModuleDataType.QUERY, queryModuleLoader,
                ModuleDataType.SERVICELATER, serviceLaterModuleLoader,
                ModuleDataType.STATIC, staticModuleLoader,
                ModuleDataType.URLSERVICE, urlServiceModuleLoader,
                ModuleDataType.SERVICE, serviceModuleLoader,
                ModuleDataType.QUERYSERVICE, queryServiceModuleLoader
        );
    }
}
