package org.hashtagcms.frontend.web;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.hashtagcms.api.gateway.ContentGateway;
import org.hashtagcms.api.gateway.SiteRef;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Which site a request is for, by its host (PHP {@code hashtagcms.domains}):
 *
 * <ol>
 *   <li>the host's entry in {@code htcms.frontend.domains} ({@code host=context,...});</li>
 *   <li>in {@code database} mode, the site whose {@code domain} is the host ({@link ContentGateway#siteByDomain});
 *       in {@code api} mode that lookup finds nothing, so every host the frontend serves must be in the map;</li>
 *   <li>else {@code htcms.frontend.site}, which may be blank (the default site in {@code database} mode).</li>
 * </ol>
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

    /** The site context for the request, or {@code htcms.frontend.site} (possibly blank) when the host is unknown. */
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
        String mapped = domainContext(domainsSpec, request.getServerName());
        if (mapped != null) {
            return mapped;
        }
        String host = request.getHeader("Host");
        if (host != null && !host.isBlank()) {
            String scheme = request.getScheme();
            for (String candidate : new String[]{scheme + "://" + host, "http://" + host, "https://" + host, host}) {
                try {
                    String context = contentGateway.siteByDomain(candidate).map(SiteRef::context).orElse(null);
                    if (context != null) {
                        return context;
                    }
                } catch (Exception e) {
                    log.debug("[frontend] site lookup for '{}' failed: {}", candidate, e.getMessage());
                }
            }
        }
        return defaultSite;
    }

    /** The site context fixed for {@code host} in {@code spec} ({@code host=context,...}), or null. */
    public static String domainContext(String spec, String host) {
        if (spec == null || spec.isBlank() || host == null || host.isBlank()) {
            return null;
        }
        for (String pair : spec.split(",")) {
            int eq = pair.indexOf('=');
            if (eq > 0 && pair.substring(0, eq).trim().equalsIgnoreCase(host.trim())) {
                String context = pair.substring(eq + 1).trim();
                return context.isEmpty() ? null : context;
            }
        }
        return null;
    }
}
