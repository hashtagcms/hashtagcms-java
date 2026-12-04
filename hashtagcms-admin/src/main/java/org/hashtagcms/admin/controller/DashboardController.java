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

        long contactTodayCount = contactRepository.countTodayBySiteId(siteId, startOfToday);
        long subscriberTodayCount = subscriberRepository.countTodayBySiteId(siteId, startOfToday);
        long commentTodayCount = commentRepository.countTodayBySiteId(siteId, startOfToday);

        String contactToday = (contactTodayCount > 0) ? " ( " + contactTodayCount + " <span class='new'>new</span> )" : "";
        String subscriberToday = (subscriberTodayCount > 0) ? " ( " + subscriberTodayCount + " <span class='new'>new</span> )" : "";
        String commentToday = (commentTodayCount > 0) ? " ( " + commentTodayCount + " <span class='new'>new</span> )" : "";

        List<Map<String, Object>> dashboardData = List.of(
                Map.of(
                        "label", "Contacts" + contactToday,
                        "total", contactRepository.countBySiteIdAndDeletedAtIsNull(siteId),
                        "icon", "fa fa-telegram",
                        "link", "contact"
                ),
                Map.of(
                        "label", "Subscribers" + subscriberToday,
                        "total", subscriberRepository.countBySiteIdAndDeletedAtIsNull(siteId),
                        "icon", "fa fa-handshake-o",
                        "link", "subscriber"
                ),
                Map.of(
                        "label", "Comments" + commentToday,
                        "total", commentRepository.countBySiteIdAndDeletedAtIsNull(siteId),
                        "icon", "fa fa-comments-o",
                        "link", "comment"
                )
        );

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
}
