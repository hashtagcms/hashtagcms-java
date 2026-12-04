package org.hashtagcms.api.component;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Set;

/**
 * This is a component that contains CMS headers - Map of site vs headers of modules linked to site,
 * which are populated at startup via service
 * @see org.hashtagcms.api.service.HeaderContentLoaderService
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Component
public class HeaderMap {

    /**
     * A map containing parameter names as keys and their first values.
     */
    private Map<String, Set<String>> headerMapFromCMS;
}
