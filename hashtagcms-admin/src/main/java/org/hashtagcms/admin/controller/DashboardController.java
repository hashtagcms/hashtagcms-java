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
        data.put("canLogoutOtherDevices", otherDevicesLogout() != null);

        return viewRenderer.render(viewRenderer.view("dashboard/index"), data, model);
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<org.hashtagcms.support.security.OtherDevicesLogout> otherDevicesLogout;

    private org.hashtagcms.support.security.OtherDevicesLogout otherDevicesLogout() {
        return otherDevicesLogout == null ? null : otherDevicesLogout.getIfAvailable();
    }

    @org.springframework.beans.factory.annotation.Value("${htcms.admin.prefix:/admin}")
    private String adminPrefix;

    /**
     * "Log out other devices": signs the current user out on every other browser and device (their sessions and
     * remember-me cookies); this browser stays signed in.
     */
    @org.springframework.web.bind.annotation.PostMapping("/logout-other-devices")
    public String logoutOtherDevices(jakarta.servlet.http.HttpServletRequest request,
                                     jakarta.servlet.http.HttpServletResponse response,
                                     org.springframework.web.servlet.mvc.support.RedirectAttributes ra) {
        org.hashtagcms.support.security.OtherDevicesLogout logout = otherDevicesLogout();
        if (logout != null && logout.logoutOtherDevices(request, response) >= 0) {
            ra.addFlashAttribute("otherDevicesMessage", "You are now signed out on all your other devices.");
        }
        String prefix = adminPrefix == null || adminPrefix.isBlank() ? "/admin" : adminPrefix.trim();
        if (!prefix.startsWith("/")) prefix = "/" + prefix;
        while (prefix.length() > 1 && prefix.endsWith("/")) prefix = prefix.substring(0, prefix.length() - 1);
        return "redirect:" + prefix + "/dashboard";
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
