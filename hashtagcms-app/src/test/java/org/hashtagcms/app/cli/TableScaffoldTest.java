package org.hashtagcms.app.cli;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** cms:controller / cms:model / cms:validator read the live table (PHP parity) and the code they write compiles. */
class TableScaffoldTest {

    @TempDir
    Path dir;

    private DriverManagerDataSource dataSource;
    private CmsGeneratorCommands commands;

    @BeforeEach
    void setUp() {
        dataSource = new DriverManagerDataSource("jdbc:sqlite:" + dir.resolve("gen.db"));
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("CREATE TABLE zones (id INTEGER PRIMARY KEY AUTOINCREMENT, name varchar(255) NOT NULL)");
        jdbc.execute("CREATE TABLE currencies (id INTEGER PRIMARY KEY AUTOINCREMENT, name varchar(255) NOT NULL)");
        jdbc.execute("""
                CREATE TABLE products (
                  id INTEGER PRIMARY KEY AUTOINCREMENT,
                  zone_id bigint NOT NULL,
                  currency_id bigint DEFAULT NULL,
                  supplier_id bigint DEFAULT NULL,
                  sku varchar(64) NOT NULL,
                  price decimal(10,2) DEFAULT NULL,
                  stock integer NOT NULL DEFAULT '0',
                  is_active smallint DEFAULT '0',
                  description text,
                  launch_at timestamp NULL DEFAULT NULL,
                  brand_color varchar(7) DEFAULT NULL,
                  insert_by bigint DEFAULT NULL,
                  update_by bigint DEFAULT NULL,
                  created_at timestamp NULL DEFAULT NULL,
                  updated_at timestamp NULL DEFAULT NULL,
                  deleted_at timestamp NULL DEFAULT NULL)""");
        jdbc.execute("""
                CREATE TABLE product_langs (
                  product_id bigint NOT NULL,
                  lang_id bigint NOT NULL,
                  name varchar(120) NOT NULL,
                  summary varchar(255) DEFAULT NULL,
                  created_at timestamp NULL DEFAULT NULL,
                  updated_at timestamp NULL DEFAULT NULL,
                  deleted_at timestamp NULL DEFAULT NULL,
                  PRIMARY KEY (product_id, lang_id))""");
        jdbc.execute("CREATE TABLE notes (id INTEGER PRIMARY KEY AUTOINCREMENT, body text NOT NULL, created_at timestamp NULL)");
        commands = new CmsGeneratorCommands(dataSource);
    }

    @Test
    void rulesFollowPhp() {
        TableScaffold s = commands.scaffold("Product", null);
        assertThat(s.table).isEqualTo("products");
        assertThat(s.hasLang()).isTrue();
        Map<String, String> rules = s.rules();
        assertThat(rules).containsEntry("zone_id", "required|numeric")
                .containsEntry("currency_id", "nullable|numeric")
                .containsEntry("sku", "required|max:64|string")
                .containsEntry("price", "nullable|numeric")
                .containsEntry("stock", "nullable|numeric")
                .containsEntry("is_active", "nullable|integer")
                .containsEntry("launch_at", "nullable|date")
                .containsEntry("lang_name", "required|max:120|string")
                .containsEntry("lang_summary", "nullable|max:255|string")
                .doesNotContainKeys("id", "insert_by", "update_by", "created_at", "lang_product_id", "lang_lang_id", "description");
        assertThat(s.columns.stream().filter(c -> c.name().equals("is_active")).findFirst().orElseThrow().kind()).isEqualTo("checkbox");
        assertThat(s.columns.stream().filter(c -> c.name().equals("brand_color")).findFirst().orElseThrow().kind()).isEqualTo("color");
        assertThat(s.columns.stream().filter(c -> c.name().equals("description")).findFirst().orElseThrow().kind()).isEqualTo("textarea");
    }

    @Test
    void controllerUsesTheTablesRelationsAndLang() {
        TableScaffold s = commands.scaffold("Product", null);
        String src = s.controllerSource("com.example.admin", "com.example.model", "com.example.cmsmodel", "product");
        // zone and currency have CMS wrappers; supplier has none, so it stays a plain column.
        assertThat(src).contains("dataFields(\"id\", \"lang.name\", \"zone.name\", \"currency.name\", \"supplier_id\", \"sku\"")
                .contains("dataWith(\"lang\", \"zone\", \"currency\")")
                .contains("bindData(\"zones\", () -> zoneWrapper.read().get());")
                .contains("import org.hashtagcms.admin.cmsmodel.ZoneWrapper;")
                .contains("Map.entry(\"lang_name\", \"required|max:120|string\")")
                .contains("saveData.putIfAbsent(\"is_active\", 0);")
                .contains("saveData.put(\"launch_at\", parseDateTime(request.get(\"launch_at\")));")
                .contains("if (isCreate) saveData.put(\"insert_by\", userId);")
                .contains("langData.put(\"summary\", request.getOrDefault(\"lang_summary\", \"\"));")
                .contains("return saveWithLang(request, saveData, langData, model);");
        String view = s.templateSource("product", "com.example.cmsmodel");
        assertThat(view).contains("th:action=\"@{/admin/product/save}\"")
                .contains("th:each=\"o : ${zones}\"")
                .contains("type=\"checkbox\" id=\"is_active\"")
                .contains("type=\"datetime-local\" id=\"launch_at\"")
                .contains("type=\"color\" id=\"brand_color\"")
                .contains("name=\"lang_name\"");
    }

    @Test
    void missingTableSaysSo() {
        assertThat(commands.controller("Widget", null, null, "p", "m", "w", dir.toString(), false))
                .contains("No table widget or widgets");
    }

    @Test
    void generatedCodeCompiles() throws Exception {
        Path out = dir.resolve("generated");
        String o = out.toString();
        assertThat(commands.model("Product", null, "com.example.cmsmodel", "com.example.model", o, false)).contains("Created");
        assertThat(commands.controller("Product", null, null, "com.example.admin", "com.example.model", "com.example.cmsmodel", o, false))
                .contains("Created");
        assertThat(commands.validator("Product", null, "com.example.validation", o, false)).contains("Created");
        // A table with no _langs, no deleted_at and only created_at.
        assertThat(commands.model("Note", null, "com.example.cmsmodel", "com.example.model", o, false)).contains("Created");
        assertThat(commands.controller("Note", null, null, "com.example.admin", "com.example.model", "com.example.cmsmodel", o, false))
                .contains("Created");
        assertThat(out.resolve("templates/views/be/modern/product/addedit.html")).exists();

        List<String> files = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(out)) {
            walk.filter(p -> p.toString().endsWith(".java")).forEach(p -> files.add(p.toString()));
        }
        assertThat(files).hasSize(9);
        JavaCompiler javac = ToolProvider.getSystemJavaCompiler();
        List<String> args = new ArrayList<>(List.of("-d", dir.resolve("classes").toString(),
                "-cp", System.getProperty("java.class.path"), "-proc:full", "-Xlint:none"));
        args.addAll(files);
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        int code = javac.run(null, null, err, args.toArray(String[]::new));
        assertThat(code).as(err.toString()).isZero();
    }
}
