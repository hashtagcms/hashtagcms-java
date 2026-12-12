package org.hashtagcms.api.moduleloaders.loaders;

import org.hashtagcms.api.dto.LoadedModule;
import org.hashtagcms.api.dto.ModuleLoaderContext;
import org.hashtagcms.api.helpers.ModuleLoaderHelper;
import org.hashtagcms.api.mappers.LoadedModuleMapper;
import org.hashtagcms.api.moduleloaders.ModuleLoader;
import org.hashtagcms.support.config.Constants;
import org.hashtagcms.core.model.Module;
import org.hashtagcms.core.repo.GenericQueryRepository;
import io.micrometer.common.util.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Module loader implementation for query service modules.
 * This loader handles modules that combine data from both SQL queries and external services.
 * It supports two modes of operation:
 * 1. queryAs=DATA: Executes a service call first, then runs a query
 * 2. queryAs=PARAM: Executes a query first and uses its results as parameters for a service call
 */
@lombok.extern.slf4j.Slf4j
@Component
public class QueryServiceModuleLoader implements ModuleLoader {

    @Autowired
    private LoadedModuleMapper mapper;

    @Autowired
    private ModuleLoaderHelper moduleLoaderHelper;

    @Autowired
    private GenericQueryRepository genericQueryRepository;

    /** As for a Query module, a Description naming one of these runs the query there. */
    @Autowired(required = false)
    private org.hashtagcms.core.db.NamedDataSources namedDataSources;

    /**
     * Loads a query service module by either executing a service call followed by a query
     * or a query followed by a service call, depending on the module's configuration.
     *
     * @param module The module to be loaded
     * @param context The module loader context containing execution parameters
     * @param modulePropsMap Map containing module-specific properties keyed by module ID
     * @param isCacheDown This parameter is not used in this implementation but kept for interface compatibility
     * @return A LoadedModule containing the processed data or an error message if loading fails
     */
    @Override
    public LoadedModule load(Module module, ModuleLoaderContext context, Map<Long, Map<String, Object>> modulePropsMap,
                             boolean isCacheDown) {
        final LoadedModule loadedModule = mapper.convertToLoadedModule(module);
        loadedModule.setModuleProps(modulePropsMap.get(module.getId()));
        String apiUrl = module.getDataHandler();
        String queryStatement = module.getQueryStatement();
        String queryAs = module.getQueryAs();

        try {
          if (StringUtils.isEmpty(apiUrl)) {
              throw new IllegalArgumentException("Api url can not br null/blank for Query Service module");
          }

          if (StringUtils.isEmpty(queryStatement)) {
              throw new IllegalArgumentException("queryStatement can not br null/blank for Query Service module");
          }

          if (StringUtils.isEmpty(queryAs)) {
              throw new IllegalArgumentException("queryAs can not br null/blank for Query Service module");
          }

          if (queryAs.equals(Constants.DATA)) {
              queryAsData(loadedModule, module, context, apiUrl, queryStatement);
          } else if (queryAs.equals(Constants.PARAM)) {
              queryAsParam(loadedModule, module, context, apiUrl, queryStatement);
          } else {
              throw new UnsupportedOperationException(
                      String.format("QueryService module is not supported for queryAs - %s", queryAs)
              );
          }

        } catch (Exception ex) {
            loadedModule.setError(ex.getMessage());
            log.warn("Module not loaded, query service module {}", module.getAlias(), ex);
        }

        return loadedModule;
    }

    /**
     * Handles the case where queryAs=DATA, executing the service call first and then the query.
     * The service response is set as the main data, and the query results are stored in queryData.
     *
     * @param loadedModule The module to be populated with results
     * @param module The source module configuration
     * @param context The module loader context
     * @param apiUrl The API URL for the service call
     * @param queryStatement The SQL query to execute
     * @throws Exception if there's an error during service call or query execution
     */
    private void queryAsData(final LoadedModule loadedModule, final Module module, final ModuleLoaderContext context,
                             final String apiUrl, final String queryStatement) throws Exception {
        final Map<String, Object> args = moduleLoaderHelper.getArgsMap(module, context);
        // As in PHP: the query runs first, so a failing service still leaves queryData for the view.
        Object queryData = genericQueryRepository.runQuery(queryStatement, resolveQueryParams(module, context, args),
                QueryModuleLoader.connectionFor(namedDataSources, module));
        loadedModule.setQueryData(queryData);
        String modifiedApiUrl = replaceInputWithActualParams(apiUrl, module, context, args);
        Object urlData = moduleLoaderHelper.callModuleService(loadedModule, module, context, modifiedApiUrl);
        loadedModule.setData(urlData);
    }

