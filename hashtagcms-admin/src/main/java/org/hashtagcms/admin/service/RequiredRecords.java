package org.hashtagcms.admin.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Records HashtagCMS can't run without, which no one may delete from the admin:
 * <ul>
 *   <li>record 1 of sites, users, langs and platforms (the installer, the cms:* commands and fallbacks use them);</li>
 *   <li>what a site uses as its default: language, platform, theme and category;</li>
 *   <li>a theme that a category still uses, a hook that a module placement or a theme still uses;</li>
 *   <li>the core admin modules (and the menus that hold them), without which you could lock yourself out.</li>
 * </ul>
 * PHP has the same rules ({@code HashtagCms\Core\Policies\RequiredRecords}).
 */
@Service
public class RequiredRecords {

    /** Admin modules ({@code cms_modules.controller_name}) the admin can't work without. */
    public static final Set<String> CORE_ADMIN_MODULES = Set.of("dashboard", "site", "cmsmodule", "author", "role", "rolesright");

    private final JdbcTemplate jdbc;

    public RequiredRecords(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Why the record {@code id} of {@code table} may not be deleted, or null when it may. */
    public String deleteDenied(String table, Object id) {
        if (table == null || id == null) return null;
        long key;
        try {
            key = Long.parseLong(String.valueOf(id));
        } catch (NumberFormatException e) {
            return null;
        }
        try {
            return switch (table) {
                case "sites" -> key == 1 ? "Site 1 is the main site: the installer and the cms commands use it. It can't be deleted." : null;
                case "users" -> key == 1 ? "User 1 is the first admin account: the installer uses it. It can't be deleted." : null;
                case "langs" -> key == 1
                        ? "Language 1 is the base language: HashtagCMS falls back to it. It can't be deleted."
                        : siteDefault("lang_id", key, "language");
                case "platforms" -> key == 1
                        ? "Platform 1 is the base platform: HashtagCMS falls back to it. It can't be deleted."
                        : siteDefault("platform_id", key, "platform");
                case "categories" -> siteDefault("category_id", key, "category");
                case "themes" -> {
                    String d = siteDefault("theme_id", key, "theme");
                    yield d != null ? d : themeInUse(key);
                }
                case "hooks" -> hookInUse(key);
                case "cms_modules" -> coreModule(key);
                default -> null;
            };
        } catch (RuntimeException e) {
            // A table missing on an old install must not stop deletes it has nothing to do with.
            return null;
        }
    }

    private String siteDefault(String column, long id, String what) {
        List<String> sites = jdbc.queryForList(
                "SELECT name FROM sites WHERE " + column + " = ? AND deleted_at IS NULL ORDER BY id", String.class, id);
        if (sites.isEmpty()) return null;
        return "This " + what + " is the default " + what + " of " + String.join(", ", sites)
                + ". Choose another default " + what + " for the site first.";
    }

    private String themeInUse(long id) {
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM category_site WHERE theme_id = ? AND deleted_at IS NULL", Long.class, id);
        long n = count == null ? 0 : count;
        return n > 0 ? "This theme is still used by " + n + (n == 1 ? " category" : " categories")
                + ". Give those categories another theme first." : null;
    }

    private String hookInUse(long id) {
        List<String> aliases = jdbc.queryForList("SELECT alias FROM hooks WHERE id = ?", String.class, id);
        if (aliases.isEmpty()) return null;
        List<String> used = new ArrayList<>();
        Long placements = jdbc.queryForObject(
                "SELECT COUNT(*) FROM module_site WHERE hook_id = ? AND deleted_at IS NULL", Long.class, id);
        long p = placements == null ? 0 : placements;
        if (p > 0) used.add(p + " module " + (p == 1 ? "placement" : "placements"));
        String alias = aliases.get(0);
        if (alias != null && !alias.isEmpty()) {
            String marker = "cms.hook." + alias + "}";
            List<String> themes = new ArrayList<>();
            for (Map<String, Object> t : jdbc.queryForList(
                    "SELECT name, skeleton FROM themes WHERE deleted_at IS NULL ORDER BY id")) {
                Object skeleton = t.get("skeleton");
                if (skeleton != null && skeleton.toString().contains(marker)) themes.add(String.valueOf(t.get("name")));
            }
            if (!themes.isEmpty()) used.add((themes.size() == 1 ? "the theme " : "the themes ") + String.join(", ", themes));
        }
        return used.isEmpty() ? null
                : "This hook is still used by " + String.join(" and ", used) + ". Remove it from those first.";
    }

    private String coreModule(long id) {
        List<String> names = jdbc.queryForList("SELECT controller_name FROM cms_modules WHERE id = ?", String.class, id);
        if (names.isEmpty()) return null;
        String controller = names.get(0) == null ? "" : names.get(0).toLowerCase(Locale.ROOT);
        if (CORE_ADMIN_MODULES.contains(controller)) {
            return "This admin module is part of HashtagCMS itself: without it you could lock yourself out of the admin. It can't be deleted.";
        }
        List<String> children = new ArrayList<>();
        for (Map<String, Object> m : jdbc.queryForList(
                "SELECT name, controller_name FROM cms_modules WHERE parent_id = ? AND deleted_at IS NULL ORDER BY id", id)) {
            Object c = m.get("controller_name");
            if (c != null && CORE_ADMIN_MODULES.contains(c.toString().toLowerCase(Locale.ROOT))) children.add(String.valueOf(m.get("name")));
        }
        return children.isEmpty() ? null
                : "This admin menu holds " + String.join(", ", children) + ", which HashtagCMS needs. It can't be deleted.";
    }
}
