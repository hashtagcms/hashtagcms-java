package org.hashtagcms.api.helpers;

import tools.jackson.databind.ObjectMapper;
import org.hashtagcms.api.dto.LoadedModule;
import org.hashtagcms.api.dto.ModuleLoaderContext;
import org.hashtagcms.support.config.Constants;
import org.hashtagcms.support.httpclient.HttpClientRequestExecutor;
import org.hashtagcms.core.model.Module;
import org.hashtagcms.support.resilience4j.CircuitBreakerUtils;
import io.micrometer.common.util.StringUtils;
import org.apache.http.Header;
import org.apache.http.NameValuePair;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.message.BasicHeader;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.json.JSONObject;
import org.springframework.util.CollectionUtils;

import java.net.URI;
import java.util.*;

/**
 * Helper class for loading and processing modules in the CMS.
 * This class provides utility methods for module data processing, header resolution,
 * and external service invocation.
 */
@lombok.extern.slf4j.Slf4j
@Component
public class ModuleLoaderHelper {

    @Autowired
    private CircuitBreakerUtils circuitBreakerUtils;

    @Autowired
    private HttpClientRequestExecutor httpClientRequestExecutor;

    @Autowired
    private ObjectMapper mapper;

    @Autowired
    @Qualifier(Constants.HTTP_CLIENT_BEAN)
    private CloseableHttpClient httpClient;

    /**
     * Resolves {@code {{env.*}}} placeholders in a module's API URL (its
     * {@code data_handler}) against the current environment before the call.
     */
    @Autowired
    private org.hashtagcms.support.util.PlaceholderResolver placeholderResolver;

    /** Refuses service URLs that point at cloud metadata, link-local or (if configured) private addresses. */
    @Autowired(required = false)
    private org.hashtagcms.support.httpclient.ServiceUrlGuard serviceUrlGuard;

    /**
     * Extracts and resolves arguments for a module based on its data key map.
     * The data key map should be a comma-separated list of keys that will be used
     * to look up values in the module context.
     *
     * @param module The module containing the data key map
     * @param context The module loader context containing parameter values
     * @return A map of argument names to their resolved values
     */
    public Map<String, Object> getArgsMap(final Module module, final ModuleLoaderContext context) {
        final Map<String, Object> args = new HashMap<>();

        if (StringUtils.isNotBlank(module.getDataKeyMap())) {
            List<String> keys = Arrays.stream(module.getDataKeyMap().split(","))
                    .map(String::trim)
                    .toList();
            log.debug("Query params: {}", keys);

            for (String key : keys) {
                args.put(key, resolveArgumentValue(key, context));
            }
        }

        return args;
    }

    /**
     * Resolves and builds HTTP headers for a module request.
     * Headers can be defined in the loaded module and can reference values from the context.
     * If a header value matches a header in the context, the context value takes precedence.
     *
     * @param loadedModule The loaded module containing header definitions
     * @param context The module loader context containing request headers
     * @return A list of resolved HTTP headers
     */
    public List<Header> resolveHeaders(final LoadedModule loadedModule, final ModuleLoaderContext context)  {
        final List<Header> headerList = new ArrayList<>();
        if (StringUtils.isNotBlank(loadedModule.getHeaders())) {
                JSONObject headerObj = new JSONObject(loadedModule.getHeaders());
                headerObj.keys().forEachRemaining(key -> {
                    String headerVal = context.getHeaderList().stream()
                            .filter(header -> header.getName().equals(key))
                            .map(NameValuePair::getValue)
                            .findFirst()
                            .orElse(headerObj.get(key).toString());
                    headerList.add(new BasicHeader(key, headerVal));
                });
        }
        return headerList;
    }

    /**
     * Resolves the value of a single argument from the module context.
     *
     * @param key The key of the argument to resolve
     * @param context The module loader context containing parameter values
     * @return The resolved argument value
     * @throws IllegalArgumentException if the query parameters are null or the key is not found
     */
    public Object resolveArgumentValue(final String key, final ModuleLoaderContext context) {
        Map<String, Object> params = context.getQueryParameters();
        if (params == null) {
            throw new IllegalArgumentException("Query Params are null");
        }

        Object value = params.get(key);

        if (value == null) {
            throw new IllegalArgumentException(String.format(
                    "%s key is not supported, please pass them in query param", key
            ));
        }

        return value;
    }

