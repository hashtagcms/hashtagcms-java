package org.hashtagcms.admin.service;

import jakarta.servlet.http.HttpServletRequest;
import org.hashtagcms.admin.baseoperations.UserOperations;
import org.hashtagcms.admin.config.AdminPermissionInterceptor;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * The admin policy for templates, Thymeleaf's answer to Blade's {@code @can}:
 * <pre>{@code
 * <a th:if="${@cms.can('download')}" ...>Download</a>
 * <button th:if="${@cms.can('edit', row)}" ...>Edit</button>
 * <a th:if="${@cms.can('read', null, 'page')}" ...>Pages</a>
 * }</pre>
 * It asks {@link PermissionService} about the module the request is for (set by the admin permission
 * interceptor), or about the module named in the third argument.
 */
@Component("cms")
public class CmsTemplatePolicy {

    private final PermissionService permissionService;
    private final UserOperations userOperations;

    public CmsTemplatePolicy(PermissionService permissionService, UserOperations userOperations) {
        this.permissionService = permissionService;
        this.userOperations = userOperations;
    }

    /** Whether the signed-in user may perform {@code action} on the current admin module. */
    public boolean can(String action) {
        return can(action, null, null);
    }

    /** {@link #can(String)} for one record. */
    public boolean can(String action, Object record) {
        return can(action, record, null);
    }

    /** {@link #can(String, Object)} on the module with this controller name (null: the current module). */
    public boolean can(String action, Object record, String module) {
        String target = module != null ? module : currentModule();
        return target != null && permissionService.can(userOperations.getUserId(), target, action, record);
    }

    private static String currentModule() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            HttpServletRequest request = attrs.getRequest();
            Object module = request.getAttribute(AdminPermissionInterceptor.CURRENT_MODULE);
            return module != null ? module.toString() : null;
        }
        return null;
    }
}
