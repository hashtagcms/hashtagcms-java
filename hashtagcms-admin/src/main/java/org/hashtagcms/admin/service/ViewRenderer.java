package org.hashtagcms.admin.service;

import org.hashtagcms.admin.config.AdminUiConfig;
import org.hashtagcms.core.dto.CMSModuleDTO;
import org.hashtagcms.core.model.User;
import org.hashtagcms.core.repo.jparepos.CMSModulesRepository;
import org.hashtagcms.core.repo.jparepos.UserRepository;
import org.hashtagcms.core.security.CustomUserDetails;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Component
@Slf4j
public class ViewRenderer {

    /** This build's version (Maven writes pom.properties into every jar), shown in the admin footer and sidebar. */
    static final String CMS_VERSION = readVersion();

    private static String readVersion() {
        try (java.io.InputStream in = ViewRenderer.class.getResourceAsStream(
                "/META-INF/maven/org.hashtagcms/hashtagcms-admin/pom.properties")) {
            if (in != null) {
                java.util.Properties p = new java.util.Properties();
                p.load(in);
                String v = p.getProperty("version");
                if (v != null && !v.isBlank()) return v;
            }
        } catch (java.io.IOException ignored) {
            // fall through
        }
        String v = ViewRenderer.class.getPackage().getImplementationVersion();
        return v != null ? v : "dev";
    }


    @Autowired
    private UserRepository userRepository;
    @Autowired
    private CMSModulesRepository cmsModulesRepository;
    @Autowired
    private AdminUiConfig uiConfig;
    @Autowired
    private tools.jackson.databind.ObjectMapper objectMapper;

    /** Optional dev convenience: force this user id when nobody is authenticated. */
    @org.springframework.beans.factory.annotation.Value("${htcms.admin.dev-user-id:#{null}}")
    private Integer devUserId;

