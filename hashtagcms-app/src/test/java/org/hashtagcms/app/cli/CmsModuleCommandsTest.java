package org.hashtagcms.app.cli;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for the pure code-generation logic of {@code cms:module}: field-spec
 * parsing, table pluralization, and the generated entity / controller / migration
 * sources. These guard the scaffolder without needing a Spring context or DB.
 */
class CmsModuleCommandsTest {

    // ── field-spec parsing ──────────────────────────────────────────────────────

    @Test
    void parsesFieldTypesToJavaAndSql() {
        List<CmsModuleCommands.Col> cols = CmsModuleCommands.parseFields(
                "logo:string,rank:int,active:bool,price:decimal,note:text,ref:long,when:date");
        assertEquals(7, cols.size());

        assertEquals("logo", cols.get(0).raw());
        assertEquals("String", cols.get(0).javaType());
        assertTrue(cols.get(0).sqlType().startsWith("varchar(255)"));

        assertEquals("Integer", cols.get(1).javaType());

        assertEquals("Byte", cols.get(2).javaType());
        assertTrue(cols.get(2).isBool());
        assertTrue(cols.get(2).sqlType().contains("tinyint"));

        assertEquals("Double", cols.get(3).javaType());   // decimal
        assertEquals("String", cols.get(4).javaType());   // text
        assertEquals("Long", cols.get(5).javaType());     // long
        assertEquals("Date", cols.get(6).javaType());     // date
    }

    @Test
    void fieldNameIsSnakeCasedWithCamelJavaName() {
        List<CmsModuleCommands.Col> cols = CmsModuleCommands.parseFields("isoCode:string");
        assertEquals("iso_code", cols.get(0).raw());
        assertEquals("isoCode", cols.get(0).javaName());
    }

    @Test
    void defaultTypeIsString() {
        assertEquals("String", CmsModuleCommands.parseFields("slug").get(0).javaType());
    }

