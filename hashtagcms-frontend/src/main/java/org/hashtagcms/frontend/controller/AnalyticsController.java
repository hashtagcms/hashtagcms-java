package org.hashtagcms.frontend.controller;

import org.hashtagcms.api.gateway.InteractionGateway;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.Map;

/**
 * Analytics/KPI ingest — Java counterpart of the PHP {@code AnalyticsController}. On a
 * page/category view the client posts the ids and the {@link InteractionGateway} records it: in-process it publishes
 * a {@code UserVisitEvent};
 * the default {@code RecordUserVisitListener} records it (increments read counters), and
 * host apps can add their own {@code @EventListener}s (PHP fires the {@code UserVisit}
 * event the same way). External-API publishing is out of scope.
 */
@Controller
@org.hashtagcms.frontend.config.ConditionalOnFrontendPublicRoutes
@RequiredArgsConstructor
public class AnalyticsController {

    private final InteractionGateway interactionGateway;

    @PostMapping({"/analytics/publish", "/kpi/publish"})
    @ResponseBody
    public ResponseEntity<?> publish(@RequestParam(name = "categoryId", required = false) String categoryId,
                                     @RequestParam(name = "pageId", required = false) String pageId,
                                     @RequestBody(required = false) Map<String, Object> body) {
        // The SDK (HashtagCms.Analytics.trackCmsPage) posts JSON; a form post or query string works too.
        Long cId = id(categoryId != null ? categoryId : body != null ? body.get("categoryId") : null);
        Long pId = id(pageId != null ? pageId : body != null ? body.get("pageId") : null);
        if (cId != null && cId > 0) {
            interactionGateway.recordView("category", cId);
        }
        if (pId != null && pId > 0) {
            interactionGateway.recordView("page", pId);
        }
        return ResponseEntity.ok(Map.of("success", true));
    }

    private static Long id(Object value) {
        if (value instanceof Number n) {
            return n.longValue();
        }
        try {
            return value == null || String.valueOf(value).isBlank() ? null : Long.valueOf(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
