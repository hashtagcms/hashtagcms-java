package org.hashtagcms.api.gateway;

import java.io.Serializable;

/**
 * The few site fields the frontend needs before it has the site config.
 *
 * @param id             the site's id
 * @param context        the site's context, used in every API call
 * @param themeDirectory the directory of the site's default theme, for its 404 page; {@code null} when unknown
 */
public record SiteRef(Long id, String context, String themeDirectory) implements Serializable {
}
