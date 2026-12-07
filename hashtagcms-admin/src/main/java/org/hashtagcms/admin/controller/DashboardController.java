package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.config.AdminProperties;
import org.hashtagcms.admin.service.ViewRenderer;
import org.hashtagcms.core.repo.jparepos.*;
import org.hashtagcms.common.web.HashtagAdminController;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

/**
 * Default {@code /admin} and {@code /admin/dashboard} controller.
 * Registered as an overridable default bean in {@code AdminAutoConfiguration}.
 * Replicates PHP HashtagCMS DashboardController.
 */
@Slf4j
@HashtagAdminController
@RequestMapping({"", "/dashboard"})
@RequiredArgsConstructor
public class DashboardController {

    private final ContactRepository contactRepository;
    private final SubscriberRepository subscriberRepository;
    private final CommentRepository commentRepository;
    private final CategoryRepository categoryRepository;
    private final PageRepository pageRepository;
    private final ViewRenderer viewRenderer;
    private final AdminProperties adminProperties;

    @GetMapping({"", "/"})
    public String index(Model model) {
        Long siteId = viewRenderer.getActiveAdminSiteId();

        Date startOfToday = Date.from(LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant());

        // Show a tile only to users who can open that module: the counts are data, and the links would 403 (QA 2026-12-07).
        Long userId = viewRenderer.getUser() != null ? viewRenderer.getUser().getId() : null;
        List<Map<String, Object>> dashboardData = new java.util.ArrayList<>();
        if (canRead(userId, "contact")) {
            dashboardData.add(tile("Contacts", contactRepository.countTodayBySiteId(siteId, startOfToday),
                    contactRepository.countBySiteIdAndDeletedAtIsNull(siteId), "fa fa-telegram", "contact"));
        }
        if (canRead(userId, "subscriber")) {
            dashboardData.add(tile("Subscribers", subscriberRepository.countTodayBySiteId(siteId, startOfToday),
                    subscriberRepository.countBySiteIdAndDeletedAtIsNull(siteId), "fa fa-handshake-o", "subscriber"));
        }
        if (canRead(userId, "comment")) {
            dashboardData.add(tile("Comments", commentRepository.countTodayBySiteId(siteId, startOfToday),
                    commentRepository.countBySiteIdAndDeletedAtIsNull(siteId), "fa fa-comments-o", "comment"));
        }

        // PHP: config('hashtagcmsadmin.chartPages')
        int topPageLimit = adminProperties.getChartPages() > 0 ? adminProperties.getChartPages() : 10;
        List<Map<String, Object>> topCategories = categoryRepository.findTopCategoriesByReadCount(topPageLimit);
        List<Map<String, Object>> topPages = pageRepository.findTopPagesByReadCount(topPageLimit);

        Map<String, Object> graphData = new HashMap<>();
        graphData.put("categories", topCategories != null ? topCategories : List.of());
        graphData.put("pages", topPages != null ? topPages : List.of());

        Map<String, Object> data = new HashMap<>();
        data.put("moduleName", "Dashboard");
        data.put("data", dashboardData);
        data.put("graphData", graphData);

        return viewRenderer.render(viewRenderer.view("dashboard/index"), data, model);
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.hashtagcms.admin.service.PermissionService permissionService;

    private boolean canRead(Long userId, String module) {
        return permissionService == null || userId == null || permissionService.can(userId, module, "read");
    }

    private static Map<String, Object> tile(String label, long today, long total, String icon, String link) {
        return Map.of(
                "label", label + (today > 0 ? " ( " + today + " <span class='new'>new</span> )" : ""),
                "total", total,
                "icon", icon,
                "link", link);
    }
}
