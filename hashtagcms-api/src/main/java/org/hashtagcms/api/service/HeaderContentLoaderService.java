package org.hashtagcms.api.service;

import org.hashtagcms.api.component.HeaderMap;
import org.hashtagcms.core.model.HeaderContent;
import org.hashtagcms.core.repo.jparepos.HeaderRepository;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Service class responsible for loading and caching CMS header content.
 * This service initializes and maintains a map of header content
 * that can be used across the application for consistent header rendering.
 */
@Service
public class HeaderContentLoaderService {

    private static final Logger logger = LoggerFactory.getLogger(HeaderContentLoaderService.class);

    @Autowired
    private HeaderRepository headerRepository;

    /**
     * This holds CMS headers in format - Map of site vs headers of modules linked to site.
     */
    @Autowired
    private HeaderMap headerMap;

    /**
     * Loads and caches all CMS headers (headers required by modules to load data) during application startup.
     *
     * <p>The method processes each header's content as a JSON object and creates a mapping
     * of site context to header names. This map is used when loading modules,
     * to check which headers are required for the said module.</p>
     *
     */
    /** False until the headers were read from a database that has the CMS tables. */
    private volatile boolean loaded;

    /**
     * Loads the headers if startup could not (the database was not installed yet). An install run from the command
     * line in another process (for example {@code docker compose exec app ... cms:install}) then needs no restart.
     */
    public void ensureLoaded() {
        if (!loaded) {
            synchronized (this) {
                if (!loaded) getCmsHeaders();
            }
        }
    }

    private boolean hasSites() {
        try {
            return headerRepository.countSites() > 0;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Reads the headers again on next use, e.g. after the installer changed a site's context. */
    public void reload() {
        loaded = false;
    }

    /** Reads the headers again once the CMS is installed from the browser in this process. */
    @EventListener(org.hashtagcms.core.event.HashtagCmsInstalledEvent.class)
    public void onInstalled() {
        getCmsHeaders();
    }

    @EventListener(ApplicationReadyEvent.class)
    public void getCmsHeaders() {
        List<HeaderContent> headerContentList;
        try {
            headerContentList = headerRepository.getCmsHeaders();
        } catch (org.springframework.dao.DataAccessException ex) {
            // A fresh database (before ./htcms cms:install) has no tables yet; don't abort startup.
            logger.warn("CMS headers not loaded (schema not installed yet?): {}", ex.getMostSpecificCause().getMessage());
            headerMap.setHeaderMapFromCMS(new HashMap<>());
            return;
        }

        Map<String, Set<String>> headerMapFromCms = new HashMap<>();

        for (HeaderContent headerContent : headerContentList) {
            String context = headerContent.getContext();
            try {
                JSONObject headerObject = new JSONObject(headerContent.getHeaders());
                headerObject.keys().forEachRemaining(key -> {
                    headerMapFromCms.computeIfAbsent(context, k -> new HashSet<>());
                    headerMapFromCms.get(context).add(key);
                });
            } catch (Exception ex) {
                logger.error("Error in getCmsHeaders function: {}", ex.getMessage());
            }
        }

        headerMap.setHeaderMapFromCMS(headerMapFromCms);
        // Done only once the database has sites: on a migrated but unseeded database, try again on next use.
        loaded = headerContentList.isEmpty() ? hasSites() : true;
        logger.debug("Context-Header Map created on startup: {}", headerMapFromCms);
    }
}
