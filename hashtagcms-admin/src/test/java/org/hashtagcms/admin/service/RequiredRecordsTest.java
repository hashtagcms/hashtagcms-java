package org.hashtagcms.admin.service;

import org.hashtagcms.core.db.SqliteDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/** Records HashtagCMS can't run without can't be deleted; everything else can (same rules as PHP). */
class RequiredRecordsTest {

    @TempDir
    Path dir;

    private RequiredRecords rules;

    @BeforeEach
    void setUp() {
        JdbcTemplate jdbc = new JdbcTemplate(new SqliteDataSource("jdbc:sqlite:" + dir.resolve("cms.db")));
        jdbc.execute("CREATE TABLE sites (id INTEGER PRIMARY KEY, name TEXT, lang_id INT, platform_id INT, theme_id INT, category_id INT, deleted_at TEXT)");
        jdbc.execute("CREATE TABLE category_site (category_id INT, site_id INT, platform_id INT, theme_id INT, deleted_at TEXT)");
        jdbc.execute("CREATE TABLE hooks (id INTEGER PRIMARY KEY, name TEXT, alias TEXT, deleted_at TEXT)");
        jdbc.execute("CREATE TABLE module_site (site_id INT, hook_id INT, module_id INT, deleted_at TEXT)");
        jdbc.execute("CREATE TABLE themes (id INTEGER PRIMARY KEY, name TEXT, skeleton TEXT, deleted_at TEXT)");
        jdbc.execute("CREATE TABLE cms_modules (id INTEGER PRIMARY KEY, name TEXT, controller_name TEXT, parent_id INT, deleted_at TEXT)");
        jdbc.update("INSERT INTO sites VALUES (1,'Main',1,1,1,1,NULL),(2,'Shop',3,2,2,5,NULL),(3,'Gone',4,4,4,4,'2026-01-01')");
        jdbc.update("INSERT INTO category_site VALUES (7,2,2,6,NULL)");
        jdbc.update("INSERT INTO hooks VALUES (1,'Header','HOOK_HEADER',NULL),(2,'Right','HOOK_RIGHT',NULL),(3,'Spare','HOOK_SPARE',NULL)");
        jdbc.update("INSERT INTO module_site VALUES (1,2,9,NULL)");
        jdbc.update("INSERT INTO themes VALUES (1,'Modern','<div>%{cms.hook.HOOK_HEADER}%</div>',NULL),(8,'Spare','',NULL)");
        jdbc.update("INSERT INTO cms_modules VALUES (1,'Sites','site',0,NULL),(5,'Settings','setting',0,NULL),(12,'Roles','role',5,NULL),(20,'Festivals','festival',0,NULL)");
        rules = new RequiredRecords(jdbc);
    }

    @Test
    void recordOneOfSitesUsersLangsPlatformsIsKept() {
        assertThat(rules.deleteDenied("sites", 1L)).contains("Site 1");
        assertThat(rules.deleteDenied("users", 1L)).contains("User 1");
        assertThat(rules.deleteDenied("langs", 1L)).contains("Language 1");
        assertThat(rules.deleteDenied("platforms", "1")).contains("Platform 1");
        assertThat(rules.deleteDenied("sites", 2L)).isNull();
        assertThat(rules.deleteDenied("users", 2L)).isNull();
    }

    @Test
    void aSitesDefaultsAreKept() {
        assertThat(rules.deleteDenied("langs", 3L)).isEqualTo(
                "This language is the default language of Shop. Choose another default language for the site first.");
        assertThat(rules.deleteDenied("platforms", 2L)).contains("default platform of Shop");
        assertThat(rules.deleteDenied("themes", 2L)).contains("default theme of Shop");
        assertThat(rules.deleteDenied("categories", 5L)).contains("default category of Shop");
        // a deleted site no longer holds anything
        assertThat(rules.deleteDenied("langs", 4L)).isNull();
        assertThat(rules.deleteDenied("categories", 6L)).isNull();
    }

    @Test
    void themesAndHooksInUseAreKept() {
        assertThat(rules.deleteDenied("themes", 6L)).isEqualTo(
                "This theme is still used by 1 category. Give those categories another theme first.");
        assertThat(rules.deleteDenied("themes", 8L)).isNull();
        assertThat(rules.deleteDenied("hooks", 1L)).isEqualTo(
                "This hook is still used by the theme Modern. Remove it from those first.");
        assertThat(rules.deleteDenied("hooks", 2L)).isEqualTo(
                "This hook is still used by 1 module placement. Remove it from those first.");
        assertThat(rules.deleteDenied("hooks", 3L)).isNull();
    }

    @Test
    void coreAdminModulesAndTheirMenusAreKept() {
        assertThat(rules.deleteDenied("cms_modules", 1L)).contains("part of HashtagCMS itself");
        assertThat(rules.deleteDenied("cms_modules", 5L)).contains("holds Roles");
        assertThat(rules.deleteDenied("cms_modules", 20L)).isNull();
    }

    @Test
    void otherTablesAndOddIdsAreNotTouched() {
        assertThat(rules.deleteDenied("pages", 1L)).isNull();
        assertThat(rules.deleteDenied("sites", "abc")).isNull();
        assertThat(rules.deleteDenied(null, 1L)).isNull();
    }
}
