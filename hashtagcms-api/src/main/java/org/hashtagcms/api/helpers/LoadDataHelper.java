package org.hashtagcms.api.helpers;

import org.hashtagcms.api.component.HeaderMap;
import org.hashtagcms.api.constants.Constants;
import jakarta.servlet.http.HttpServletRequest;
import org.apache.http.Header;
import org.apache.http.message.BasicHeader;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * Helper class for processing HTTP request data in the CMS.
 * This class provides utility methods for extracting and processing query parameters
 * and headers from incoming HTTP requests, with support for client version checking.
 */
@Component
public class LoadDataHelper {

    @Autowired
    private HeaderMap headerMap;

    /** Loads the header map on first use when startup ran before the CMS was installed. */
    @Autowired(required = false)
    private org.hashtagcms.api.service.HeaderContentLoaderService headerContentLoader;

    @Autowired
    private ClientVersionHelper clientVersionHelper;

    /**
     * Extracts query parameters from an HTTP request and returns them as a map.
     *
     * @param request The HTTP servlet request to extract parameters from
     * @return A map containing parameter names as keys and their first values
     */
    public Map<String, Object> getQueryParameters(HttpServletRequest request) {
        Map<String, Object> params = new HashMap<>();

        request.getParameterMap()
                .forEach((key, values) -> {
                    if (values != null && values.length > 0) {
                        params.put(key, values[0]);
                    }
                });

        return params;
    }


    /**
     * Processes and filters HTTP headers for a specific site.
     * Only headers that are explicitly allowed for the specified site (as defined in the CMS)
     * are included in the result. Special handling is applied to the CLIENT_TYPE header,
     * which is processed by the ClientVersionHelper.
     *
     * @param request The HTTP servlet request containing the headers
     * @param site The site identifier used to determine which headers are allowed
     * @return A list of filtered and processed headers, sorted by header name
     */
    public List<Header> getHeaderInfo(HttpServletRequest request, String site) {
        if (headerContentLoader != null) {
            headerContentLoader.ensureLoaded();
        }
        Map<String, Set<String>> fromCms = headerMap.getHeaderMapFromCMS();
        Set<String> allowedHeaders = fromCms == null ? Collections.emptySet()
                : fromCms.getOrDefault(site, Collections.emptySet());

        if (allowedHeaders.isEmpty()) {
            return Collections.emptyList();
        }

        return Collections.list(request.getHeaderNames()).stream()
                .filter(allowedHeaders::contains)
                .map(name -> {
                    String value = request.getHeader(name);

                    if (Constants.CLIENT_TYPE.equalsIgnoreCase(name)) {
                        value = clientVersionHelper.versionHelper(value);
                    }

                    return (Header) new BasicHeader(name, value);
                })
                .sorted(Comparator.comparing(Header::getName))
                .toList();
    }


}
