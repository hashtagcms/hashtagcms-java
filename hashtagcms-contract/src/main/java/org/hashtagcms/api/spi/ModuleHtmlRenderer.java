package org.hashtagcms.api.spi;

import org.hashtagcms.api.dto.ContentResponse;
import org.hashtagcms.api.dto.ModuleData;

import java.util.List;

/**
 * Renders modules of a loaded page to HTML through the page's theme views, as the website renders them. The frontend
 * module provides it; the API's {@code load-module} and {@code load-hook} use it for {@code format=html}. A server
 * without the frontend has none, and those requests answer that HTML is not available.
 */
public interface ModuleHtmlRenderer {

    /**
     * The HTML of {@code modules}, in the given order, rendered for {@code page} (its site, language, category and
     * theme). A module that fails to render is left out, as on the website. Theme CSS and JS are not included.
     */
    String renderModules(ContentResponse page, List<ModuleData> modules);
}
