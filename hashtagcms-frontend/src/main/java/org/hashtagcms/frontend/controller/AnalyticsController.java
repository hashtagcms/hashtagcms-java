package org.hashtagcms.frontend.controller;

import org.hashtagcms.core.event.UserVisitEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.Map;

/**
 * Analytics/KPI ingest — Java counterpart of the PHP {@code AnalyticsController}. On a
 * page/category view the client posts the ids and we publish a {@link UserVisitEvent};
 * the default {@code RecordUserVisitListener} records it (increments read counters), and
 * host apps can add their own {@code @EventListener}s (PHP fires the {@code UserVisit}
 * event the same way). External-API publishing is out of scope.
 */
@Controller
@RequiredArgsConstructor
public class AnalyticsController {

    private final ApplicationEventPublisher eventPublisher;

    @PostMapping({"/analytics/publish", "/kpi/publish"})
    @ResponseBody
    public ResponseEntity<?> publish(@RequestParam(name = "categoryId", required = false) Long categoryId,
                                     @RequestParam(name = "pageId", required = false) Long pageId) {
        if (categoryId != null && categoryId > 0) {
            eventPublisher.publishEvent(new UserVisitEvent("category", categoryId));
        }
        if (pageId != null && pageId > 0) {
            eventPublisher.publishEvent(new UserVisitEvent("page", pageId));
        }
        return ResponseEntity.ok(Map.of("success", true));
    }
}
