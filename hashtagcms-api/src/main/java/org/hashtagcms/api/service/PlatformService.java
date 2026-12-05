package org.hashtagcms.api.service;

import org.hashtagcms.support.exceptions.ResourceNotFoundException;
import org.hashtagcms.core.model.Platform;
import org.hashtagcms.core.repo.jparepos.PlatformRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Service class responsible for retrieving platform-related data from CMS.
 */
@Service
public class PlatformService {

    @Autowired
    private PlatformRepository platformRepository;

    /**
     * Retrieves platform information by its linkRewrite.
     *
     * @param linkRewrite The URL-friendly identifier for the platform
     * @param isCacheDown If true, bypasses the cache and retrieves directly from the database
     * @return Platform entity
     * @throws ResourceNotFoundException if no platform is found with the specified link rewrite value
     */
    public Platform getPlatformInfo(final String linkRewrite, final boolean isCacheDown) {
        Platform platform = isCacheDown
                ? platformRepository.findByLinkRewrite(linkRewrite)
                : platformRepository.findByLinkRewriteCached(linkRewrite);

        if (platform == null) {
            throw new ResourceNotFoundException(String.format("Platform not found with name : [%s]", linkRewrite));
        }

        return platform;
    }

    /**
     * Retrieves all platforms associated with a given site.
     *
     * @param siteId The ID of the site for which to retrieve platforms
     * @param isCacheDown If true, bypasses the cache and retrieves directly from the database
     * @return List of Platform entities associated with the specified site
     * @throws ResourceNotFoundException if no platforms are found for the given site ID
     */
    public List<Platform> getAllPlatformForSite(final Long siteId, final boolean isCacheDown) {
        List<Platform> platformList = isCacheDown
                ? platformRepository.findAllBySiteId(siteId)
                : platformRepository.findAllBySiteIdCached(siteId);

        if (platformList.isEmpty()) {
            throw new ResourceNotFoundException(String.format("No platforms found for site Id : [%s]", siteId));
        }

        return platformList;
    }
}
