package org.hashtagcms.api.service;

import org.hashtagcms.support.exceptions.ErrorCode;
import org.hashtagcms.support.exceptions.ResourceNotFoundException;
import org.hashtagcms.core.model.Lang;
import org.hashtagcms.core.repo.jparepos.LangRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Service class responsible for retrieving language-related data from CMS.
 */
@Service
@Slf4j
public class LangService {

    @Autowired
    private LangRepository langRepository;

    /**
     * Retrieves language information by its ISO code.
     *
     * @param isoCode The ISO 639-1 language code (e.g., 'en' for English, 'es' for Spanish)
     * @param isCacheDown If true, bypasses the cache and retrieves directly from the database
     * @return Lang entity containing the language information
     * @throws ResourceNotFoundException if no language is found with the specified ISO code
     */
    public Lang getLangInfo(final String isoCode, boolean isCacheDown) {
        Lang lang = isCacheDown
                ? langRepository.findByIsoCode(isoCode)
                : langRepository.findByIsoCodeCached(isoCode);

        if (lang == null) {
            throw new ResourceNotFoundException(ErrorCode.RESOURCE_NOT_FOUND,
                    String.format("Language not found with isoCode : [%s]", isoCode));
        }

        return lang;
    }

    /**
     * Retrieves all available languages from CMS.
     *
     * @return List of Lang entities containing all available languages
     * @throws ResourceNotFoundException if no languages are found in the database
     */
    public List<Lang> getAllLanguages() {
        final List<Lang> lang = langRepository.findAll();
        if(lang.isEmpty()) {
            throw new ResourceNotFoundException(ErrorCode.RESOURCE_NOT_FOUND, "No langs found.");
        }
        return lang;
    }

}