    /**
     * Executes a module's service call mentioned in data handler with the given parameters and headers.
     *
     * @param loadedModule The loaded module configuration
     * @param module The module to execute
     * @param context The module loader context
     * @param apiUrl The base URL of the API to call
     * @return The response from the service call
     * @throws Exception if there's an error during the service call or parameter resolution
     * @throws IllegalArgumentException if the module's method type is invalid or null
     */
    public Object callModuleService(final LoadedModule loadedModule, final Module module,
                                  final ModuleLoaderContext context,
                                  final String apiUrl) throws Exception {
        String modifiedUrl = placeholderResolver.resolve(apiUrl);

        HttpMethod methodType = HttpMethod.valueOf(module.getMethodType().toUpperCase());
        if (methodType == null) {
            throw new IllegalArgumentException("Invalid/Null method type for module");
        }

        if (StringUtils.isNotBlank(module.getDataKeyMap())) {
            List<String> keys = Arrays.stream(module.getDataKeyMap().split(","))
                    .map(String::trim)
                    .toList();

            for (String key : keys) {
                modifiedUrl = substituteUrlParam(modifiedUrl, key, resolveArgumentValue(key, context));
            }
        }

        if (serviceUrlGuard != null) {
            serviceUrlGuard.check(modifiedUrl);
        }

        final List<Header> headerList = resolveHeaders(loadedModule, context);
        final String cbType = loadedModule.getAlias() + "_" + loadedModule.getId();
        circuitBreakerUtils.registerCB(cbType);

        // service_params (a=1&b=2) go with the call, as in PHP: in the query string for GET (a name already in
        // the URL is replaced), as the JSON body for POST and PUT.
        final Map<String, String> serviceParams = parseServiceParams(module.getServiceParams());
        final boolean hasParams = !serviceParams.isEmpty();
        final boolean sendsBody = methodType == HttpMethod.POST || methodType == HttpMethod.PUT;

        return httpClientRequestExecutor.execute(cbType, methodType, new URI(modifiedUrl).toString(),
                    CollectionUtils.isEmpty(headerList) ? null : headerList,
                    hasParams && !sendsBody ? serviceParams : null,
                    hasParams && sendsBody ? serviceParams : null,
                    httpClient);
    }

    /** PHP {@code parse_str}: {@code a=1&b=two} into a map, keys and values URL-decoded, in order. */
    public static Map<String, String> parseServiceParams(String raw) {
        Map<String, String> out = new LinkedHashMap<>();
        if (raw == null || raw.isBlank()) {
            return out;
        }
        for (String pair : raw.trim().split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            int eq = pair.indexOf('=');
            String k = eq >= 0 ? pair.substring(0, eq) : pair;
            String v = eq >= 0 ? pair.substring(eq + 1) : "";
            if (k.isBlank()) {
                continue;
            }
            out.put(java.net.URLDecoder.decode(k, java.nio.charset.StandardCharsets.UTF_8),
                    java.net.URLDecoder.decode(v, java.nio.charset.StandardCharsets.UTF_8));
        }
        return out;
    }



    /**
     * Replaces {@code :key} in a service URL with the URL-encoded value. Values come from the
     * visitor's query string (or a module query's result), so they are encoded: a value can't
     * add path segments or query parameters to the server-side call. {@code :id} doesn't
     * match inside {@code :idx}, and {@code $} or {@code \\} in a value are taken literally.
     */
    public static String substituteUrlParam(String url, String key, Object value) {
        if (url == null || key == null || key.isBlank()) {
            return url;
        }
        String encoded = java.net.URLEncoder.encode(String.valueOf(value), java.nio.charset.StandardCharsets.UTF_8)
                .replace("+", "%20");
        return url.replaceAll(":" + java.util.regex.Pattern.quote(key.trim()) + "(?![A-Za-z0-9_])",
                java.util.regex.Matcher.quoteReplacement(encoded));
    }
}
