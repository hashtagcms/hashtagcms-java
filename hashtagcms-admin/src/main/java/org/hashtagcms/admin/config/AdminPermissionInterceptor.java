package org.hashtagcms.admin.config;

import org.hashtagcms.admin.service.PermissionService;
import org.hashtagcms.core.config.UserType;
import org.hashtagcms.core.security.CustomUserDetails;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Server-side RBAC guard for the admin panel (mirrors Laravel's per-module
 * permission checks). For every admin controller mapped to a CMS module it derives
 * the module (controller {@code @RequestMapping}) and the action (read/edit/delete/
 * publish) from the request, and denies (403) when the authenticated user lacks the
 * permission. Non-module controllers (dashboard, auth) are left untouched.
 */
@Slf4j
public class AdminPermissionInterceptor implements HandlerInterceptor {

    private final PermissionService permissionService;

    /** Session attribute holding the admin's chosen listing page size (PHP {@code cms_records_per_page}). */
    public static final String RECORDS_PER_PAGE = "cms_records_per_page";

    /** The site ids granted to a user ({@code site_user}); null skips the site check. */
    private final java.util.function.Function<Long, java.util.List<Long>> grantedSiteIds;

    public AdminPermissionInterceptor(PermissionService permissionService) {
        this(permissionService, null);
    }

    public AdminPermissionInterceptor(PermissionService permissionService,
                                      java.util.function.Function<Long, java.util.List<Long>> grantedSiteIds) {
        this.permissionService = permissionService;
        this.grantedSiteIds = grantedSiteIds;
    }

    /** Request attribute holding the admin module (controller name) being served, for {@code @cms.can(...)}. */
    public static final String CURRENT_MODULE = "htcms.admin.module";

    /** PHP {@code CmsModuleInfo}'s message for a module the user has not been granted. */
    public static final String NO_MODULE_ACCESS = "You don't have permission to access this module.";

    /** For a staff user who has a role but not one module grant: says what an administrator has to do. */
    public static final String NO_MODULES_GRANTED = "Your account has not been given access to any admin module yet. "
            + "Ask an administrator to grant it from Users, then Permission.";