    @Test
    void reservedFieldNamesAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> CmsModuleCommands.parseFields("name:string"));
        assertThrows(IllegalArgumentException.class, () -> CmsModuleCommands.parseFields("id:long"));
        assertThrows(IllegalArgumentException.class, () -> CmsModuleCommands.parseFields("created_at:date"));
    }

    @Test
    void unknownTypeIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> CmsModuleCommands.parseFields("data:blob"));
    }

    @Test
    void emptyOrNullSpecYieldsNoColumns() {
        assertTrue(CmsModuleCommands.parseFields("").isEmpty());
        assertTrue(CmsModuleCommands.parseFields(null).isEmpty());
    }

    // ── pluralization ───────────────────────────────────────────────────────────

    @Test
    void pluralizesTableNames() {
        assertEquals("brands", CmsModuleCommands.pluralize("brand"));
        assertEquals("countries", CmsModuleCommands.pluralize("country"));
        assertEquals("categories", CmsModuleCommands.pluralize("category"));
        assertEquals("boxes", CmsModuleCommands.pluralize("box"));
        assertEquals("dishes", CmsModuleCommands.pluralize("dish"));
        assertEquals("days", CmsModuleCommands.pluralize("day"));   // vowel + y → +s
    }

    // ── generated entity ────────────────────────────────────────────────────────

    @Test
    void entitySourceRendersTableAndImportsCrudTimePropOutsideCore() {
        List<CmsModuleCommands.Col> cols = CmsModuleCommands.parseFields("logo:string");
        String src = CmsModuleCommands.entitySource("org.hashtagcms.app.model", "Brand", "brands", true, cols);

        assertTrue(src.contains("package org.hashtagcms.app.model;"));
        assertTrue(src.contains("@Table(name = \"brands\")"));
        assertTrue(src.contains("class Brand extends CrudTimeProp"));
        assertTrue(src.contains("private String logo;"));
        assertTrue(src.contains("import org.hashtagcms.core.model.CrudTimeProp;"),
                "must import CrudTimeProp when generated outside core.model");
        assertFalse(src.contains("private String name;"),
                "multilingual entity has no name column (it lives in *Lang)");
    }

    @Test
    void entitySourceInCorePackageSkipsCrudTimePropImportAndKeepsName() {
        String src = CmsModuleCommands.entitySource("org.hashtagcms.core.model", "Zone", "zones", false, List.of());
        assertFalse(src.contains("import org.hashtagcms.core.model.CrudTimeProp;"));
        assertTrue(src.contains("private String name;"), "simple module keeps a name column");
    }

    // ── generated controller ────────────────────────────────────────────────────

    @Test
    void controllerSourceMultilingualUsesSaveWithLang() {
        List<CmsModuleCommands.Col> cols = CmsModuleCommands.parseFields("logo:string");
        String src = CmsModuleCommands.controllerSource("org.hashtagcms.admin.controller",
                "org.hashtagcms.core.model", "org.hashtagcms.admin.cmsmodel", "Brand", "brand", true, cols);

        assertTrue(src.contains("extends BaseController<Brand, Long>"));
        assertTrue(src.contains("@RequestMapping(\"/brand\")"));
        assertTrue(src.contains("saveWithLang(request, saveData, langData, model)"));
        assertTrue(src.contains("\"lang.name\""));
        assertTrue(src.contains("\"lang_name\", \"required|max:65\""));
    }

    @Test
    void controllerSourceSimpleUsesSaveEntityData() {
        String src = CmsModuleCommands.controllerSource("org.hashtagcms.admin.controller",
                "org.hashtagcms.core.model", "org.hashtagcms.admin.cmsmodel", "Tag", "tag", false, List.of());

        assertTrue(src.contains("return saveEntityData(request, saveData, model);"));
        assertTrue(src.contains("\"name\", \"required|max:255\""));
        assertFalse(src.contains("saveWithLang"));
    }

    // ── generated migration ─────────────────────────────────────────────────────

    @Test
    void migrationSourceMultilingualCreatesBothTablesWithFk() {
        List<CmsModuleCommands.Col> cols = CmsModuleCommands.parseFields("active:bool");
        String sql = CmsModuleCommands.migrationSource("brands", "brand_langs", "brand_id", true, cols);

        assertTrue(sql.contains("CREATE TABLE `brands`"));
        assertTrue(sql.contains("CREATE TABLE `brand_langs`"));
        assertTrue(sql.contains("`active` tinyint DEFAULT '0'"));
        assertTrue(sql.contains("PRIMARY KEY (`brand_id`,`lang_id`)"));
        assertTrue(sql.contains("FOREIGN KEY (`brand_id`) REFERENCES `brands` (`id`) ON DELETE CASCADE"));
    }

    @Test
    void migrationSourceSimpleHasNameColumnAndNoLangTable() {
        String sql = CmsModuleCommands.migrationSource("tags", "tag_langs", "tag_id", false, List.of());
        assertTrue(sql.contains("CREATE TABLE `tags`"));
        assertTrue(sql.contains("`name` varchar(255)"));
        assertFalse(sql.contains("CREATE TABLE `tag_langs`"));
    }

    @Test
    void postgresMigrationUsesPostgresTypesAndDeferrableForeignKey() {
        List<CmsModuleCommands.Col> cols = CmsModuleCommands.parseFields("active:bool,title:string,starts:date,qty:int");
        String sql = CmsModuleCommands.postgresMigrationSource("brands", "brand_langs", "brand_id", true, cols);

        assertTrue(sql.contains("\"id\" bigint GENERATED BY DEFAULT AS IDENTITY NOT NULL"));
        assertTrue(sql.contains("\"active\" smallint DEFAULT '0'"));
        assertTrue(sql.contains("\"title\" varchar(255) DEFAULT NULL"));
        assertTrue(sql.contains("\"starts\" timestamp(0) NULL DEFAULT NULL"));
        assertTrue(sql.contains("\"qty\" integer DEFAULT NULL"));
        assertTrue(sql.contains("REFERENCES \"brands\" (\"id\") ON DELETE CASCADE DEFERRABLE INITIALLY IMMEDIATE"));
        assertFalse(sql.contains("COLLATE"));
        assertFalse(sql.contains("`id`"));
    }

    @Test
    void sqliteMigrationRunsOnSqlite() throws Exception {
        List<CmsModuleCommands.Col> cols = CmsModuleCommands.parseFields("active:bool,title:string,starts:date,qty:int");
        String sql = CmsModuleCommands.sqliteMigrationSource("brands", "brand_langs", "brand_id", true, cols);

        assertTrue(sql.contains("\"id\" INTEGER PRIMARY KEY AUTOINCREMENT,"));
        assertFalse(sql.contains("PRIMARY KEY (\"id\")"));
        assertFalse(sql.contains("timestamp(0)"));
        assertTrue(sql.contains("DEFERRABLE INITIALLY DEFERRED"));
        try (java.sql.Connection c = java.sql.DriverManager.getConnection("jdbc:sqlite::memory:");
             java.sql.Statement st = c.createStatement()) {
            for (String statement : sql.split(";")) {
                String body = statement.lines().filter(l -> !l.startsWith("--")).collect(java.util.stream.Collectors.joining("\n")).strip();
                if (!body.isEmpty()) st.execute(body);
            }
            st.execute("INSERT INTO brands (active, title) VALUES (1, 'x')");
            st.execute("INSERT INTO brand_langs (brand_id, lang_id, name) VALUES (1, 1, 'x')");
        }
    }
}
