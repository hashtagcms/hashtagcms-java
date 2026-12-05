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

    public AdminPermissionInterceptor(PermissionService permissionService) {
        this.permissionService = permissionService;
    }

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

        // Staff-only: the admin panel is for staff users; a logged-in Visitor is sent home.
        CustomUserDetails principal = currentUser();
        if (principal != null && principal.getUser() != null
                && principal.getUser().getUserType() != UserType.Staff) {
            log.info("[admin] non-staff user '{}' blocked from admin; redirecting home", principal.getUsername());
            response.sendRedirect(request.getContextPath() + "/");
            return false;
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
        String action = resolveAction(request, module);

        if (permissionService.can(userId, module, action)) {
            return true;
        }

        log.info("[admin] access denied: user={} module='{}' action='{}' uri={}",
                userId, module, action, request.getRequestURI());
        response.sendError(HttpServletResponse.SC_FORBIDDEN,
                "You do not have permission to " + action + " " + module + ".");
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
