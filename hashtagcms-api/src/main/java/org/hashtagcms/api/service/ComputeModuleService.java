package org.hashtagcms.api.service;

import org.hashtagcms.api.dto.LoadedModule;
import org.hashtagcms.api.dto.ModuleLoaderContext;
import org.hashtagcms.api.moduleloaders.LoadModuleTask;
import org.hashtagcms.api.moduleloaders.loaders.DelegatingModuleLoader;
import org.hashtagcms.core.model.Module;
import org.hashtagcms.core.model.ModuleSite;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;

/**
 * Service class responsible for managing the concurrent loading of modules.
 * This service handles the parallel execution of module loading tasks using a thread pool,
 * improving performance by loading multiple modules simultaneously.
 */
@Service
public class ComputeModuleService {

    @Autowired
    private DelegatingModuleLoader delegatingModuleLoader;

    @Autowired
    private ExecutorService executorService;

    /**
     * Loads multiple modules concurrently using a thread pool.
     * This method creates and executes a list of {@link LoadModuleTask} instances in parallel,
     * each responsible for loading a single module's data.
     *
     * @param modules List of Module entities to be loaded
     * @param moduleSites List of ModuleSite entities containing module positioning information
     * @param context The module loader context containing execution parameters
     * @param modulePropsMap Map containing module-specific properties keyed by module ID
     * @param isCacheDown Flag indicating whether to bypass the cache
     * @return List of Future objects representing the asynchronous computation of each module
     * @throws InterruptedException if the current thread is interrupted while waiting
     * @see LoadModuleTask
     * @see DelegatingModuleLoader
     */
    public List<Future<LoadedModule>> loadModules(final List<Module> modules,
                                                final List<ModuleSite> moduleSites,
                                                final ModuleLoaderContext context,
                                                final Map<Long, Map<String, Object>> modulePropsMap,
                                                final boolean isCacheDown)
            throws InterruptedException {
        final Map<Long, Integer> positionMap = new HashMap<>();
        moduleSites.forEach(ms -> {
            positionMap.put(ms.getModuleSitePk().getModuleId(), ms.getPosition());
        });

        List<LoadModuleTask> tasks = modules.stream()
                .map(module -> new LoadModuleTask(delegatingModuleLoader, module, positionMap.get(module.getId()), context, modulePropsMap, isCacheDown))
                .toList();

        return executorService.invokeAll(tasks);
    }

}