    public String render(final String viewName, final Map<String, Object> data, final Model model) {
        User user = getUser();
        Long siteId = 1L;
        java.util.Set<String> rights = java.util.Set.of();
        if (user != null) {
            model.addAttribute("username", user.getName());
            siteId = getActiveAdminSiteId();
            model.addAttribute("currentUserSite", siteId);
            List<Long> userRoles = userRepository.findRoleIdsByUserId(user.getId());
            boolean isAdmin = userRoles.contains(1L) || userRoles.contains(2L);
            model.addAttribute("isAdmin", isAdmin);
            rights = resolveUserRights(user, isAdmin);
        } else {
            model.addAttribute("username", "Guest");
            model.addAttribute("currentUserSite", 1L);
            model.addAttribute("isAdmin", false);
        }
        model.addAttribute("userRights", rights);
        model.addAttribute("user_rights", rights);

        Long langId = 1L;
        try {
            org.springframework.web.context.request.RequestAttributes attr = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
            if (attr instanceof org.springframework.web.context.request.ServletRequestAttributes sAttrs) {
                jakarta.servlet.http.HttpSession session = sAttrs.getRequest().getSession(false);
                if (session != null) {
                    Object lid = session.getAttribute("lang_id");
                    if (lid == null) lid = session.getAttribute("admin_language_id");
                    if (lid instanceof Number n) langId = n.longValue();
                    else if (lid != null && !lid.toString().isBlank()) {
                        try { langId = Long.parseLong(lid.toString().trim()); } catch (NumberFormatException ignored) {}
                    }
                }
            }
        } catch (Exception ignored) {}
        model.addAttribute("currentUserLang", langId);

        // Layout defaults for views/be/modern/index.html & common fragments
        model.addAttribute("siteLabel", data.getOrDefault("siteLabel", uiConfig != null ? uiConfig.getSiteLabel() : "HashtagCMS"));
        model.addAttribute("basePath", data.getOrDefault("basePath", (uiConfig != null && uiConfig.getContextPath() != null) ? uiConfig.getContextPath() : ""));
        model.addAttribute("adminPrefix", data.getOrDefault("adminPrefix", (uiConfig != null && uiConfig.getAdminPrefix() != null) ? uiConfig.getAdminPrefix() : "/admin"));
        model.addAttribute("apiPrefix", data.getOrDefault("apiPrefix", (uiConfig != null && uiConfig.getApiPrefix() != null) ? uiConfig.getApiPrefix() : ""));
        model.addAttribute("adminConfig", data.getOrDefault("adminConfig", uiConfig != null ? uiConfig.getFullAdminConfig() : Map.of()));
        List<CMSModuleDTO> adminModules = buildModuleHierarchy();
        model.addAttribute("adminModules", adminModules);
        Object allModules = data.containsKey("allModules") ? data.get("allModules") : adminModules;
        model.addAttribute("allModules", allModules);

        // Current module (mirrors PHP request()->module_info): the module for the
        // active controller WITH its children, so common/index can render the
        // child-module grid (<info-boxes>) and the title bar. Resolved from the
        // module hierarchy by the controller name a group-landing controller passes.
        Object controllerName = data.get("controllerName");
        if (controllerName == null && data.get("activeController") != null) {
            controllerName = data.get("activeController");
        }
        if (controllerName == null && data.get("moduleName") != null) {
            controllerName = data.get("moduleName");
        }
        CMSModuleDTO current = null;
        if (controllerName != null && adminModules != null) {
            current = findModuleByController(adminModules, controllerName.toString());
            if (current != null && !data.containsKey("moduleName")) {
                model.addAttribute("moduleName", current.getName());
            }
        }
        if (current == null && controllerName != null) {
            current = new CMSModuleDTO();
            current.setName(data.getOrDefault("moduleName", controllerName).toString());
            current.setController_name(controllerName.toString());
        }
        model.addAttribute("moduleInfo", current);
        model.addAttribute("controllerName", controllerName != null ? controllerName : "");
        model.addAttribute("activeController", controllerName != null ? controllerName : "");

        String cmsVersion = CMS_VERSION;
        model.addAttribute("cmsVersion", cmsVersion);
        model.addAttribute("adminVersion", data.getOrDefault("adminVersion", cmsVersion));

        model.addAttribute("json", new JsonHelper(objectMapper));
        model.addAllAttributes(data);

        // Ensure userRights and user_rights are always non-empty if user is logged in
        Object existingRights = model.getAttribute("userRights");
        if (existingRights == null || (existingRights instanceof java.util.Collection<?> c && c.isEmpty())) {
            existingRights = model.getAttribute("user_rights");
        }
        if (existingRights == null || (existingRights instanceof java.util.Collection<?> c && c.isEmpty())) {
            existingRights = rights;
        }
        model.addAttribute("userRights", existingRights);
        model.addAttribute("user_rights", existingRights);

        if (model.getAttribute("controllerName") == null || model.getAttribute("controllerName").toString().isEmpty()) {
            model.addAttribute("controllerName", controllerName != null ? controllerName : "");
        }
        if (model.getAttribute("activeController") == null || model.getAttribute("activeController").toString().isEmpty()) {
            model.addAttribute("activeController", controllerName != null ? controllerName : "");
        }
        if (model.getAttribute("moduleInfo") == null) {
            model.addAttribute("moduleInfo", current);
        }
        // Layout preference (request param > session > data > "table")
        String layout = null;
        org.springframework.web.context.request.RequestAttributes requestAttributes =
                org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
        if (requestAttributes instanceof org.springframework.web.context.request.ServletRequestAttributes servletRequestAttributes) {
            jakarta.servlet.http.HttpServletRequest req = servletRequestAttributes.getRequest();
            String layoutParam = req.getParameter("layout");
            if (layoutParam != null && !layoutParam.isBlank()) {
                layout = "grid".equalsIgnoreCase(layoutParam) ? "grid" : "table";
                req.getSession().setAttribute("layout", layout);
            } else if (req.getSession(false) != null && req.getSession(false).getAttribute("layout") != null) {
                layout = (String) req.getSession(false).getAttribute("layout");
            }

            // Also check query param 'q' if searchParams is not already provided
            String qParam = req.getParameter("q");
            if (qParam != null && !qParam.isBlank()) {
                Object existingSearchParams = data.get("searchParams");
                if (existingSearchParams == null || (existingSearchParams instanceof Map<?, ?> m && m.isEmpty())) {
                    Map<String, String> parsed = parseSearchParams(qParam, req);
                    data.put("searchParams", parsed);
                }
            }
        }
        if (layout == null) {
            layout = data.containsKey("layout") && data.get("layout") != null ? data.get("layout").toString() : "table";
        }
        model.addAttribute("layout", layout);
        data.put("layout", layout);
        model.addAttribute("searchParams", data.getOrDefault("searchParams", Map.of()));

        return viewName;
    }

