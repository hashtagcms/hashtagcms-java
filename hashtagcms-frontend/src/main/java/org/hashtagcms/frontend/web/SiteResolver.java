package org.hashtagcms.frontend.web;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.hashtagcms.api.gateway.ContentGateway;
import org.hashtagcms.api.gateway.SiteHosts;
import org.hashtagcms.api.gateway.SiteRef;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Which site a request is for, by its host, as PHP's {@code SiteConfigResolver} finds it:
 *
 * <ol>
 *   <li>in {@code database} mode, the site whose {@code domain} is the request's address ({@code https://host:port},
 *       {@code host:port} or {@code host});</li>
 *   <li>then the site whose domain is the host when the scheme, port and a leading {@code www.} are ignored
 *       ({@link SiteHosts});</li>
 *   <li>the host's entry in {@code htcms.frontend.domains} ({@code host=context,...}, PHP {@code hashtagcms.domains}),
 *       matched the same way; in {@code api} mode the steps above find nothing, so every host must be here;</li>
 *   <li>{@code htcms.frontend.site} (PHP {@code hashtagcms.context} / {@code CONTEXT});</li>
 *   <li>(in {@code database} mode a context from these two settings counts only when a site has it)</li>
 *   <li>when the install has only one site, that site, with a warning in the log.</li>
 * </ol>
 *
 * <p>When nothing matches, {@link #context} is blank and the website answers "No site matches this domain".</p>
 */
@Slf4j
@Component
public class SiteResolver {

    /** Request attribute holding the resolved context, so a request resolves it once. */
    static final String ATTR_SITE = "htcms.siteContext";

    private final ContentGateway contentGateway;

    @Value("${htcms.frontend.domains:}")
    private String domainsSpec = "";

    @Value("${htcms.frontend.site:}")
    private String defaultSite = "";

    @org.springframework.beans.factory.annotation.Autowired
    public SiteResolver(ContentGateway contentGateway) {
        this.contentGateway = contentGateway;
    }

    public SiteResolver(ContentGateway contentGateway, String domainsSpec, String defaultSite) {
        this.contentGateway = contentGateway;
        this.domainsSpec = domainsSpec == null ? "" : domainsSpec;
        this.defaultSite = defaultSite == null ? "" : defaultSite;
    }

    /** The site context for the request, or blank when no site matches its host. */
    public String context(HttpServletRequest request) {
        Object cached = request.getAttribute(ATTR_SITE);
        if (cached instanceof String s) return s;
        String context = resolve(request);
        request.setAttribute(ATTR_SITE, context);
        return context;
    }

    /** {@code htcms.frontend.site}. */
    public String defaultSite() {
        return defaultSite;
    }

    private String resolve(HttpServletRequest request) {
        String host = request.getHeader("Host");
        if (host == null || host.isBlank()) {
            host = request.getServerName();
        }
        if (host != null && !host.isBlank()) {
            String scheme = request.getScheme();
            for (String candidate : new String[]{scheme + "://" + host, "http://" + host, "https://" + host, host}) {
                String context = lookup(() -> contentGateway.siteByDomain(candidate), candidate);
                if (context != null) {
                    return context;
                }
            }
            String context = lookup(() -> contentGateway.siteByHost(request.getServerName()), request.getServerName());
            if (context != null) {
                return context;
            }
        }
        String mapped = domainContext(domainsSpec, request.getServerName());
        if (mapped != null && exists(mapped)) {
            return mapped;
        }
        if (defaultSite != null && !defaultSite.isBlank() && exists(defaultSite.trim())) {
            return defaultSite.trim();
        }
        String only = lookup(contentGateway::onlySite, "only site");
        if (only != null) {
            String name = request.getServerName();
            if (warnedHosts.size() < 100 && warnedHosts.add(String.valueOf(name))) {
                log.warn("[frontend] No site has the domain '{}'; serving the only site ({}). Set the site's domain, "
                        + "or map the host in htcms.frontend.domains.", name, only);
            }
            return only;
        }
        return "";
    }

    /** Hosts already warned about, so the one-site fallback logs once per host. */
    private final java.util.Set<String> warnedHosts = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * Whether a site has this context. In {@code api} mode the frontend can't tell, so the configured context is
     * trusted, as before; in {@code database} mode a context with no site falls through to the next step, as in PHP.
     */
    private boolean exists(String context) {
        try {
            return contentGateway.siteCount() < 0 || contentGateway.siteByContext(context).isPresent();
        } catch (Exception e) {
            log.debug("[frontend] site lookup for context '{}' failed: {}", context, e.getMessage());
            return true;
        }
    }

    private static String lookup(java.util.function.Supplier<java.util.Optional<SiteRef>> query, String what) {
        try {
            return query.get().map(SiteRef::context).orElse(null);
        } catch (Exception e) {
            log.debug("[frontend] site lookup for '{}' failed: {}", what, e.getMessage());
            return null;
        }
    }

    /**
     * The site context fixed for {@code host} in {@code spec} ({@code host=context,...}), or null. Hosts compare
     * without port and leading {@code www.} ({@link SiteHosts}).
     */
    public static String domainContext(String spec, String host) {
        if (spec == null || spec.isBlank() || host == null || host.isBlank()) {
            return null;
        }
        for (String pair : spec.split(",")) {
            int eq = pair.indexOf('=');
            if (eq > 0 && SiteHosts.same(pair.substring(0, eq), host)) {
                String context = pair.substring(eq + 1).trim();
                return context.isEmpty() ? null : context;
            }
        }
        return null;
    }
}