    /** PHP {@code BeMiddleware}'s message for a staff user with no granted site. */
    public static final String NO_SITES = "User does not have access to any sites.";

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }

        // Layout preference handling (PHP BeMiddleware parity: ?layout=grid or ?layout=table)
        String layoutParam = request.getParameter("layout");
        if (layoutParam != null && !layoutParam.isBlank()) {
            String layout = "grid".equalsIgnoreCase(layoutParam) ? "grid" : "table";
            request.getSession().setAttribute("layout", layout);
        }

        // Records per page (PHP BeMiddleware: ?records_per_page=N, kept in the session, 1 to 200).
        String perPage = request.getParameter("records_per_page");
        if (perPage != null && !perPage.isBlank()) {
            try {
                long n = Math.max(1, Math.min(200, Long.parseLong(perPage.trim())));
                request.getSession().setAttribute(RECORDS_PER_PAGE, n);
            } catch (NumberFormatException ignored) {
                // not a number: keep the current page size
            }
        }

        // Staff-only: the admin panel is for staff users; a logged-in Visitor is refused (403).
        CustomUserDetails principal = currentUser();
        if (principal != null && principal.getUser() != null
                && principal.getUser().getUserType() != UserType.Staff) {
            // PHP BeMiddleware answers 403 here. A silent redirect home left the visitor guessing why.
            log.info("[admin] non-staff user '{}' blocked from admin", principal.getUsername());
            response.sendError(HttpServletResponse.SC_FORBIDDEN, NO_MODULE_ACCESS);
            return false;
        }

        // PHP BeMiddleware: a staff user who is not a super admin needs at least one granted site, and the admin's
        // current site must be one of them (else it moves to the first granted site).
        if (principal != null && principal.getUser() != null && grantedSiteIds != null
                && !isLogout(request) && !isSuperAdmin(principal)) {
            java.util.List<Long> sites = grantedSiteIds.apply(principal.getUserId());
            if (sites == null || sites.isEmpty()) {
                log.warn("[admin] access denied: user {} has no sites", principal.getUserId());
                response.sendError(HttpServletResponse.SC_FORBIDDEN, NO_SITES);
                return false;
            }
            if (!sites.contains(org.hashtagcms.core.eloquent.scope.SiteScope.currentSiteId())) {
                request.getSession().setAttribute(org.hashtagcms.core.eloquent.scope.SiteScope.SESSION_ATTRIBUTE, sites.get(0));
            }
        }

        RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(handlerMethod.getBeanType(), RequestMapping.class);
        if (mapping == null || mapping.value().length == 0) {
            return true; // not a module controller (e.g. auth endpoints)
        }
        String module = mapping.value()[0];
        module = module.startsWith("/") ? module.substring(1) : module;
        if (module.isBlank()) {
            return true; // e.g. dashboard
        }

        Long userId = currentUserId();
        request.setAttribute(CURRENT_MODULE, module);
        org.hashtagcms.common.web.AdminAction declared = AnnotatedElementUtils.findMergedAnnotation(
                handlerMethod.getMethod(), org.hashtagcms.common.web.AdminAction.class);
        String action = declared != null ? declared.value() : resolveAction(request, module);

        if (permissionService.can(userId, module, action)) {
            return true;
        }

        log.info("[admin] access denied: user={} module='{}' action='{}' uri={}",
                userId, module, action, request.getRequestURI());
        String message;
        if (!permissionService.hasAnyModule(userId)) {
            message = NO_MODULES_GRANTED;
        } else if ("read".equals(action)) {
            message = NO_MODULE_ACCESS;
        } else {
            message = "You do not have permission to " + action + " " + module + ".";
        }
        response.sendError(HttpServletResponse.SC_FORBIDDEN, message);
        return false;
    }

    /**
     * Pages that open a form for changing data. PHP checks {@code checkPolicy('edit')} on them (create/add/edit in
     * {@code HasCrudOperations::edit}, {@code SiteController::copysite}, {@code AuthorController::permission}), so a
     * read-only grant cannot open them even with GET.
     */
    static final java.util.Set<String> EDIT_FORMS = java.util.Set.of("create", "add", "edit", "copysite", "permission");

    /** Map the request to a permission action (read/edit/delete/publish). */
    static String resolveAction(HttpServletRequest request, String module) {
        String uri = request.getRequestURI();
        if (EDIT_FORMS.contains(actionSegment(uri, module))) {
            return "edit";
        }
        if (uri.contains("/destroy") || uri.contains("/delete")) {
            return "delete";
        }
        if (uri.contains("/publish")) {
            return "publish";
        }
        if ("POST".equalsIgnoreCase(request.getMethod())
                || uri.contains("/save") || uri.contains("/store")) {
            return "edit";
        }
        return "read";
    }

    /** The path segment after {@code /<module>/} (lower case), or "" when there is none. */
    static String actionSegment(String uri, String module) {
        if (uri == null || module == null || module.isBlank()) return "";
        String marker = "/" + module + "/";
        int at = uri.indexOf(marker);
        if (at < 0) return "";
        String rest = uri.substring(at + marker.length());
        int slash = rest.indexOf('/');
        return (slash < 0 ? rest : rest.substring(0, slash)).toLowerCase(java.util.Locale.ROOT);
    }

    /** Signing out stays possible for a user the site check turns away. */
    static boolean isLogout(HttpServletRequest request) {
        String uri = request.getRequestURI();
        return uri != null && uri.endsWith("/logout");
    }

    /** {@code UserOperations#isSuperAdmin}: the super-admin roles, or role id 1 (PHP {@code isSuperAdmin}). */
    static boolean isSuperAdmin(CustomUserDetails principal) {
        var roles = principal.getUser().getRoles();
        return roles != null && roles.stream().anyMatch(r ->
                "super-admin".equalsIgnoreCase(r.getName())
                        || "super-duper-admin".equalsIgnoreCase(r.getName())
                        || (r.getId() != null && r.getId() == 1L));
    }

    private Long currentUserId() {
        CustomUserDetails cud = currentUser();
        return cud != null ? cud.getUserId() : null;
    }

    private CustomUserDetails currentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof CustomUserDetails cud) {
            return cud;
        }
        return null;
    }

    @Override
    public void postHandle(HttpServletRequest request, HttpServletResponse response, Object handler,
                           org.springframework.web.servlet.ModelAndView modelAndView) throws Exception {
        if (modelAndView != null && modelAndView.getModel() != null) {
            String layout = (String) request.getSession().getAttribute("layout");
            if (layout == null || layout.isBlank()) {
                layout = "table";
            }
            if (!modelAndView.getModel().containsKey("layout")) {
                modelAndView.addObject("layout", layout);
            }
        }
    }
}
