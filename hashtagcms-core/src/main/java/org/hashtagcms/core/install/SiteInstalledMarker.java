package org.hashtagcms.core.install;

import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Sets {@code site_props.site_installed = 1} for site 1, creating the row when it is missing, as PHP's
 * {@code InstallSteps} does. The row is an ordinary site property, so it can have been deleted; an UPDATE alone
 * would then change nothing.
 */
public final class SiteInstalledMarker {

    private SiteInstalledMarker() {
    }

    /** Marks site 1 installed. Returns true when the row had to be created. */
    public static boolean mark(JdbcTemplate jdbc) {
        int updated = jdbc.update("UPDATE site_props SET value = '1', deleted_at = NULL, updated_at = CURRENT_TIMESTAMP "
                + "WHERE site_id = 1 AND name = 'site_installed'");
        if (updated > 0) {
            return false;
        }
        jdbc.update("INSERT INTO site_props (site_id, platform_id, name, value, is_public, created_at, updated_at) "
                + "VALUES (1, 1, 'site_installed', '1', 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)");
        return true;
    }
}