    private Map<String, String> parseSearchParams(String query, jakarta.servlet.http.HttpServletRequest req) {
        String trimmed = query != null ? query.trim() : "";
        if (trimmed.startsWith("{")) {
            try {
                return objectMapper.readValue(trimmed, new tools.jackson.core.type.TypeReference<>() {});
            } catch (Exception ignored) {
                try {
                    String decoded = java.net.URLDecoder.decode(trimmed, java.nio.charset.StandardCharsets.UTF_8);
                    return objectMapper.readValue(decoded, new tools.jackson.core.type.TypeReference<>() {});
                } catch (Exception ignored2) {}
            }
        }
        Map<String, String> map = new HashMap<>();
        map.put("f", req.getParameter("f") != null ? req.getParameter("f") : "id");
        map.put("o", req.getParameter("o") != null ? req.getParameter("o") : "=");
        map.put("q", trimmed);
        return map;
    }

    /**
     * Resolves a theme-relative view name to a full template path using the
     * configured admin theme ({@code htcms.admin.resource_dir}, e.g. {@code be/modern}).
     * This keeps controllers theme-agnostic — switching the theme property re-points
     * every view without code changes.
     *
     * @param relativePath e.g. {@code "dashboard/index"} or {@code "country/addedit"}
     * @return e.g. {@code "views/be/modern/dashboard/index"}
     */
    public String view(final String relativePath) {
        String resourceDir = (uiConfig != null && uiConfig.getResourceDir() != null)
                ? uiConfig.getResourceDir() : "be/modern";
        return "views/" + resourceDir + "/" + relativePath;
    }

    /**
     * Checks if a theme-relative template HTML file exists on classpath.
     *
     * @param relativePath e.g. {@code "category/listing"}
     * @return true if exists, false otherwise
     */
    public boolean viewExists(final String relativePath) {
        String path = view(relativePath);
        return getClass().getResource("/templates/" + path + ".html") != null
                || Thread.currentThread().getContextClassLoader().getResource("templates/" + path + ".html") != null;
    }

    public Long getActiveAdminSiteId() {
        // The site picked in the admin's site switcher (session "admin_site_id", the same
        // value SiteScope filters data by) wins; otherwise the user's own site.
        Long chosen = chosenAdminSiteId();
        if (chosen != null) {
            return chosen;
        }
        User user = getUser();
        if (user != null) {
            Long siteId = userRepository.getSiteForUser(user.getId());
            if (siteId != null) {
                return siteId;
            }
        }
        return 1L;
    }

    private static Long chosenAdminSiteId() {
        try {
            var attrs = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
            if (attrs instanceof org.springframework.web.context.request.ServletRequestAttributes sa) {
                var session = sa.getRequest().getSession(false);
                Object value = session != null
                        ? session.getAttribute(org.hashtagcms.core.eloquent.scope.SiteScope.SESSION_ATTRIBUTE) : null;
                if (value instanceof Number n) return n.longValue();
                if (value != null && !value.toString().isBlank()) return Long.valueOf(value.toString().trim());
            }
        } catch (Exception ignored) {
            // no request (background thread) or a malformed value: fall back
        }
        return null;
    }

