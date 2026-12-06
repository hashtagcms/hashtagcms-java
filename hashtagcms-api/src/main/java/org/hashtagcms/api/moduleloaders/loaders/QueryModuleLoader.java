package org.hashtagcms.api.moduleloaders.loaders;

import org.hashtagcms.api.dto.LoadedModule;
import org.hashtagcms.api.dto.ModuleLoaderContext;
import org.hashtagcms.api.helpers.ModuleLoaderHelper;
import org.hashtagcms.api.mappers.LoadedModuleMapper;
import org.hashtagcms.api.moduleloaders.ModuleLoader;
import org.hashtagcms.core.model.Module;
import org.hashtagcms.core.db.SqlDialect;
import org.hashtagcms.core.repo.GenericQueryRepository;
import org.hashtagcms.core.util.SmartQuery;
import io.micrometer.common.util.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * Module loader implementation for SQL query-based modules.
 * This loader executes SQL queries specified in the module's data handler
 * and returns the results as module data.
 */
@lombok.extern.slf4j.Slf4j
@Component
public class QueryModuleLoader implements ModuleLoader {

    @Autowired
    private LoadedModuleMapper loadedModuleMapper;

    @Autowired
    private GenericQueryRepository genericQueryRepository;

    @Autowired
    private ModuleLoaderHelper moduleLoaderHelper;

    /** A Description naming one of these runs the query on that database (PHP: a connection in config/database.php). */
    @Autowired(required = false)
    private org.hashtagcms.core.db.NamedDataSources namedDataSources;

    /** PHP {@code json_query_in_query_module}: a query written as JSON (see {@link SmartQuery}) is turned into SQL. */
    @org.springframework.beans.factory.annotation.Value("${htcms.admin.json-query-in-query-module:false}")
    private boolean jsonQueryEnabled;

    /**
     * Executes a SQL query specified in the module's data handler and returns the results.
     * The query can include parameters that are replaced with values from the module properties
     * and context before execution.
     *
     * @param module The module to be loaded, containing the SQL query in its data handler
     * @param context The module loader context containing execution parameters
     * @param modulePropsMap Map containing module-specific properties keyed by module ID
     * @param isCacheDown This parameter is not used in this implementation but kept for interface compatibility
     * @return A LoadedModule containing the query results or an error message if the query fails
     */
    @Override
    public LoadedModule load(Module module, ModuleLoaderContext context, Map<Long, Map<String, Object>> modulePropsMap, boolean isCacheDown) {
        final LoadedModule loadedModule = loadedModuleMapper.convertToLoadedModule(module);
        loadedModule.setModuleProps(modulePropsMap.get(module.getId()));

        try {
            final String query = module.getDataHandler();

            if (StringUtils.isBlank(query)) {
                throw new IllegalArgumentException("Query can not be null for query module.");
            }

            final Map<String, Object> args = moduleLoaderHelper.getArgsMap(module, context);

            final String connection = connectionFor(namedDataSources, module);
            final SqlDialect dialect = connection == null ? SqlDialect.current() : SqlDialect.of(namedDataSources.get(connection));

            List<Map<String, Object>> data;
            SmartQuery.Sql json = jsonQueryEnabled ? SmartQuery.toSql(query, replacements(context, args), dialect) : null;
            if (json != null) {
                data = genericQueryRepository.runQuery(json.sql(), json.params(), connection);
            } else {
                data = genericQueryRepository.runQuery(query, args, connection);
            }
            loadedModule.setData(data);
        } catch (Exception ex) {
            loadedModule.setError(ex.getMessage());
            log.warn("Module not loaded, query module {}", module.getAlias(), ex);
        }

        return loadedModule;
    }

    /** The database the module's Description names, or null for the CMS's own (PHP ModuleLoader::queryConnection). */
    static String connectionFor(org.hashtagcms.core.db.NamedDataSources namedDataSources, Module module) {
        return namedDataSources == null ? null : namedDataSources.connectionFor(module.getDescription()).orElse(null);
    }

    /** Values a JSON query can name with {@code :key}: the page's context (site_id, lang_id, ...) and the module's own keys. */
    static Map<String, Object> replacements(ModuleLoaderContext context, Map<String, Object> args) {
        Map<String, Object> all = new java.util.HashMap<>();
        if (context != null && context.getQueryParameters() != null) {
            all.putAll(context.getQueryParameters());
        }
        if (args != null) {
            all.putAll(args);
        }
        return all;
    }
}
