package org.hashtagcms.app.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.sql.DataSource;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;

/**
 * Before the CMS is installed, pages answer 503 "Site is not installed" with a link to the installer, as PHP's
 * {@code SiteConfigResolver} does, instead of a generic error from a database with no tables. The installer, the
 * API, static files and uploads pass through. Once an administrator exists the check is never made again.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class NotInstalledFilter extends OncePerRequestFilter {

    private final DataSource dataSource;

    @Value("${htcms.installer.enabled:true}")
    private boolean installerEnabled = true;

    @Value("${htcms.api.route-prefix:api/hashtagcms}")
    private String apiPrefix = "api/hashtagcms";

    /** Set once an administrator exists: from then on every request passes with no database check. */
    private volatile boolean installed;

    public NotInstalledFilter(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (installed) return true;
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (path.isEmpty()) path = "/";
        return passesThrough(path, apiPrefix);
    }

    /** Paths that never get the "not installed" page. */
    static boolean passesThrough(String path, String apiPrefix) {
        if (path.equals("/install") || path.startsWith("/install/")) return true;
        // Load balancer / container probes answer before install too.
        if (path.equals("/health")) return true;
        String api = apiPrefix == null ? "" : apiPrefix.replaceAll("^/+|/+$", "");
        if (!api.isEmpty() && (path.equals("/" + api) || path.startsWith("/" + api + "/"))) return true;
        for (String p : new String[]{"/assets/", "/uploads/", "/storage/", "/media/", "/webjars/", "/error", "/actuator"}) {
            if (path.startsWith(p)) return true;
        }
        // Static files (favicon.ico, robots.txt, theme css/js ...).
        String last = path.substring(path.lastIndexOf('/') + 1);
        return last.contains(".");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (isInstalled()) {
            chain.doFilter(request, response);
            return;
        }
        String installUrl = request.getContextPath() + "/install";
        response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setHeader("Cache-Control", "no-store");
        String accept = request.getHeader("Accept");
        if (accept != null && accept.contains("application/json") && !accept.contains("text/html")) {
            response.setContentType("application/json");
            response.getWriter().write("{\"message\":\"Site is not installed.\",\"install\":\""
                    + (installerEnabled ? installUrl : "./htcms cms:install") + "\"}");
            return;
        }
        response.setContentType("text/html;charset=UTF-8");
        String how = installerEnabled
                ? "Please visit <a href=\"" + installUrl + "\">" + installUrl + "</a> to set it up."
                : "Run <code>./htcms cms:install</code> to set it up.";
        response.getWriter().write("<!doctype html><html><head><meta charset=\"utf-8\"><title>Not installed</title></head>"
                + "<body style=\"font-family:sans-serif;padding:2rem\"><h1>Site is not installed</h1><p>" + how
                + "</p></body></html>");
    }

    /**
     * True when an administrator exists, the same test the installer uses. A database that can't be reached counts
     * as installed here, so the normal pages (and their own errors) show instead of a misleading install link.
     */
    boolean isInstalled() {
        if (installed) return true;
        boolean now;
        try (Connection c = dataSource.getConnection()) {
            now = InstallController.hasStaffUser(c);
        } catch (Exception e) {
            return true;
        }
        if (now) installed = true;
        return now;
    }
}
