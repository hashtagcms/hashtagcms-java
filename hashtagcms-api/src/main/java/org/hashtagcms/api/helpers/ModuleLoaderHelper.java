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
     * The values a Query or QueryService module's SQL can bind with {@code :name}: the page's context values.
     *
     * @param module The module (its data_key_map is not needed, as in PHP)
     * @param context The module loader context
     * @return the context values by name
     */
    public Map<String, Object> getArgsMap(final Module module, final ModuleLoaderContext context) {
        // PHP (Results::findAndReplaceGlobalIds) binds every :name a query uses from the page's context values
        // (site_id, lang_id, platform_id, category_id, URL pattern values), whatever data_key_map says, and
        // never from the visitor's input. A name with no value stays unbound and the query fails, as in PHP.
        final Map<String, Object> args = new HashMap<>();
        if (context != null && context.getQueryParameters() != null) {
            context.getQueryParameters().forEach((k, v) -> {
                if (k != null && v != null) {
                    args.put(k, v);
                }
            });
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
        return callModuleService(loadedModule, module, context, apiUrl, null);
    }

    /**
     * Calls a module's service the way PHP's ServiceModuleLoader does. The arguments sent are, later ones
     * winning:
     * <ol>
     *   <li>the URL's own query string ({@code ?page=2&limit=4});</li>
     *   <li>the module's service_params (not for QueryService, as in PHP);</li>
     *   <li>UrlService only: each data_key_map key from the visitor's request ({@code ?limit=10}); a key the
     *       visitor didn't send is left out, so the service uses its own default (PHP sends it as null);</li>
     *   <li>{@code extraArgs}: QueryService with query_as=param, the first row of its query.</li>
     * </ol>
     * GET sends them in the query string, POST and PUT as the JSON body (PHP {@code Http::get/post($url, $args)}).
     * Java also fills {@code :name} placeholders: UrlService from the visitor's values, other types from the
     * page's context values (site_id, lang_id, ...) for the keys in data_key_map; {@code {{env.*}}} placeholders
     * are resolved first.
     */
    public Object callModuleService(final LoadedModule loadedModule, final Module module,
                                  final ModuleLoaderContext context,
                                  final String apiUrl, final Map<String, ?> extraArgs) throws Exception {
        String modifiedUrl = placeholderResolver.resolve(apiUrl);

        HttpMethod methodType = HttpMethod.valueOf(module.getMethodType().toUpperCase());
        if (methodType == null) {
            throw new IllegalArgumentException("Invalid/Null method type for module");
        }
        final String type = module.getDataType() == null ? "" : module.getDataType();
        final boolean urlService = "UrlService".equalsIgnoreCase(type);
        final boolean queryService = "QueryService".equalsIgnoreCase(type);

        final List<String> keys = StringUtils.isBlank(module.getDataKeyMap()) ? List.of()
                : Arrays.stream(module.getDataKeyMap().split(",")).map(String::trim).filter(k -> !k.isEmpty()).toList();
        final Map<String, Object> source = urlService ? context.getRequestParameters() : context.getQueryParameters();
        for (String key : keys) {
            Object value = source == null ? null : source.get(key);
            modifiedUrl = value == null ? dropUrlParam(modifiedUrl, key) : substituteUrlParam(modifiedUrl, key, value);
        }

        // Split the URL: its query string becomes the first layer of arguments.
        int q = modifiedUrl.indexOf('?');
        String baseUrl = q < 0 ? modifiedUrl : modifiedUrl.substring(0, q);
        final Map<String, String> args = new LinkedHashMap<>(q < 0 ? Map.of() : parseServiceParams(modifiedUrl.substring(q + 1)));
        if (!queryService) {
            args.putAll(parseServiceParams(module.getServiceParams()));
        }
        if (urlService) {
            for (String key : keys) {
                Object value = source == null ? null : source.get(key);
                if (value == null) {
                    args.remove(key);
                } else {
                    args.put(key, String.valueOf(value));
                }
            }
        }
        if (extraArgs != null) {
            extraArgs.forEach((k, v) -> {
                if (k != null && v != null) {
                    args.put(k, String.valueOf(v));
                }
            });
        }

        if (serviceUrlGuard != null) {
            serviceUrlGuard.check(modifiedUrl);
        }

        final List<Header> headerList = resolveHeaders(loadedModule, context);
        final String cbType = loadedModule.getAlias() + "_" + loadedModule.getId();
        circuitBreakerUtils.registerCB(cbType);

        final boolean hasArgs = !args.isEmpty();
        final boolean sendsBody = methodType == HttpMethod.POST || methodType == HttpMethod.PUT;

        String body = httpClientRequestExecutor.execute(cbType, methodType, new URI(baseUrl).toString(),
                    CollectionUtils.isEmpty(headerList) ? null : headerList,
                    hasArgs && !sendsBody ? args : null,
                    hasArgs && sendsBody ? args : null,
                    httpClient);
        return decodeServiceBody(body);
    }

    /**
     * PHP's {@code Http::get(...)->json()}: a JSON answer becomes lists and maps, so a view can read
     * {@code data[0]['download_url']} and load-data sends it as JSON, not as one quoted string. An answer
     * that is not JSON is kept as the text it was.
     */
    Object decodeServiceBody(String body) {
        if (body == null || body.isBlank()) {
            return body;
        }
        String t = body.trim();
        if (!(t.startsWith("{") || t.startsWith("["))) {
            return body;
        }
        try {
            return (mapper != null ? mapper : new ObjectMapper()).readValue(t, Object.class);
        } catch (Exception e) {
            return body;
        }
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
     * Removes the {@code name=:key} pairs from a service URL's query string, and any other {@code :key}, for a key
     * the visitor didn't pass: {@code https://x/list?page=2&limit=:limit} becomes {@code https://x/list?page=2}.
     */
    public static String dropUrlParam(String url, String key) {
        if (url == null || key == null || key.isBlank()) {
            return url;
        }
        String k = java.util.regex.Pattern.quote(key.trim());
        String out = url.replaceAll("([?&])[^=&#?]+=:" + k + "(?![A-Za-z0-9_])&?", "$1")
                .replaceAll(":" + k + "(?![A-Za-z0-9_])", "");
        return out.replaceAll("[?&]+$", "").replace("?&", "?");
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
