package org.hashtagcms.api.service;

import org.hashtagcms.support.exceptions.ResourceNotFoundException;
import org.hashtagcms.core.model.Site;
import org.hashtagcms.core.model.SiteProp;
import org.hashtagcms.core.repo.jparepos.SitePropRepository;
import org.hashtagcms.core.repo.jparepos.SiteRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Service class responsible for retrieving site-related data from CMS.
 */
@Service
public class SiteInfoService {

    @Autowired
    private SiteRepository siteRepository;


    @Autowired
    private SitePropRepository sitePropRepository;

    /**
     * Retrieves site information by context and language ID.
     *
     * @param context The context of the site to retrieve
     * @param langId The language ID for which to retrieve the site information
     * @param isCacheDown If true, bypasses the cache and retrieves directly from the database
     * @return Site entity containing the site information
     * @throws ResourceNotFoundException if no site is found for the given context and language
     */
    public Site getSiteInfo(final String context, final long langId, final boolean isCacheDown) {
        final Site site = isCacheDown
                ? siteRepository.findByContextAndLang(context, langId)
                : siteRepository.findByContextAndLangCached(context, langId);

        if (site == null) {
            throw new ResourceNotFoundException(String.format("Site not found with name : [%s] for lang : [%s]", context, langId));
        }

        return site;
    }


    /**
     * Retrieves site information by context.
     *
     * @param context The context path of the site to retrieve
     * @param isCacheDown If true, bypasses the cache and retrieves directly from the database
     * @return Site entity containing the site information
     * @throws ResourceNotFoundException if no site is found for the given context
     */
    public Site getSiteInfo(final String context, final boolean isCacheDown) {
        final Site site = isCacheDown
                ? siteRepository.findByContext(context)
                : siteRepository.findByContextCached(context);

        if (site == null) {
            throw new ResourceNotFoundException(String.format("Site not found with name : [%s]", context));
        }

        return site;
    }

    /**
     * Retrieves a list of site properties for a specific site and platform.
     *
     * @param siteId The ID of the site for which to retrieve properties
     * @param platformId The ID of the platform for which to retrieve properties
     * @param isCacheDown If true, bypasses the cache and retrieves directly from the database;
     *                   if false, uses the cached version if available
     * @return List of site properties
     */
    public List<SiteProp> getSitePropList(final long siteId, final long platformId, final boolean isCacheDown) {
        return isCacheDown
                ? sitePropRepository.findBySiteAndPlatformIsPublic(siteId, platformId, (byte) 1)
                : sitePropRepository.findBySiteAndPlatformIsPublicCached(siteId, platformId, (byte) 1);
    }

}
