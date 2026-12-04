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
        logger.debug("Context-Header Map created on startup: {}", headerMapFromCms);
    }
}