    /**
     * Handles the case where queryAs=PARAM, executing the query first and using its results
     * as parameters for the service call. The service response is set as the main data,
     * and the query results are stored in queryData.
     *
     * @param loadedModule The module to be populated with results
     * @param module The source module configuration
     * @param context The module loader context
     * @param apiUrl The API URL for the service call (may contain parameter placeholders)
     * @param queryStatement The SQL query to execute
     * @throws Exception if there's an error during query execution or service call
     */
    private void queryAsParam(final LoadedModule loadedModule, final Module module, final ModuleLoaderContext context,
                              final String apiUrl, final String queryStatement) throws Exception {
        final Map<String, Object> args = moduleLoaderHelper.getArgsMap(module, context);
        List<Map<String, Object>> queryData = genericQueryRepository.runQuery(queryStatement, resolveQueryParams(module, context, args),
                QueryModuleLoader.connectionFor(namedDataSources, module));
        loadedModule.setQueryData(queryData);

        if ((queryData) != null && !queryData.isEmpty() && (!queryData.getFirst().isEmpty())) {
            args.putAll(queryData.getFirst());
        }
        String modifiedUrl = replaceInputWithActualParams(apiUrl, module, context, args);
        // PHP sends the first row's columns as the service's arguments (query string for GET, body for POST).
        Object data = moduleLoaderHelper.callModuleService(loadedModule, module, context, modifiedUrl,
                queryData == null || queryData.isEmpty() ? null : queryData.getFirst());
        loadedModule.setData(data);
    }

    /**
     * Resolves the named-parameter values for {@code queryStatement}, with the same
     * precedence {@link #replaceInputWithActualParams} uses for the API URL: a key
     * listed in {@code module.getDataKeyMap()} is resolved from the request context
     * first, falling back to {@code args} (and to {@code args} alone for every other
     * key). Unlike the URL, the query is never string-substituted — the values are
     * bound through {@link GenericQueryRepository#runQuery(String, Map)}'s
     * {@code setParameter}, so user-controlled input can't change the SQL's shape
     * (see {@code QueryModuleLoader}, which uses the same pattern).
     */
    private Map<String, Object> resolveQueryParams(final Module module, final ModuleLoaderContext context,
                                                    final Map<String, Object> args) {
        // As PHP binds every :name the query names from the page's context values, all of them are offered
        // (GenericQueryRepository keeps only the names the query uses).
        Map<String, Object> params = new java.util.LinkedHashMap<>();
        if (context != null && context.getQueryParameters() != null) {
            params.putAll(context.getQueryParameters());
        }
        if (args != null) {
            params.putAll(args);
        }
        if (StringUtils.isNotBlank(module.getDataKeyMap())) {
            for (String key : module.getDataKeyMap().split(",")) {
                key = key.trim();
                try {
                    params.put(key, moduleLoaderHelper.resolveArgumentValue(key, context));
                } catch (IllegalArgumentException ex) {
                    log.debug("Key [{}] not permitted in context; will check in args (QueryServiceModule)", key);
                }
            }
        }
        return params;
    }

    /**
     * Replaces parameter placeholders in a string with their actual values.
     * First tries to resolve parameters from the context, then falls back to the provided args map.
     * Parameters should be in the format :paramName in the input string.
     *
     * <p><b>Only safe for non-SQL strings (the service API URL).</b> For the SQL
     * query statement, use {@link #resolveQueryParams} + a parameterized
     * {@code runQuery(query, params)} call instead — see {@link #queryAsData} /
     * {@link #queryAsParam} — so values are bound, not concatenated into the SQL.</p>
     *
     * @param query The input string containing parameter placeholders
     * @param module The module being processed
     * @param context The module loader context for parameter resolution
     * @param args Additional arguments that can be used for parameter substitution
     * @return The input string with all parameter placeholders replaced by their values
     */
    private String replaceInputWithActualParams(final String query, final Module module,
                                                final ModuleLoaderContext context,
                                                final Map<String, Object> args) {
        String modifiedQuery = query;

        if (StringUtils.isNotBlank(module.getDataKeyMap())) {
            List<String> keys = Arrays.stream(module.getDataKeyMap().split(","))
                    .map(String::trim)
                    .toList();

            for (String key : keys) {
                try {
                    modifiedQuery = ModuleLoaderHelper.substituteUrlParam(modifiedQuery, key,
                            moduleLoaderHelper.resolveArgumentValue(key, context));
                } catch (IllegalArgumentException ex) {
                    log.debug("Key [{}] not permitted in context; will check in args (QueryServiceModule)", key);
                }
            }

            if (args != null && !args.isEmpty()) {
                for (Map.Entry<String, Object> entry : args.entrySet()) {
                    modifiedQuery = ModuleLoaderHelper.substituteUrlParam(modifiedQuery, entry.getKey(),
                                entry.getValue());
                }
            }

        }

        return modifiedQuery;
    }


}
