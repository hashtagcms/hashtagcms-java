package org.hashtagcms.app.cli;

import org.hashtagcms.core.model.CMSModules;
import org.hashtagcms.core.repo.jparepos.CMSModulesRepository;
import org.springframework.shell.core.command.annotation.Argument;
import org.springframework.shell.core.command.annotation.Command;
import org.springframework.shell.core.command.annotation.Option;
import org.springframework.stereotype.Component;

import java.io.Console;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * {@code cms:module} — the Java counterpart of the PHP interactive wizard that
 * creates an admin-panel module. Unlike the single-file generators
 * ({@code cms:controller}, {@code cms:model}, …), this command scaffolds an
 * <b>entire</b> CRUD module in one shot:
 *
 * <ol>
 *   <li>JPA entity ({@code hashtagcms-core/.../model/&lt;Name&gt;.java}) — plus a
 *       {@code &lt;Name&gt;Lang} entity when {@code --with-lang} is given;</li>
 *   <li>Eloquent wrapper ({@code hashtagcms-admin/.../cmsmodel/&lt;Name&gt;Wrapper.java})
 *       — plus {@code &lt;Name&gt;LangWrapper};</li>
 *   <li>Admin controller extending {@code BaseController} with a working
 *       {@code /save} handler;</li>
 *   <li>the {@code addedit.html} form template;</li>
 *   <li>a Flyway migration for MySQL, one for PostgreSQL and one for SQLite
 *       ({@code db/hashtagcms/{mysql,postgresql,sqlite}/V&lt;n&gt;__create_&lt;table&gt;.sql}, applied by {@code cms:upgrade --migrate} or {@code htcms.db.migrate=true});</li>
 *   <li>the {@code cms_modules} row that drives the left-nav and routing.</li>
 * </ol>
 *
 * <p>Because a generated controller carries {@code @HashtagAdminController} (it is
 * not in {@code AdminAutoConfiguration}'s exclude list) and the wrapper carries
 * {@code @EloquentModel} ({@code @Component}), both are picked up by component
 * scanning automatically — no configuration file needs editing.</p>
 *
 * <p>When run inside the HashtagCMS monorepo the files are written straight into
 * {@code hashtagcms-core} / {@code hashtagcms-admin}. Elsewhere (a consuming app)
 * they are written under {@code --output} (default {@code generated/}) using the
 * {@code org.hashtagcms.app.*} packages; move them into your source tree. Existing
 * files are never overwritten without {@code --force}.</p>
 *
 * <p>Examples:
 * <pre>
 * ./htcms cms:module --name Brands --controller brand --with-lang --fields "logo:string,rank:int,active:bool"
 * ./htcms cms:module --name Tags --controller tag --fields "slug:string"
 * ./htcms cms:module --name Products --controller product --dry-run
 * </pre></p>
 */
@Component
public class CmsModuleCommands {

    private final CMSModulesRepository modulesRepository;

    public CmsModuleCommands(CMSModulesRepository modulesRepository) {
        this.modulesRepository = modulesRepository;
    }

    @Command(name = "cms:module", description = "[#CMS]: Scaffold a full admin module (entity, wrapper, controller, view, migration, menu row)", group = "HashtagCMS")
    public String module(
            @Option(longName = "name", description = "Menu label, e.g. Products") String name,
            @Option(longName = "controller", description = "Controller/URL segment (singular, lower-case), e.g. product") String controller,
            @Option(longName = "sub-title", description = "Sub-title shown in the UI") String subTitle,
            @Option(longName = "icon", description = "Font Awesome icon css", defaultValue = "fa fa-cube") String icon,
            @Option(longName = "parent-id", description = "Parent module id (0 = top level)", defaultValue = "0") long parentId,
            @Option(longName = "position", description = "Sort position", defaultValue = "100") long position,
            @Option(longName = "fields", description = "Scalar columns as name[:type][,name[:type]…]; types: string,text,int,long,bool,decimal,date", defaultValue = "") String fields,
            @Option(longName = "with-lang", description = "Create a translatable *Lang table (name lives per-language)", defaultValue = "false") boolean withLang,
            @Option(longName = "output", description = "Output directory used only outside the monorepo", defaultValue = "generated") String output,
            @Option(longName = "skip-db-row", description = "Do not insert the cms_modules menu row", defaultValue = "false") boolean skipDbRow,
            @Option(longName = "dry-run", description = "Print what would be created without writing anything", defaultValue = "false") boolean dryRun,
            @Option(longName = "force", description = "Overwrite files that already exist", defaultValue = "false") boolean force) {

        Console console = System.console();
        name = orPrompt(console, name, "Module label (e.g. Products)");
        controller = orPrompt(console, controller, "Controller name (e.g. product)");
        if (isBlank(name) || isBlank(controller)) {
            return "Aborted: --name and --controller are required (no terminal available to prompt).";
        }
        if (isBlank(subTitle)) {
            subTitle = "Manage " + name.toLowerCase();
        }

        String seg = controller.trim().toLowerCase();          // url segment / controller_name, e.g. "brand"
        String cls = capitalize(toCamel(seg));                  // entity/controller class base, e.g. "Brand"
        String mainTable = pluralize(toSnake(seg));             // e.g. "brands"
        String langTable = toSnake(seg) + "_langs";             // e.g. "brand_langs"
        String fkCol = toSnake(seg) + "_id";                    // e.g. "brand_id"

        List<Col> cols;
        try {
            cols = parseFields(fields);
        } catch (IllegalArgumentException e) {
            return "Aborted: " + e.getMessage();
        }

        Layout layout = resolveLayout(output);

        // ── Build file plan ──────────────────────────────────────────────────────
        List<Gen> plan = new ArrayList<>();

        plan.add(new Gen(
                layout.modelDir.resolve(cls + ".java"),
                entitySource(layout.entityPkg, cls, mainTable, withLang, cols)));

        if (withLang) {
            plan.add(new Gen(
                    layout.modelDir.resolve(cls + "Lang.java"),
                    langEntitySource(layout.entityPkg, cls, langTable, fkCol)));
        }

        plan.add(new Gen(
                layout.cmsmodelDir.resolve(cls + "Wrapper.java"),
                wrapperSource(layout.wrapperPkg, layout.entityPkg, cls, withLang)));

        if (withLang) {
            plan.add(new Gen(
                    layout.cmsmodelDir.resolve(cls + "LangWrapper.java"),
                    langWrapperSource(layout.wrapperPkg, layout.entityPkg, cls)));
        }

        plan.add(new Gen(
                layout.controllerDir.resolve(cls + "Controller.java"),
                controllerSource(layout.controllerPkg, layout.entityPkg, layout.wrapperPkg, cls, seg, withLang, cols)));

        plan.add(new Gen(
                layout.templateDir(seg).resolve("addedit.html"),
                templateSource(name, seg, withLang, cols)));

        // One migration per supported database, same version in each folder.
        Path mysqlDir = layout.migrationDir.resolve("mysql");
        Path postgresDir = layout.migrationDir.resolve("postgresql");
        Path sqliteDir = layout.migrationDir.resolve("sqlite");
        String migrationVersion = nextMigrationVersion(mysqlDir, postgresDir, sqliteDir);
        String migrationFile = "V" + migrationVersion + "__create_" + mainTable + ".sql";
        plan.add(new Gen(mysqlDir.resolve(migrationFile),
                migrationSource(mainTable, langTable, fkCol, withLang, cols)));
        plan.add(new Gen(postgresDir.resolve(migrationFile),
                postgresMigrationSource(mainTable, langTable, fkCol, withLang, cols)));
        plan.add(new Gen(sqliteDir.resolve(migrationFile),
                sqliteMigrationSource(mainTable, langTable, fkCol, withLang, cols)));

        // ── Dry run: just describe ────────────────────────────────────────────────
        StringBuilder out = new StringBuilder();
        if (dryRun) {
            out.append("[dry-run] Would scaffold module '").append(name)
               .append("' (controller '").append(seg).append("', ")
               .append(withLang ? "multilingual" : "simple").append("):\n\n");
            for (Gen g : plan) {
                out.append("  + ").append(rel(g.path)).append('\n');
            }
            if (!skipDbRow) {
                out.append("  + cms_modules row (name='").append(name)
                   .append("', controller_name='").append(seg).append("')\n");
            }
            out.append("\nRun again without --dry-run to write these files.");
            return out.toString();
        }

        // ── Write files ───────────────────────────────────────────────────────────
        int created = 0, skipped = 0;
        List<String> results = new ArrayList<>();
        for (Gen g : plan) {
            try {
                Files.createDirectories(g.path.getParent());
                if (Files.exists(g.path) && !force) {
                    results.add("  = skip (exists): " + rel(g.path));
                    skipped++;
                    continue;
                }
                Files.writeString(g.path, g.content);
                results.add("  + " + rel(g.path));
                created++;
            } catch (IOException e) {
                results.add("  ! FAILED " + rel(g.path) + " — " + e.getMessage());
            }
        }

        out.append("Scaffolded module '").append(name).append("' — ")
           .append(created).append(" file(s) created")
           .append(skipped > 0 ? (", " + skipped + " skipped (use --force)") : "")
           .append(":\n").append(String.join("\n", results)).append('\n');

        // ── Insert the menu row ─────────────────────────────────────────────────────
        if (skipDbRow) {
            out.append("\nMenu row skipped (--skip-db-row). Add it later with:\n")
               .append("  ./htcms cms:module --name ").append(quote(name))
               .append(" --controller ").append(seg).append(" --skip-db-row=false … (files already exist, use --force to regenerate)\n");
        } else {
            try {
                if (modulesRepository.findByControllerName(seg) != null) {
                    out.append("\nMenu: a cms_modules row for controller '").append(seg).append("' already exists — left unchanged.");
                } else {
                    CMSModules module = CMSModules.builder()
                            .name(name)
                            .controllerName(seg)
                            .subTitle(subTitle)
                            .parentId(parentId)
                            .iconCss(icon)
                            .position(position)
                            .build();
                    module = modulesRepository.save(module);
                    out.append("\nMenu: created cms_modules row (id ").append(module.getId())
                       .append(", parent ").append(parentId).append(").");
                }
            } catch (Exception e) {
                out.append("\nMenu: could NOT insert cms_modules row (").append(e.getMessage())
                   .append("). Files were still generated. Re-run with a reachable database, or insert the row by hand.");
            }
        }

        // ── Next steps ────────────────────────────────────────────────────────────
        out.append("\n\nNext steps:\n")
           .append("  1. Review the generated files").append(layout.monorepo ? "" : " under " + output + "/ and move them into your source tree").append(".\n")
           .append("  2. Rebuild:  ./htcms build   (or  mvn -DskipTests package)\n")
           .append("  3. Apply the migration: ./htcms cms:upgrade --migrate (or start with HTCMS_DB_MIGRATE=true).\n")
           .append("  4. Restart the app — the new module appears in the left-nav.\n");
        if (!withLang) {
            out.append("\nTip: pass --with-lang to make the name translatable, and --fields \"col:type,…\" to add columns.");
        }
        return out.toString();
    }

    // ═══════════════════════════════════════════════════════════════════════════════
    //  Source templates
    // ═══════════════════════════════════════════════════════════════════════════════

    static String entitySource(String pkg, String cls, String table, boolean withLang, List<Col> cols) {
        StringBuilder fieldsJava = new StringBuilder();
        if (!withLang) {
            fieldsJava.append("    private String name;\n");
        }
        boolean needDate = false;
        for (Col c : cols) {
            fieldsJava.append("    private ").append(c.javaType).append(' ').append(c.javaName).append(";\n");
            if ("Date".equals(c.javaType)) needDate = true;
        }
        String dateImport = needDate ? "import java.util.Date;\n" : "";
        String crudImport = "org.hashtagcms.core.model".equals(pkg) ? "" : "import org.hashtagcms.core.model.CrudTimeProp;\n";
        return tpl("""
                package @@PKG@@;

                import jakarta.persistence.*;
                import lombok.*;
                @@CRUD_IMPORT@@
                import java.io.Serializable;
                @@DATE_IMPORT@@
                /**
                 * @@CLS@@ entity. Generated by `cms:module`.
                 * Extends CrudTimeProp (created_at / updated_at / deleted_at + reflective PK).
                 * Add relations (@ManyToOne / @ManyToMany) here as needed.
                 */
                @EqualsAndHashCode(callSuper = true)
                @Entity
                @Table(name = "@@TABLE@@")
                @Builder
                @AllArgsConstructor
                @NoArgsConstructor
                @Data
                public class @@CLS@@ extends CrudTimeProp implements Serializable {

                    @Id
                    @GeneratedValue(strategy = GenerationType.IDENTITY)
                    private Long id;
                @@FIELDS@@
                    @Override
                    public Long getPrimaryKey() {
                        return id;
                    }
                }
                """, Map.of(
                "PKG", pkg,
                "CLS", cls,
                "TABLE", table,
                "CRUD_IMPORT", crudImport,
                "DATE_IMPORT", dateImport,
                "FIELDS", fieldsJava.toString()));
    }

    private static String langEntitySource(String pkg, String cls, String langTable, String fkCol) {
        String idField = toCamel(fkCol);          // e.g. brandId
        String crudImport = "org.hashtagcms.core.model".equals(pkg) ? "" : "import org.hashtagcms.core.model.CrudTimeProp;\n";
        return tpl("""
                package @@PKG@@;

                import com.fasterxml.jackson.annotation.JsonBackReference;
                import com.fasterxml.jackson.annotation.JsonUnwrapped;
                import jakarta.persistence.*;
                import lombok.*;
                @@CRUD_IMPORT@@
                import java.io.Serializable;

                /**
                 * Per-language translations for @@CLS@@. Generated by `cms:module`.
                 * Composite key (@@FK@@, lang_id); the translatable label is `name`.
                 */
                @EqualsAndHashCode(callSuper = true)
                @Entity
                @Table(name = "@@LANG_TABLE@@")
                @Builder
                @AllArgsConstructor
                @NoArgsConstructor
                @Data
                public class @@CLS@@Lang extends CrudTimeProp implements Serializable {

                    @EqualsAndHashCode
                    @Embeddable
                    @Data
                    public static class @@CLS@@LangId implements Serializable {
                        private Long @@ID_FIELD@@;
                        private Long langId;
                    }

                    @EmbeddedId
                    @JsonUnwrapped
                    private @@CLS@@LangId @@LC@@LangId;

                    private String name;

                    @ManyToOne
                    @MapsId("@@ID_FIELD@@")
                    @JoinColumn(name = "@@FK@@")
                    @JsonBackReference
                    @@CLS@@ @@LC@@;

                    @Override
                    public @@CLS@@LangId getPrimaryKey() {
                        return @@LC@@LangId;
                    }

                    @Override
                    public boolean enableSoftDelete() {
                        return false;
                    }
                }
                """, Map.of(
                "PKG", pkg,
                "CLS", cls,
                "LC", decapitalize(cls),
                "LANG_TABLE", langTable,
                "FK", fkCol,
                "CRUD_IMPORT", crudImport,
                "ID_FIELD", idField));
    }

    private static String wrapperSource(String pkg, String entityPkg, String cls, boolean withLang) {
        if (withLang) {
            return tpl("""
                    package @@PKG@@;

                    import org.hashtagcms.core.eloquent.EloquentWrapper;
                    import org.hashtagcms.core.eloquent.RelationConfig;
                    import org.hashtagcms.core.annotations.EloquentModel;
                    import @@ENTITY_PKG@@.@@CLS@@;

                    /**
                     * Eloquent-style wrapper for @@CLS@@. Generated by `cms:module`.
                     * @EloquentModel makes it a Spring @Component, so it is auto-discovered.
                     * Declare more relations (belongsTo / hasMany / belongsToMany) as needed.
                     */
                    @EloquentModel
                    public class @@CLS@@Wrapper extends EloquentWrapper<@@CLS@@> {

                        public @@CLS@@Wrapper(@@CLS@@LangWrapper @@LC@@Lang) {
                            super(@@CLS@@.class);
                            super.hasOne("lang", @@LC@@Lang);
                            super.hasMany("langs", @@LC@@Lang, RelationConfig::disableGlobalScope);
                            super.enableSoftDelete();
                        }
                    }
                    """, Map.of(
                    "PKG", pkg,
                    "ENTITY_PKG", entityPkg,
                    "CLS", cls,
                    "LC", decapitalize(cls)));
        }
        return tpl("""
                package @@PKG@@;

                import org.hashtagcms.core.eloquent.EloquentWrapper;
                import org.hashtagcms.core.annotations.EloquentModel;
                import @@ENTITY_PKG@@.@@CLS@@;

                /**
                 * Eloquent-style wrapper for @@CLS@@. Generated by `cms:module`.
                 * @EloquentModel makes it a Spring @Component, so it is auto-discovered.
                 * Declare relations (belongsTo / hasMany / belongsToMany) as needed.
                 */
                @EloquentModel
                public class @@CLS@@Wrapper extends EloquentWrapper<@@CLS@@> {

                    public @@CLS@@Wrapper() {
                        super(@@CLS@@.class);
                        super.enableSoftDelete();
                    }
                }
                """, Map.of(
                "PKG", pkg,
                "ENTITY_PKG", entityPkg,
                "CLS", cls));
    }

    private static String langWrapperSource(String pkg, String entityPkg, String cls) {
        return tpl("""
                package @@PKG@@;

                import org.hashtagcms.core.eloquent.EloquentWrapper;
                import org.hashtagcms.core.eloquent.scope.LangScope;
                import org.hashtagcms.core.annotations.EloquentModel;
                import @@ENTITY_PKG@@.@@CLS@@Lang;

                /**
                 * Wrapper for @@CLS@@Lang. Generated by `cms:module`.
                 * Registers the language global scope so `lang` resolves to the
                 * current request language automatically.
                 */
                @EloquentModel
                public class @@CLS@@LangWrapper extends EloquentWrapper<@@CLS@@Lang> {

                    public @@CLS@@LangWrapper() {
                        super(@@CLS@@Lang.class);
                        super.addGlobalScope("lang", new LangScope<@@CLS@@Lang>());
                    }
                }
                """, Map.of(
                "PKG", pkg,
                "ENTITY_PKG", entityPkg,
                "CLS", cls));
    }

    static String controllerSource(String pkg, String entityPkg, String wrapperPkg, String cls, String seg,
                                           boolean withLang, List<Col> cols) {
        // Listing columns
        List<String> dataFields = new ArrayList<>();
        dataFields.add("id");
        dataFields.add(withLang ? "lang.name" : "name");
        for (Col c : cols) dataFields.add(c.raw);
        dataFields.add("updated_at");
        String dataFieldsStr = quoteJoin(dataFields);

        // pick() keys
        List<String> pickKeys = new ArrayList<>();
        pickKeys.add("id");
        if (!withLang) pickKeys.add("name");
        for (Col c : cols) pickKeys.add(c.raw);
        String pickStr = quoteJoin(pickKeys);

        String dataWith = withLang ? "        dataWith(\"lang\");\n" : "";

        // Validation rules + save body
        // saveTail: first line gets the 8-space indent from the template placeholder;
        // any subsequent line carries its own 8-space indent.
        String validationRules;
        String saveTail;
        if (withLang) {
            validationRules = "\"lang_name\", \"required|max:65\"";
            saveTail = "Map<String, Object> langData = Map.of(\"name\", request.getOrDefault(\"lang_name\", \"\"));\n"
                    + "        return saveWithLang(request, saveData, langData, model);";
        } else {
            validationRules = "\"name\", \"required|max:255\"";
            saveTail = "return saveEntityData(request, saveData, model);";
        }

        return tpl("""
                package @@PKG@@;

                import org.hashtagcms.admin.controller.BaseController;
                import @@WRAPPER_PKG@@.@@CLS@@Wrapper;
                import org.hashtagcms.admin.util.HashtagCmsValidator;
                import org.hashtagcms.common.web.HashtagAdminController;
                import @@ENTITY_PKG@@.@@CLS@@;
                import org.springframework.beans.factory.annotation.Autowired;
                import org.springframework.ui.Model;
                import org.springframework.web.bind.annotation.PostMapping;
                import org.springframework.web.bind.annotation.RequestMapping;
                import org.springframework.web.bind.annotation.RequestParam;

                import java.util.Map;

                /**
                 * Admin controller for @@CLS@@. Generated by `cms:module`.
                 * Carries @HashtagAdminController so component scanning registers it under
                 * the admin prefix — no AdminAutoConfiguration entry required.
                 */
                @HashtagAdminController
                @RequestMapping("/@@SEG@@")
                public class @@CLS@@Controller extends BaseController<@@CLS@@, Long> {

                    @Autowired private HashtagCmsValidator validator;

                    public @@CLS@@Controller(@@CLS@@Wrapper wrapper) {
                        super(wrapper);
                    }

                    @Override
                    protected void configure() {
                        dataFields(@@DATA_FIELDS@@);
                @@DATA_WITH@@        actionFields("edit", "delete");
                        // bindData("options", () -> someRepository.findAll());
                    }

                    @PostMapping("/save")
                    public String store(@RequestParam Map<String, Object> request, Model model) {
                        var validation = validator.validate(request, Map.of(
                                @@RULES@@
                        ));
                        if (validation.fails()) return validationError(validation, request, model);

                        Map<String, Object> saveData = pick(request, @@PICK@@);
                        @@SAVE_TAIL@@
                    }
                }
                """, mapOf(
                "PKG", pkg,
                "ENTITY_PKG", entityPkg,
                "WRAPPER_PKG", wrapperPkg,
                "CLS", cls,
                "SEG", seg,
                "DATA_FIELDS", dataFieldsStr,
                "DATA_WITH", dataWith,
                "RULES", validationRules,
                "PICK", pickStr,
                "SAVE_TAIL", saveTail));
    }

    private static String templateSource(String label, String seg, boolean withLang, List<Col> cols) {
        StringBuilder inputs = new StringBuilder();
        if (withLang) {
            inputs.append(textField("lang_name", label + " Name", "${lang != null ? lang.name : ''}", true));
        } else {
            inputs.append(textField("name", label + " Name", "${data != null ? data.name : ''}", true));
        }
        for (Col c : cols) {
            String labelTxt = humanize(c.raw);
            if (c.isBool()) {
                inputs.append(checkboxField(c.raw, labelTxt, c.javaName));
            } else {
                inputs.append(textField(c.raw, labelTxt, "${data != null ? data." + c.javaName + " : ''}", false));
            }
        }
        return tpl("""
                <!DOCTYPE html>
                <html xmlns:th="http://www.thymeleaf.org"
                      xmlns:layout="http://www.ultraq.net.nz/thymeleaf/layout"
                      layout:decorate="~{views/be/modern/index}">

                <head>
                    <title th:text="${moduleName} + ' Manager'">@@LABEL@@ Manager</title>
                </head>

                <body>
                <div layout:fragment="content" th:with="lang=${data != null ? data.lang : null},
                                                         inputCls='w-full bg-white border border-gray-300 rounded-xl px-4 py-3 text-sm font-semibold text-gray-900 outline-none transition-all hover:border-gray-400 focus:border-blue-500 focus:ring-4 focus:ring-blue-500/10',
                                                         labelCls='block text-sm font-medium text-slate-700 mb-2'">
                    <title-bar th:attr="data-title=${moduleName},data-back-url=${backURL}"
                               data-copy-paste-auto-init="true"></title-bar>

                    <div class="bg-white rounded-2xl shadow-xl shadow-slate-200/50 border border-slate-100 overflow-hidden max-w-2xl mx-auto">
                        <div class="px-8 py-6 border-b border-gray-100 bg-gray-50/50">
                            <h3 class="text-xs font-black uppercase tracking-[0.2em] text-slate-400">@@LABEL@@ Configuration</h3>
                        </div>

                        <form th:action="@{/admin/@@SEG@@/save}" method="post" id="addEditForm" class="js-collapsible-form">
                            <div class="p-8 lg:p-10 space-y-6">
                                <input type="hidden" name="id"              th:value="${data != null ? data.id : 0}"/>
                                <input type="hidden" name="backURL"         th:value="${backURL}"/>
                                <input type="hidden" name="actionPerformed" th:value="${actionPerformed}"/>
                                <input type="hidden" name="lang_id"         th:value="${currentUserLang != null ? currentUserLang : (session != null and session.lang_id != null ? session.lang_id : 1)}"/>
                @@INPUTS@@            </div>

                            <div class="px-8 py-6 bg-slate-50 border-t border-slate-100 flex flex-col sm:flex-row items-center justify-end gap-4">
                                <a th:href="${backURL}"
                                   class="w-full sm:w-auto text-center px-6 py-4 text-xs font-black uppercase tracking-widest text-slate-600 bg-white border border-slate-200 rounded-xl hover:bg-slate-50 transition-colors order-2 sm:order-1">Cancel</a>
                                <button type="submit" name="submit"
                                        class="w-full sm:w-auto px-12 py-4 bg-blue-600 hover:bg-blue-700 text-white text-xs font-black uppercase tracking-widest rounded-xl shadow-xl shadow-blue-600/20 transition-all active:scale-95 flex items-center justify-center gap-2 order-1 sm:order-2">
                                    <i class="fa fa-save opacity-50"></i> Save
                                </button>
                            </div>
                        </form>
                    </div>
                </div>
                </body>
                </html>
                """, Map.of(
                "LABEL", label,
                "SEG", seg,
                "INPUTS", inputs.toString()));
    }

    private static String textField(String nameAttr, String labelTxt, String thValue, boolean required) {
        return tpl("""
                                <div>
                                    <label for="@@N@@" th:class="${labelCls}">@@L@@</label>
                                    <input type="text" id="@@N@@" name="@@N@@" th:class="${inputCls}"
                                           th:value="@@V@@"@@REQ@@ placeholder="Enter @@L@@"/>
                                </div>
                """, Map.of(
                "N", nameAttr,
                "L", labelTxt,
                "V", thValue,
                "REQ", required ? " required" : ""));
    }

    private static String checkboxField(String nameAttr, String labelTxt, String javaName) {
        return tpl("""
                                <div class="flex items-center gap-3">
                                    <input type="hidden" name="@@N@@" value="0"/>
                                    <input type="checkbox" id="@@N@@" name="@@N@@" value="1"
                                           class="w-5 h-5 rounded text-blue-600 focus:ring-blue-500"
                                           th:checked="${data != null and data.@@J@@ != null and data.@@J@@ == 1}"/>
                                    <label for="@@N@@" class="text-sm font-medium text-slate-700">@@L@@</label>
                                </div>
                """, Map.of(
                "N", nameAttr,
                "J", javaName,
                "L", labelTxt));
    }

    static String migrationSource(String mainTable, String langTable, String fkCol,
                                          boolean withLang, List<Col> cols) {
        StringBuilder main = new StringBuilder();
        main.append("SET FOREIGN_KEY_CHECKS=0;\n\n");
        main.append("CREATE TABLE `").append(mainTable).append("` (\n");
        main.append("  `id` bigint unsigned NOT NULL AUTO_INCREMENT,\n");
        if (!withLang) {
            main.append("  `name` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL,\n");
        }
        for (Col c : cols) {
            main.append("  `").append(c.raw).append("` ").append(c.sqlType).append(",\n");
        }
        main.append("  `created_at` timestamp NULL DEFAULT NULL,\n");
        main.append("  `updated_at` timestamp NULL DEFAULT NULL,\n");
        main.append("  `deleted_at` timestamp NULL DEFAULT NULL,\n");
        main.append("  PRIMARY KEY (`id`)\n");
        main.append(") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;\n");

        if (withLang) {
            main.append("\nCREATE TABLE `").append(langTable).append("` (\n");
            main.append("  `").append(fkCol).append("` bigint unsigned NOT NULL,\n");
            main.append("  `lang_id` bigint unsigned NOT NULL,\n");
            main.append("  `name` varchar(65) COLLATE utf8mb4_unicode_ci NOT NULL,\n");
            main.append("  `created_at` timestamp NULL DEFAULT NULL,\n");
            main.append("  `updated_at` timestamp NULL DEFAULT NULL,\n");
            main.append("  `deleted_at` timestamp NULL DEFAULT NULL,\n");
            main.append("  PRIMARY KEY (`").append(fkCol).append("`,`lang_id`),\n");
            main.append("  CONSTRAINT `").append(langTable).append("_").append(fkCol)
                .append("_foreign` FOREIGN KEY (`").append(fkCol).append("`) REFERENCES `")
                .append(mainTable).append("` (`id`) ON DELETE CASCADE\n");
            main.append(") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;\n");
        }

        main.append("\nSET FOREIGN_KEY_CHECKS=1;\n");
        return "-- Generated by `cms:module`. Adjust column types/lengths as needed.\n\n" + main;
    }

    /** The PostgreSQL twin of {@link #migrationSource}: same tables, PostgreSQL types. */
    static String postgresMigrationSource(String mainTable, String langTable, String fkCol,
                                          boolean withLang, List<Col> cols) {
        StringBuilder sql = new StringBuilder();
        sql.append("CREATE TABLE \"").append(mainTable).append("\" (\n");
        sql.append("  \"id\" bigint GENERATED BY DEFAULT AS IDENTITY NOT NULL,\n");
        if (!withLang) {
            sql.append("  \"name\" varchar(255) NOT NULL,\n");
        }
        for (Col c : cols) {
            sql.append("  \"").append(c.raw).append("\" ").append(postgresType(c.sqlType)).append(",\n");
        }
        sql.append("  \"created_at\" timestamp(0) NULL DEFAULT NULL,\n");
        sql.append("  \"updated_at\" timestamp(0) NULL DEFAULT NULL,\n");
        sql.append("  \"deleted_at\" timestamp(0) NULL DEFAULT NULL,\n");
        sql.append("  PRIMARY KEY (\"id\")\n");
        sql.append(");\n");

        if (withLang) {
            sql.append("\nCREATE TABLE \"").append(langTable).append("\" (\n");
            sql.append("  \"").append(fkCol).append("\" bigint NOT NULL,\n");
            sql.append("  \"lang_id\" bigint NOT NULL,\n");
            sql.append("  \"name\" varchar(65) NOT NULL,\n");
            sql.append("  \"created_at\" timestamp(0) NULL DEFAULT NULL,\n");
            sql.append("  \"updated_at\" timestamp(0) NULL DEFAULT NULL,\n");
            sql.append("  \"deleted_at\" timestamp(0) NULL DEFAULT NULL,\n");
            sql.append("  PRIMARY KEY (\"").append(fkCol).append("\", \"lang_id\"),\n");
            sql.append("  CONSTRAINT \"").append(langTable).append("_").append(fkCol)
               .append("_foreign\" FOREIGN KEY (\"").append(fkCol).append("\") REFERENCES \"")
               .append(mainTable).append("\" (\"id\") ON DELETE CASCADE DEFERRABLE INITIALLY IMMEDIATE\n");
            sql.append(");\n");
        }
        return "-- Generated by `cms:module` (PostgreSQL). Adjust column types/lengths as needed.\n\n" + sql;
    }

    /**
     * The SQLite twin of {@link #migrationSource}, made from the PostgreSQL one: the id is
     * SQLite's {@code INTEGER PRIMARY KEY AUTOINCREMENT}, and timestamps carry no precision.
     */
    static String sqliteMigrationSource(String mainTable, String langTable, String fkCol,
                                        boolean withLang, List<Col> cols) {
        return postgresMigrationSource(mainTable, langTable, fkCol, withLang, cols)
                .replace("(PostgreSQL)", "(SQLite)")
                .replace("\"id\" bigint GENERATED BY DEFAULT AS IDENTITY NOT NULL,", "\"id\" INTEGER PRIMARY KEY AUTOINCREMENT,")
                .replace(",\n  PRIMARY KEY (\"id\")\n", "\n")
                .replace("timestamp(0)", "timestamp")
                .replace("DEFERRABLE INITIALLY IMMEDIATE", "DEFERRABLE INITIALLY DEFERRED");
    }

    /** Maps a MySQL column definition from {@link #parseFields} to PostgreSQL. */
    static String postgresType(String mysqlType) {
        String t = mysqlType.replace(" COLLATE utf8mb4_unicode_ci", "");
        if (t.startsWith("tinyint")) return "smallint" + t.substring("tinyint".length());
        if (t.startsWith("int ")) return "integer" + t.substring("int".length());
        if (t.startsWith("timestamp")) return "timestamp(0)" + t.substring("timestamp".length());
        return t;
    }

    // ═══════════════════════════════════════════════════════════════════════════════
    //  Layout / paths
    // ═══════════════════════════════════════════════════════════════════════════════

    private static final class Layout {
        final boolean monorepo;
        final Path modelDir, cmsmodelDir, controllerDir, migrationDir, adminResources;
        final String entityPkg, wrapperPkg, controllerPkg;

        Layout(boolean monorepo, Path modelDir, Path cmsmodelDir, Path controllerDir,
               Path migrationDir, Path adminResources,
               String entityPkg, String wrapperPkg, String controllerPkg) {
            this.monorepo = monorepo;
            this.modelDir = modelDir;
            this.cmsmodelDir = cmsmodelDir;
            this.controllerDir = controllerDir;
            this.migrationDir = migrationDir;
            this.adminResources = adminResources;
            this.entityPkg = entityPkg;
            this.wrapperPkg = wrapperPkg;
            this.controllerPkg = controllerPkg;
        }

        Path templateDir(String seg) {
            return adminResources.resolve(Path.of("templates", "views", "be", "modern", seg));
        }
    }

    private static Layout resolveLayout(String output) {
        Path coreJava = Path.of("hashtagcms-core", "src", "main", "java");
        Path adminJava = Path.of("hashtagcms-admin", "src", "main", "java");
        if (Files.isDirectory(coreJava) && Files.isDirectory(adminJava)) {
            Path coreRes = Path.of("hashtagcms-core", "src", "main", "resources");
            Path adminRes = Path.of("hashtagcms-admin", "src", "main", "resources");
            return new Layout(true,
                    coreJava.resolve(pkgPath("org.hashtagcms.core.model")),
                    adminJava.resolve(pkgPath("org.hashtagcms.admin.cmsmodel")),
                    adminJava.resolve(pkgPath("org.hashtagcms.admin.controller")),
                    coreRes.resolve(Path.of("db", "hashtagcms")),
                    adminRes,
                    "org.hashtagcms.core.model",
                    "org.hashtagcms.admin.cmsmodel",
                    "org.hashtagcms.admin.controller");
        }
        // Consuming-app fallback: everything under the output dir, app packages.
        Path base = Path.of(output);
        return new Layout(false,
                base.resolve(pkgPath("org.hashtagcms.app.model")),
                base.resolve(pkgPath("org.hashtagcms.app.cmsmodel")),
                base.resolve(pkgPath("org.hashtagcms.app.controller")),
                base.resolve(Path.of("db", "hashtagcms")),
                base,
                "org.hashtagcms.app.model",
                "org.hashtagcms.app.cmsmodel",
                "org.hashtagcms.app.controller");
    }

    /** Next Flyway version: max existing numeric V&lt;n&gt; + 1, else a timestamp. */
    private static String nextMigrationVersion(Path... migrationDirs) {
        try {
            Pattern p = Pattern.compile("^V(\\d+)__.*\\.sql$");
            long max = 0;
            for (Path migrationDir : migrationDirs) {
                if (!Files.isDirectory(migrationDir)) {
                    continue;
                }
                try (var stream = Files.list(migrationDir)) {
                    for (Path f : stream.toList()) {
                        Matcher m = p.matcher(f.getFileName().toString());
                        if (m.matches()) {
                            max = Math.max(max, Long.parseLong(m.group(1)));
                        }
                    }
                }
            }
            if (max > 0) return String.valueOf(max + 1);
        } catch (Exception ignored) {
            // fall through to timestamp
        }
        return new java.text.SimpleDateFormat("yyyyMMddHHmm").format(new java.util.Date());
    }

    // ═══════════════════════════════════════════════════════════════════════════════
    //  Field spec
    // ═══════════════════════════════════════════════════════════════════════════════

    /** A scalar column: raw snake name, Java field name/type, SQL type. */
    record Col(String raw, String javaName, String javaType, String sqlType) {
        boolean isBool() { return "Byte".equals(javaType); }
    }

    static List<Col> parseFields(String spec) {
        List<Col> cols = new ArrayList<>();
        if (spec == null || spec.isBlank()) return cols;
        for (String part : spec.split(",")) {
            String token = part.trim();
            if (token.isEmpty()) continue;
            String[] nt = token.split(":", 2);
            String raw = toSnake(nt[0].trim());
            if (raw.isEmpty()) continue;
            if (raw.equals("id") || raw.equals("name")
                    || raw.equals("created_at") || raw.equals("updated_at") || raw.equals("deleted_at")) {
                throw new IllegalArgumentException("field '" + raw + "' is reserved and added automatically");
            }
            String type = (nt.length > 1 ? nt[1].trim() : "string").toLowerCase();
            String javaType, sqlType;
            switch (type) {
                case "string", "str", "varchar" -> { javaType = "String"; sqlType = "varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL"; }
                case "text" ->                      { javaType = "String"; sqlType = "text COLLATE utf8mb4_unicode_ci"; }
                case "int", "integer" ->            { javaType = "Integer"; sqlType = "int DEFAULT NULL"; }
                case "long", "bigint" ->            { javaType = "Long"; sqlType = "bigint DEFAULT NULL"; }
                case "bool", "boolean", "tinyint" ->{ javaType = "Byte"; sqlType = "tinyint DEFAULT '0'"; }
                case "decimal", "double", "float" ->{ javaType = "Double"; sqlType = "decimal(10,2) DEFAULT NULL"; }
                case "date", "datetime", "timestamp" -> { javaType = "Date"; sqlType = "timestamp NULL DEFAULT NULL"; }
                default -> throw new IllegalArgumentException("unknown field type '" + type + "' for '" + raw
                        + "' (use string,text,int,long,bool,decimal,date)");
            }
            cols.add(new Col(raw, toCamel(raw), javaType, sqlType));
        }
        return cols;
    }

    // ═══════════════════════════════════════════════════════════════════════════════
    //  Small helpers
    // ═══════════════════════════════════════════════════════════════════════════════

    private record Gen(Path path, String content) { }

    private static String tpl(String template, Map<String, String> vars) {
        String s = template;
        for (Map.Entry<String, String> e : vars.entrySet()) {
            s = s.replace("@@" + e.getKey() + "@@", e.getValue());
        }
        return s;
    }

    /** Ordered map from flat key,value,… pairs (no 10-pair ceiling like Map.of). */
    private static Map<String, String> mapOf(String... kv) {
        Map<String, String> m = new java.util.LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            m.put(kv[i], kv[i + 1]);
        }
        return m;
    }

    private static String pkgPath(String pkg) {
        return pkg.replace('.', java.io.File.separatorChar);
    }

    private static String rel(Path p) {
        Path cwd = Path.of("").toAbsolutePath();
        Path abs = p.toAbsolutePath();
        try { return cwd.relativize(abs).toString(); } catch (Exception e) { return abs.toString(); }
    }

    private static String quoteJoin(List<String> items) {
        List<String> q = new ArrayList<>();
        for (String i : items) q.add('"' + i + '"');
        return String.join(", ", q);
    }

    private static String orPrompt(Console console, String value, String label) {
        if (value != null && !value.isBlank()) return value;
        if (console != null) {
            String in = console.readLine("%s: ", label);
            return in == null ? null : in.trim();
        }
        return value;
    }

    private static boolean isBlank(String s) { return s == null || s.isBlank(); }

    private static String quote(String s) {
        return s.contains(" ") ? "\"" + s + "\"" : s;
    }

    private static String capitalize(String s) {
        if (isBlank(s)) return s;
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static String decapitalize(String s) {
        if (isBlank(s)) return s;
        return Character.toLowerCase(s.charAt(0)) + s.substring(1);
    }

    /** snake_case or kebab-case → camelCase. */
    static String toCamel(String s) {
        StringBuilder b = new StringBuilder();
        boolean up = false;
        for (char c : s.toCharArray()) {
            if (c == '_' || c == '-' || c == ' ') { up = true; continue; }
            b.append(up ? Character.toUpperCase(c) : c);
            up = false;
        }
        return b.toString();
    }

    /** camelCase or kebab-case → snake_case. */
    static String toSnake(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '-' || c == ' ') { b.append('_'); continue; }
            if (Character.isUpperCase(c)) {
                if (i > 0 && b.length() > 0 && b.charAt(b.length() - 1) != '_') b.append('_');
                b.append(Character.toLowerCase(c));
            } else {
                b.append(c);
            }
        }
        return b.toString();
    }

    /** snake_case → "Title Case" for form labels. */
    private static String humanize(String snake) {
        String[] parts = snake.split("_");
        StringBuilder b = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            if (b.length() > 0) b.append(' ');
            b.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
        }
        return b.toString();
    }

    /** Naive English pluralizer, good enough for table names. */
    static String pluralize(String snake) {
        if (snake.endsWith("y") && snake.length() > 1 && !isVowel(snake.charAt(snake.length() - 2))) {
            return snake.substring(0, snake.length() - 1) + "ies";   // country -> countries
        }
        if (snake.endsWith("s") || snake.endsWith("x") || snake.endsWith("z")
                || snake.endsWith("ch") || snake.endsWith("sh")) {
            return snake + "es";
        }
        return snake + "s";
    }

    private static boolean isVowel(char c) {
        return "aeiou".indexOf(Character.toLowerCase(c)) >= 0;
    }
}
