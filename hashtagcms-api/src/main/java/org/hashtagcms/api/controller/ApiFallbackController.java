package org.hashtagcms.api.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.server.PathContainer;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.springframework.web.util.pattern.PathPattern;

import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Any other path under the API prefix answers JSON, as PHP's API does (QA 2026-12-07): 405 with an {@code Allow}
 * header when the path exists for other methods (GET on {@code private/cache/v1/clear-all}), else 404. Before, such
 * requests fell through to the frontend and got its HTML 404 page.
 *
 * <p>Mounted at {@code /**} under the API prefix ({@link org.hashtagcms.api.config.ApiWebConfig}); not registered
 * when the API sits at the site root, where it would swallow every page.</p>
 */
@RestController
@org.hashtagcms.api.config.ConditionalOnApiRoutes
// Not in command-line runs (./htcms), which start no web server and so have no handler mapping to look in.
@org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication(type = org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnExpression("'${htcms.api.route-prefix:api/hashtagcms}'.trim() != '' and '${htcms.api.route-prefix:api/hashtagcms}'.trim() != '/'")
public class ApiFallbackController {

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping handlerMapping;

    @RequestMapping("/**")
    public ResponseEntity<Map<String, Object>> fallback(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        PathContainer container = PathContainer.parsePath(path);
        Set<String> allowed = new TreeSet<>();
        for (Map.Entry<RequestMappingInfo, HandlerMethod> e : handlerMapping.getHandlerMethods().entrySet()) {
            if (e.getValue().getBeanType() == ApiFallbackController.class) continue;
            RequestMappingInfo info = e.getKey();
            if (info.getPathPatternsCondition() == null) continue;
            for (PathPattern pattern : info.getPathPatternsCondition().getPatterns()) {
                String text = pattern.getPatternString();
                // Only real routes: the frontend's catch-all patterns would match every path.
                if (text.contains("{*") || text.endsWith("/**") || text.contains("{p1")) continue;
                if (pattern.matches(container)) {
                    info.getMethodsCondition().getMethods().forEach(m -> allowed.add(m.name()));
                }
            }
        }
        allowed.remove(request.getMethod());
        allowed.remove("HEAD");
        allowed.remove("OPTIONS");
        if (!allowed.isEmpty()) {
            String allow = String.join(", ", allowed);
            return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                    .header(HttpHeaders.ALLOW, allow)
                    .body(Map.of("message", "Method not allowed. Use " + allow + ".", "status", 405));
        }
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", "Not found.", "status", 404));
    }
}
