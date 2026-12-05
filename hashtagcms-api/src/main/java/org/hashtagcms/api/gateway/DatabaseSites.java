package org.hashtagcms.api.gateway;

import org.hashtagcms.core.model.Site;
import org.hashtagcms.core.repo.jparepos.SiteRepository;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Site context to site id for the database gateways. A blank or unknown context means site 1, as the frontend's
 * forms always did; ids are remembered, since a site's id never changes.
 */
class DatabaseSites {

    static final long DEFAULT_SITE_ID = 1L;

    private final SiteRepository siteRepository;
    private final ConcurrentHashMap<String, Long> ids = new ConcurrentHashMap<>();

    DatabaseSites(SiteRepository siteRepository) {
        this.siteRepository = siteRepository;
    }

    long id(String context) {
        String key = context == null ? "" : context.trim();
        return ids.computeIfAbsent(key, k -> {
            Site site = k.isEmpty() ? null : siteRepository.findByContext(k);
            return site != null && site.getId() != null ? site.getId() : DEFAULT_SITE_ID;
        });
    }

    /** The context itself, or site 1's context when it is blank. */
    String contextOrDefault(String context) {
        if (context != null && !context.isBlank()) return context.trim();
        return siteRepository.findById(DEFAULT_SITE_ID).map(Site::getContext).orElse(context);
    }
}
