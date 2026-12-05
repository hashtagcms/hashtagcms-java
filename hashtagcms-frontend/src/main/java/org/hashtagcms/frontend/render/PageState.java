package org.hashtagcms.frontend.render;

import org.hashtagcms.api.dto.ConfigData;
import org.hashtagcms.api.dto.MetaData;
import org.hashtagcms.api.dto.ModuleData;

import java.util.List;

/**
 * The page a {@link FrontendHelper} renders: its meta (site, language, platform, category, page, props), the site
 * config when the page controller loaded it, and the page's modules (for shared module data).
 */
public record PageState(MetaData meta, ConfigData config, List<ModuleData> modules) {
}