    /**
     * The current admin user, resolved from the Spring Security context (the
     * logged-in staff user). For local development a fixed user can be forced via
     * {@code htcms.admin.dev-user-id} when no one is authenticated.
     */
    public User getUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof CustomUserDetails cud) {
            return cud.getUser();
        }
        if (devUserId != null) {
            return userRepository.findById(devUserId).orElse(null);
        }
        return null;
    }

    /**
     * CRUD rights (read/edit/delete/approve/publish) for a user. Super-admin/admin
     * get every right; others get the union of their roles' permissions.
     */
    public java.util.Set<String> resolveUserRights(final User user, final boolean isAdmin) {
        if (isAdmin) {
            return java.util.Set.of("read", "edit", "delete", "approve", "publish");
        }
        java.util.Set<String> rights = userRepository.getUserRightsByEmail(user.getEmail());
        return rights != null ? rights : java.util.Set.of();
    }

    /** Rights for the currently authenticated admin user (used by /admin/get-user-rights). */
    public java.util.Set<String> currentUserRights() {
        User user = getUser();
        if (user == null) {
            return java.util.Set.of();
        }
        return resolveUserRights(user, canSeeAllModules(user));
    }

    /** Roles 1 (super-admin) and 2 (admin) see every module; others are filtered by cms_permissions. */
    private boolean canSeeAllModules(final User user) {
        List<Long> roles = userRepository.findRoleIdsByUserId(user.getId());
        return roles.contains(1L) || roles.contains(2L);
    }

    private List<CMSModuleDTO> buildModuleHierarchy() {
        return buildModuleHierarchy(getUser());
    }

    /** Find a module by its controller name anywhere in the (nested) hierarchy. */
    private CMSModuleDTO findModuleByController(final List<?> modules, final String controllerName) {
        if (modules == null || controllerName == null) {
            return null;
        }
        for (Object o : modules) {
            if (o instanceof CMSModuleDTO m) {
                if (controllerName.equalsIgnoreCase(m.getController_name())) {
                    return m;
                }
                CMSModuleDTO nested = findModuleByController(m.getChild(), controllerName);
                if (nested != null) {
                    return nested;
                }
            }
        }
        return null;
    }

    /**
     * Builds the admin menu tree the given user may see. Super-admin/admin see all
     * modules; other roles see only modules granted via {@code cms_permissions}
     * (parents of granted modules are retained so the menu groups still render).
     */
    private List<CMSModuleDTO> buildModuleHierarchy(final User user) {
        if (cmsModulesRepository == null) {
            return Collections.emptyList();
        }
        try {
            List<CMSModuleDTO> flat = cmsModulesRepository.findAllDTOs();

            if (user != null && !canSeeAllModules(user)) {
                java.util.Set<Long> allowed = userRepository.getUserModules(user.getId()).stream()
                        .map(p -> p.getId().getModuleId())
                        .collect(Collectors.toCollection(java.util.HashSet::new));
                // Retain parents of granted modules so menu groups still appear.
                Map<Long, CMSModuleDTO> byId = flat.stream()
                        .collect(Collectors.toMap(CMSModuleDTO::getId, m -> m, (a, b) -> a));
                java.util.Set<Long> visible = new java.util.HashSet<>(allowed);
                for (Long id : allowed) {
                    CMSModuleDTO m = byId.get(id);
                    while (m != null && m.getParent_id() != null) {
                        visible.add(m.getParent_id());
                        m = byId.get(m.getParent_id());
                    }
                }
                flat = flat.stream().filter(m -> visible.contains(m.getId())).toList();
            }

            Map<Long, CMSModuleDTO> map = flat.stream()
                    .collect(Collectors.toMap(CMSModuleDTO::getId, m -> m, (a, b) -> a));

            return flat.stream().filter(m -> {
                if (m.getParent_id() != null && map.containsKey(m.getParent_id())) {
                    map.get(m.getParent_id()).getChild().add(m);
                    return false;
                }
                return true;
            }).toList();
        } catch (Exception e) {
            log.warn("Failed to build CMS module hierarchy: {}", e.getMessage());
            return Collections.emptyList();
        }
    }

    public record JsonHelper(tools.jackson.databind.ObjectMapper mapper) {
        public String encode(Object data) {
            try {
                return mapper.writeValueAsString(data);
            } catch (Throwable e) {
                return "[]";
            }
        }
    }
}
