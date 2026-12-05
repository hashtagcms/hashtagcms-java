package org.hashtagcms.api.moduleloaders;

import org.hashtagcms.api.constants.Constants;
import org.hashtagcms.api.dto.LoadedModule;
import org.hashtagcms.api.dto.ModuleLoaderContext;
import org.hashtagcms.api.moduleloaders.config.ModuleDataType;
import org.hashtagcms.support.CacheConstant;
import org.hashtagcms.core.model.Module;
import org.hashtagcms.core.event.ModuleLoadedEvent;
import io.micrometer.common.util.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.util.Map;

/**
 * Service responsible for loading modules based on their data type.
 * This service acts as a facade that delegates module loading to the appropriate
 * ModuleLoader implementation based on the module's data type.
 * 
 * <p>It provides both cached and non-cached variants of module loading operations.</p>
 */
@Service
public class ModuleLoaderService {

    @Autowired
    @Qualifier(Constants.MODULE_LOADER_MAPPING)
    private Map<ModuleDataType, ModuleLoader> loaders;

    @Autowired
    private ApplicationEventPublisher eventPublisher;

    /**
     * Retrieves loaded module from cache if available.
     * 
     * @param module The module to be loaded
     * @param context The module loader context containing execution parameters
     * @param modulePropsMap A map of module properties keyed by module ID
     * @param isCacheDown Flag indicating if the cache should be bypassed
     * @return The loaded module with its content and metadata
     * @throws IllegalArgumentException if the module's data type is null or blank
     * @see #loadModule(Module, ModuleLoaderContext, Map, boolean)
     */
    @Cacheable(cacheNames = CacheConstant.LOAD_DATA_MODULE_CACHE, keyGenerator = CacheConstant.MODULE_CACHE_KEY_GENERATOR)
    public LoadedModule loadedModuleCached(final Module module, final ModuleLoaderContext context,
                                         final Map<Long, Map<String, Object>> modulePropsMap, final boolean isCacheDown) {
        return loadModule(module, context, modulePropsMap, isCacheDown);
    }

    /**
     * Loads a module using module loader for given data type. ]
     * 
     * @param module The module to be loaded
     * @param context The module loader context containing execution parameters
     * @param modulePropsMap A map of module properties keyed by module ID
     * @param isCacheDown Flag indicating if the cache should be bypassed
     * @return The loaded module with its content and metadata
     * @throws IllegalArgumentException if no loader is found for the module's data type
     */
    public LoadedModule loadModule(final Module module, final ModuleLoaderContext context,
                                 final Map<Long, Map<String, Object>> modulePropsMap, final boolean isCacheDown) {
        if (StringUtils.isBlank(module.getDataType())) {
            throw new IllegalArgumentException("Module data type can not be null or blank");
        }

        final ModuleDataType dataType = ModuleDataType.fromValue(module.getDataType());
        final ModuleLoader moduleLoader = loaders.get(dataType);
        LoadedModule loaded = moduleLoader.load(module, context, modulePropsMap, isCacheDown);
        // PHP parity: fire ModuleLoaded so host apps can observe/post-process modules.
        try {
            eventPublisher.publishEvent(new ModuleLoadedEvent(module, loaded));
        } catch (Exception ignored) {
            // A listener error must never break module loading.
        }
        return loaded;
    }

}
