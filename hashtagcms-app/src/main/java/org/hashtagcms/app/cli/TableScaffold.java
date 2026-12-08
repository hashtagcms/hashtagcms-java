package org.hashtagcms.app.cli;

import org.hashtagcms.app.cli.TableSchema.Column;
import org.hashtagcms.core.eloquent.Inflector;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Builds the sources {@code cms:controller}, {@code cms:model} and {@code cms:validator} write, from a table's live
 * columns, as PHP's generators do ({@code Common::generateDataFields}, {@code generateDataWith},
 * {@code generateBindData}, {@code getFormattedFieldsValue}, {@code generateViewFormFields}).
 *
 * <ul>
 *   <li>A {@code <singular>_langs} table makes the module multilingual: a {@code lang} relation, {@code lang.name}
 *       in the listing, and {@code lang_*} form fields and rules.</li>
 *   <li>Each {@code *_id} column becomes a {@code belongsTo} relation, a listing column ({@code zone.name}) and a
 *       dropdown fed by {@code bindData}, when a wrapper for the related table exists.</li>
 *   <li>Rules follow PHP: {@code required} for NOT NULL, {@code max:N} for strings, {@code numeric},
 *       {@code integer}, {@code date}, and {@code nullable|} when not required.</li>
 * </ul>
 */
final class TableScaffold {

    /** Columns the CMS fills itself; never on a form or in a rule (PHP {@code systemColumns}, plus update_by). */
    static final Set<String> SYSTEM = Set.of("id", "created_at", "updated_at", "deleted_at", "insert_by", "update_by",
            "user_id", "position");
    static final String CMS_ENTITY_PKG = "org.hashtagcms.core.model";
    static final String CMS_WRAPPER_PKG = "org.hashtagcms.admin.cmsmodel";

    private final Function<String, List<Column>> columnsOf;
    private final Predicate<String> classExists;

    final String table;
    final String singular;
    final String cls;
    final String langTable;
    final List<Column> columns;
    final List<Column> langColumns;

    /** One {@code *_id} column and what it points at. */
    record Rel(Column column, String name, String bindKey, String wrapperFqcn, String label) {
        String wrapperSimple() {
            return wrapperFqcn.substring(wrapperFqcn.lastIndexOf('.') + 1);
        }

        String field() {
            return CmsModuleCommands.toCamel(column.name().substring(0, column.name().length() - 3)) + "Wrapper";
        }
    }

    TableScaffold(String table, Function<String, List<Column>> columnsOf, Predicate<String> classExists) {
        this.table = table;
        this.columnsOf = columnsOf;
        this.classExists = classExists;
        this.columns = columnsOf.apply(table);
        this.singular = Inflector.toSingular(table);
        this.cls = capitalize(CmsModuleCommands.toCamel(singular));
        this.langTable = singular + "_langs";
        this.langColumns = table.endsWith("_langs") ? List.of() : columnsOf.apply(langTable);
    }

    boolean exists() {
        return !columns.isEmpty();
    }

    boolean hasLang() {
        return !langColumns.isEmpty();
    }

    private boolean has(String column) {
        return columns.stream().anyMatch(c -> c.name().equals(column));
    }

    private static boolean hasColumn(List<Column> cols, String column) {
        return cols.stream().anyMatch(c -> c.name().equals(column));
    }

    /** Form columns of the main table: everything but the system columns. */
    List<Column> formColumns() {
        return columns.stream().filter(c -> !SYSTEM.contains(c.name()) && !c.primaryKey()).toList();
    }

    /** Form columns of the lang table, written as lang_<name> on the form. */
    List<Column> langFormColumns() {
        String fk = singular + "_id";
        return langColumns.stream()
                .filter(c -> !SYSTEM.contains(c.name()) && !c.name().equals("lang_id") && !c.name().equals(fk))
                .toList();
    }

    /** The entity class: the CMS's own when it has one for this table, else {@code <entityPkg>.<Cls>}. */
    String entityFqcn(String entityPkg) {
        String cms = CMS_ENTITY_PKG + "." + cls;
        return classExists.test(cms) ? cms : entityPkg + "." + cls;
    }

    /** The wrapper class: the CMS's own when it has one, else {@code <wrapperPkg>.<Cls>Wrapper}. */
    String wrapperFqcn(String wrapperPkg) {
        String cms = CMS_WRAPPER_PKG + "." + cls + "Wrapper";
        return classExists.test(cms) ? cms : wrapperPkg + "." + cls + "Wrapper";
    }

    /** Relations from *_id form columns (parent_id and lang_id are left as plain columns). */
    List<Rel> relations(String wrapperPkg) {
        List<Rel> rels = new ArrayList<>();
        for (Column c : formColumns()) {
            if (!c.isForeignKey() || c.name().equals("parent_id") || c.name().equals("lang_id")) continue;
            String base = c.name().substring(0, c.name().length() - 3);
            String relCls = capitalize(CmsModuleCommands.toCamel(base));
            String wrapper = null;
            for (String candidate : List.of(CMS_WRAPPER_PKG + "." + relCls + "Wrapper", wrapperPkg + "." + relCls + "Wrapper")) {
                if (classExists.test(candidate)) {
                    wrapper = candidate;
                    break;
                }
            }
            if (wrapper == null) {
                rels.add(new Rel(c, CmsModuleCommands.toCamel(base), null, null, null));
                continue;
            }
            List<Column> related = columnsOf.apply(CmsModuleCommands.pluralize(base));
            if (related.isEmpty()) related = columnsOf.apply(base);
            String label = hasColumn(related, "name") ? "name"
                    : hasColumn(columnsOf.apply(base + "_langs"), "name") ? "lang.name" : "id";
            rels.add(new Rel(c, CmsModuleCommands.toCamel(base),
                    CmsModuleCommands.toCamel(CmsModuleCommands.pluralize(base)), wrapper, label));
        }
        return rels;
    }

    // ── rules (PHP getFormattedFieldsValue) ────────────────────────────────────

    /** Validation rules for the form: main columns, then lang columns as lang_<name>. */
    Map<String, String> rules() {
        Map<String, String> rules = new LinkedHashMap<>();
        for (Column c : formColumns()) put(rules, c.name(), rule(c));
        for (Column c : langFormColumns()) put(rules, "lang_" + c.name(), rule(c));
        return rules;
    }

    private static void put(Map<String, String> rules, String field, String rule) {
        if (!rule.isEmpty()) rules.put(field, rule);
    }

    static String rule(Column c) {
        String base = c.base();
        String type = switch (base) {
            case "varchar" -> "string";
            case "int", "bigint", "decimal", "float", "double" -> "numeric";
            case "tinyint", "boolean" -> "integer";
            case "timestamp" -> "date";
            default -> "";
        };
        // A checkbox sends 0 when unticked, so it is never "required" to fill in.
        boolean required = !c.nullable() && !"checkbox".equals(c.kind()) && c.defaultValue() == null;
        List<String> parts = new ArrayList<>();
        if (required) parts.add("required");
        if ("varchar".equals(base) && c.size() > 0 && c.size() < 100_000) parts.add("max:" + c.size());
        if (!type.isEmpty()) parts.add(type);
        if (parts.isEmpty()) return "";
        return (required ? "" : "nullable|") + String.join("|", parts);
    }

    /** {@code Map.entry("a", "b"),} lines for a rules map. */
    static String ruleEntries(Map<String, String> rules, String indent) {
        List<String> lines = new ArrayList<>();
        rules.forEach((k, v) -> lines.add(indent + "Map.entry(\"" + k + "\", \"" + v + "\")"));
        return String.join(",\n", lines);
    }

    // ── controller ──────────────────────────────────────────────────────────

    List<String> dataFields(String wrapperPkg) {
        List<String> fields = new ArrayList<>();
        fields.add("id");
        if (hasColumn(langColumns, "name")) fields.add("lang.name");
        Map<String, Rel> rels = new LinkedHashMap<>();
        for (Rel r : relations(wrapperPkg)) rels.put(r.column().name(), r);
        for (Column c : formColumns()) {
            if ("textarea".equals(c.kind())) continue; // long text does not fit a listing
            Rel rel = rels.get(c.name());
            if (rel != null && rel.wrapperFqcn() != null && "name".equals(rel.label())) {
                fields.add(rel.name() + ".name");
            } else {
                fields.add(c.name());
            }
        }
        if (has("updated_at")) fields.add("updated_at");
        return fields;
    }

    List<String> dataWith(String wrapperPkg) {
        List<String> with = new ArrayList<>();
        if (hasLang()) with.add("lang");
        for (Rel r : relations(wrapperPkg)) if (r.wrapperFqcn() != null) with.add(r.name());
        return with;
    }

    String controllerSource(String pkg, String entityPkg, String wrapperPkg, String seg) {
        String entity = entityFqcn(entityPkg);
        String wrapper = wrapperFqcn(wrapperPkg);
        List<Rel> rels = relations(wrapperPkg).stream().filter(r -> r.wrapperFqcn() != null).toList();

        Set<String> imports = new LinkedHashSet<>(List.of(
                "org.hashtagcms.admin.controller.BaseController",
                "org.hashtagcms.admin.util.HashtagCmsValidator",
                "org.hashtagcms.common.web.HashtagAdminController",
                entity, wrapper));
        rels.forEach(r -> imports.add(r.wrapperFqcn()));
        imports.addAll(List.of(
                "org.springframework.beans.factory.annotation.Autowired",
                "org.springframework.ui.Model",
                "org.springframework.web.bind.annotation.PostMapping",
                "org.springframework.web.bind.annotation.RequestMapping",
                "org.springframework.web.bind.annotation.RequestParam"));

        StringBuilder injects = new StringBuilder("    @Autowired private HashtagCmsValidator validator;\n");
        for (Rel r : rels) {
            injects.append("    @Autowired private ").append(r.wrapperSimple()).append(' ').append(r.field()).append(";\n");
        }

        StringBuilder configure = new StringBuilder();
        configure.append("        dataFields(").append(quoteJoin(dataFields(wrapperPkg))).append(");\n");
        List<String> with = dataWith(wrapperPkg);
        if (!with.isEmpty()) configure.append("        dataWith(").append(quoteJoin(with)).append(");\n");
        configure.append("        actionFields(\"edit\", \"delete\");\n");
        for (Rel r : rels) {
            String read = "lang.name".equals(r.label()) ? r.field() + ".read().with(\"lang\").get()" : r.field() + ".read().get()";
            configure.append("        bindData(\"").append(r.bindKey()).append("\", () -> ").append(read).append(");\n");
        }

        List<String> pick = new ArrayList<>();
        pick.add("id");
        List<String> checkboxes = new ArrayList<>();
        List<String> dates = new ArrayList<>();
        List<String> nullIfBlank = new ArrayList<>();
        for (Column c : formColumns()) {
            pick.add(c.name());
            switch (c.kind()) {
                case "checkbox" -> checkboxes.add(c.name());
                case "date", "datetime" -> dates.add(c.name());
                case "select", "number", "decimal" -> {
                    if (c.nullable()) nullIfBlank.add(c.name());
                }
                default -> {
                }
            }
        }

        StringBuilder save = new StringBuilder();
        save.append("        Map<String, Object> saveData = pick(request, ").append(quoteJoin(pick)).append(");\n");
        for (String c : checkboxes) save.append("        saveData.putIfAbsent(\"").append(c).append("\", 0);\n");
        for (String c : dates) {
            save.append("        saveData.put(\"").append(c).append("\", parseDateTime(request.get(\"").append(c).append("\")));\n");
        }
        if (!nullIfBlank.isEmpty()) {
            save.append("        for (String key : List.of(").append(quoteJoin(nullIfBlank)).append(")) {\n")
                .append("            if (saveData.get(key) != null && saveData.get(key).toString().isBlank()) saveData.put(key, null);\n")
                .append("        }\n");
        }
        if (has("insert_by") || has("update_by") || has("user_id")) {
            save.append("        Long userId = viewRenderer != null && viewRenderer.getUser() != null ? viewRenderer.getUser().getId() : null;\n");
            if (has("insert_by") || has("user_id")) {
                save.append("        boolean isCreate = request.get(\"id\") == null || request.get(\"id\").toString().isBlank()\n")
                    .append("                || \"0\".equals(request.get(\"id\").toString());\n");
                if (has("insert_by")) save.append("        if (isCreate) saveData.put(\"insert_by\", userId);\n");
                if (has("user_id")) save.append("        if (isCreate) saveData.put(\"user_id\", userId);\n");
            }
            if (has("update_by")) save.append("        saveData.put(\"update_by\", userId);\n");
        }
        if (hasLang()) {
            save.append("        Map<String, Object> langData = new HashMap<>();\n");
            for (Column c : langFormColumns()) {
                save.append("        langData.put(\"").append(c.name()).append("\", request.getOrDefault(\"lang_")
                    .append(c.name()).append("\", \"\"));\n");
            }
            save.append("        return saveWithLang(request, saveData, langData, model);");
        } else {
            save.append("        return saveEntityData(request, saveData, model);");
        }

        Map<String, String> rules = rules();
        String validation = rules.isEmpty() ? "" : """
                        var validation = validator.validate(request, Map.ofEntries(
                %s
                        ));
                        if (validation.fails()) return validationError(validation, request, model);

                """.formatted(ruleEntries(rules, "                "));

        StringBuilder importLines = new StringBuilder();
        imports.forEach(i -> importLines.append("import ").append(i).append(";\n"));
        if (hasLang()) importLines.append("\nimport java.util.HashMap;\n");
        importLines.append(hasLang() ? "" : "\n");
        if (!nullIfBlank.isEmpty()) importLines.append("import java.util.List;\n");
        importLines.append("import java.util.Map;\n");

        String entitySimple = entity.substring(entity.lastIndexOf('.') + 1);
        String wrapperSimple = wrapper.substring(wrapper.lastIndexOf('.') + 1);
        return """
                package %s;

                %s
                /**
                 * Admin controller for the {@code %s} table, generated by {@code cms:controller} from the table's columns.
                 * {@code @HashtagAdminController} registers it under the admin prefix; add a {@code cms_modules} row with
                 * controller name {@code %s} to show it in the menu. The form is {@code %s/addedit.html}.
                 */
                @HashtagAdminController
                @RequestMapping("/%s")
                public class %sController extends BaseController<%s, Long> {

                %s
                    public %sController(%s wrapper) {
                        super(wrapper);
                    }

                    @Override
                    protected void configure() {
                %s    }

                    @PostMapping("/save")
                    public String store(@RequestParam Map<String, Object> request, Model model) {
                %s%s
                    }
                }
                """.formatted(pkg, importLines.toString().stripTrailing() + "\n", table, seg, seg, seg, cls, entitySimple,
                injects, cls, wrapperSimple, configure, validation, save);
    }

    // ── model (entity + wrapper) ────────────────────────────────────────────

    private static boolean hasTimestamps(List<Column> cols) {
        return hasColumn(cols, "created_at") && hasColumn(cols, "updated_at") && hasColumn(cols, "deleted_at");
    }

    static String javaType(Column c) {
        return switch (c.base()) {
            case "boolean", "tinyint" -> "Byte";
            case "int" -> "Integer";
            case "bigint" -> "Long";
            case "decimal" -> "java.math.BigDecimal";
            case "float" -> "Float";
            case "double" -> "Double";
            case "timestamp", "date" -> "Date";
            default -> "String";
        };
    }

    private static String fieldLines(List<Column> cols, Set<String> skip) {
        StringBuilder out = new StringBuilder();
        for (Column c : cols) {
            if (skip.contains(c.name())) continue;
            String type = javaType(c);
            out.append("\n    @Column(name = \"").append(c.name()).append("\")\n");
            if ("Date".equals(type)) {
                out.append("    @Temporal(TemporalType.").append("date".equals(c.base()) ? "DATE" : "TIMESTAMP").append(")\n");
            }
            out.append("    private ").append(type).append(' ').append(CmsModuleCommands.toCamel(c.name())).append(";\n");
        }
        return out.toString();
    }

    String entitySource(String pkg) {
        Column pk = columns.stream().filter(Column::primaryKey).findFirst()
                .orElseThrow(() -> new IllegalStateException(table + " has no primary key"));
        boolean crud = hasTimestamps(columns);
        Set<String> skip = new LinkedHashSet<>(List.of(pk.name()));
        if (crud) skip.addAll(List.of("created_at", "updated_at", "deleted_at"));
        String pkType = javaType(pk);
        if ("Byte".equals(pkType) || "Integer".equals(pkType)) pkType = "Long";
        String generated = pk.autoIncrement() || "id".equals(pk.name()) ? "    @GeneratedValue(strategy = GenerationType.IDENTITY)\n" : "";
        String parent = crud ? "extends CrudTimeProp implements Serializable" : "implements BaseEntity<Serializable>, Serializable";
        String langs = !hasLang() ? "" : """

                    /** Rows of {@code %s}; the CMS saves the language fields through this relation. */
                    @OneToMany(mappedBy = "%s")
                    @JsonManagedReference
                    @ToString.Exclude
                    @EqualsAndHashCode.Exclude
                    private List<%sLang> langs;
                """.formatted(langTable, CmsModuleCommands.toCamel(singular), cls);
        String softDelete = hasColumn(columns, "deleted_at") ? "" : """

                    @Override
                    public boolean enableSoftDelete() {
                        return false;
                    }
                """;
        return """
                package %s;

                import com.fasterxml.jackson.annotation.JsonManagedReference;
                import jakarta.persistence.*;
                import lombok.*;
                import org.hashtagcms.core.model.BaseEntity;
                import org.hashtagcms.core.model.CrudTimeProp;

                import java.io.Serializable;
                import java.util.Date;
                import java.util.List;

                /**
                 * The {@code %s} table, generated by {@code cms:model} from its columns.%s
                 */
                @EqualsAndHashCode(callSuper = %s)
                @Entity
                @Table(name = "%s")
                @Builder
                @AllArgsConstructor
                @NoArgsConstructor
                @Data
                public class %s %s {

                    @Id
                %s    @Column(name = "%s")
                    private %s %s;
                %s%s
                    @Override
                    public %s getPrimaryKey() {
                        return %s;
                    }
                %s}
                """.formatted(pkg, table, crud ? " Timestamps come from {@link CrudTimeProp}." : "", crud, table, cls, parent,
                generated, pk.name(), pkType, CmsModuleCommands.toCamel(pk.name()), fieldLines(columns, skip), langs,
                pkType, CmsModuleCommands.toCamel(pk.name()), softDelete);
    }

    String langEntitySource(String pkg) {
        String fk = singular + "_id";
        String fkField = CmsModuleCommands.toCamel(fk);
        boolean crud = hasTimestamps(langColumns);
        Set<String> skip = new LinkedHashSet<>(List.of(fk, "lang_id"));
        if (crud) skip.addAll(List.of("created_at", "updated_at", "deleted_at"));
        String parent = crud ? "extends CrudTimeProp implements Serializable" : "implements BaseEntity<Serializable>, Serializable";
        String idName = CmsModuleCommands.toCamel(singular) + "LangId";
        return """
                package %s;

                import com.fasterxml.jackson.annotation.JsonBackReference;
                import com.fasterxml.jackson.annotation.JsonUnwrapped;
                import jakarta.persistence.*;
                import lombok.*;
                import org.hashtagcms.core.model.BaseEntity;
                import org.hashtagcms.core.model.CrudTimeProp;

                import java.io.Serializable;
                import java.util.Date;

                /** The {@code %s} table (one row per language), generated by {@code cms:model}. */
                @EqualsAndHashCode(callSuper = %s)
                @Entity
                @Table(name = "%s")
                @Builder
                @AllArgsConstructor
                @NoArgsConstructor
                @Data
                public class %sLang %s {

                    @EqualsAndHashCode
                    @Embeddable
                    @Data
                    public static class %sLangId implements Serializable {
                        private Long %s; // %s
                        @Column(name = "lang_id")
                        private Long langId;
                    }

                    @EmbeddedId
                    @JsonUnwrapped
                    private %sLangId %s;
                %s
                    @ManyToOne
                    @MapsId("%s")
                    @JoinColumn(name = "%s")
                    @JsonBackReference
                    @ToString.Exclude
                    @EqualsAndHashCode.Exclude
                    private %s %s;

                    @Override
                    public %sLangId getPrimaryKey() {
                        return %s;
                    }

                    @Override
                    public boolean enableSoftDelete() {
                        return false;
                    }
                }
                """.formatted(pkg, langTable, crud, langTable, cls, parent, cls, fkField, fk, cls, idName,
                fieldLines(langColumns, skip), fkField, fk, cls, CmsModuleCommands.toCamel(singular), cls, idName);
    }

    String wrapperSource(String pkg, String entityPkg) {
        String entity = entityFqcn(entityPkg);
        List<Rel> rels = relations(pkg);
        Set<String> imports = new LinkedHashSet<>(List.of("org.hashtagcms.core.annotations.EloquentModel",
                "org.hashtagcms.core.eloquent.EloquentWrapper"));
        if (hasLang()) imports.add("org.hashtagcms.core.eloquent.RelationConfig");
        imports.add(entity);
        List<String> params = new ArrayList<>();
        StringBuilder body = new StringBuilder();
        if (hasLang()) {
            params.add(cls + "LangWrapper lang");
            body.append("        super.hasOne(\"lang\", lang);\n")
                .append("        super.hasMany(\"langs\", lang, RelationConfig::disableGlobalScope);\n");
        }
        for (Rel r : rels) {
            if (r.wrapperFqcn() == null) {
                String relCls = capitalize(r.name());
                body.append("        // ").append(r.column().name()).append(": no ").append(relCls)
                    .append("Wrapper found. Run ./htcms cms:model ").append(relCls)
                    .append(", then add: super.belongsTo(\"").append(r.name()).append("\", ")
                    .append(r.name()).append(", c -> c.localKey(\"").append(r.column().name()).append("\"));\n");
                continue;
            }
            if (!r.wrapperFqcn().startsWith(pkg + ".")) imports.add(r.wrapperFqcn());
            params.add(r.wrapperSimple() + " " + r.name());
            body.append("        super.belongsTo(\"").append(r.name()).append("\", ").append(r.name())
                .append(", c -> c.localKey(\"").append(r.column().name()).append("\"));\n");
        }
        if (hasColumn(columns, "deleted_at")) body.append("        super.enableSoftDelete();\n");
        StringBuilder importLines = new StringBuilder();
        imports.forEach(i -> importLines.append("import ").append(i).append(";\n"));
        String entitySimple = entity.substring(entity.lastIndexOf('.') + 1);
        return """
                package %s;

                %s
                /**
                 * Admin model for the {@code %s} table, generated by {@code cms:model}: relations come from its
                 * {@code *_id} columns%s. {@code @EloquentModel} makes it a Spring bean.
                 */
                @EloquentModel
                public class %sWrapper extends EloquentWrapper<%s> {

                    public %sWrapper(%s) {
                        super(%s.class);
                %s    }
                }
                """.formatted(pkg, importLines, table, hasLang() ? " and the " + langTable + " table" : "", cls, entitySimple,
                cls, String.join(", ", params), entitySimple, body);
    }

    String langWrapperSource(String pkg, String entityPkg) {
        return """
                package %s;

                import org.hashtagcms.core.annotations.EloquentModel;
                import org.hashtagcms.core.eloquent.EloquentWrapper;
                import org.hashtagcms.core.eloquent.scope.LangScope;
                import %s.%sLang;

                /** Admin model for {@code %s}; the lang scope picks the current language. Generated by {@code cms:model}. */
                @EloquentModel
                public class %sLangWrapper extends EloquentWrapper<%sLang> {

                    public %sLangWrapper() {
                        super(%sLang.class);
                        super.addGlobalScope("lang", new LangScope<%sLang>());
                    }
                }
                """.formatted(pkg, entityPkg, cls, langTable, cls, cls, cls, cls, cls);
    }

    // ── validator ───────────────────────────────────────────────────────────

    String validatorSource(String pkg) {
        Map<String, String> rules = rules();
        String body = rules.isEmpty() ? "        return Map.of();" : "        return Map.ofEntries(\n"
                + ruleEntries(rules, "                ") + "\n        );";
        return """
                package %s;

                import java.util.Map;

                /**
                 * Validation rules for the {@code %s} form, generated by {@code cms:validator} from the table's columns
                 * (PHP rules: required for NOT NULL, max for strings, numeric, integer, date). Use it in the controller:
                 * {@code validator.validate(request, %sValidator.rules())}.
                 */
                public final class %sValidator {

                    private %sValidator() {
                    }

                    public static Map<String, String> rules() {
                %s
                    }
                }
                """.formatted(pkg, table, cls, cls, cls, body);
    }

    // ── form template (PHP generateViewFormFields) ──────────────────────────

    String templateSource(String seg, String wrapperPkg) {
        String label = humanize(singular);
        Map<String, Rel> rels = new LinkedHashMap<>();
        for (Rel r : relations(wrapperPkg)) rels.put(r.column().name(), r);
        StringBuilder fields = new StringBuilder();
        for (Column c : formColumns()) fields.append(field(c, rels.get(c.name())));
        if (hasLang() && !langFormColumns().isEmpty()) {
            fields.append("""

                                <!-- Language fields -->
                                <div class="pt-6 border-t border-slate-100 space-y-6">
                                    <h4 class="text-[10px] font-black uppercase tracking-widest text-slate-400">Language Fields</h4>
                """);
            for (Column c : langFormColumns()) fields.append(langField(c));
            fields.append("                </div>\n");
        }
        if (fields.isEmpty()) fields.append("                <!-- No columns found: add your fields here. -->\n");
        return """
                <!DOCTYPE html>
                <html xmlns:th="http://www.thymeleaf.org"
                      xmlns:layout="http://www.ultraq.net.nz/thymeleaf/layout"
                      layout:decorate="~{views/be/modern/index}">

                <head>
                    <title th:text="${moduleName} + ' Manager'">%s Manager</title>
                </head>

                <body>
                <!-- Generated by cms:controller from the %s table. -->
                <div layout:fragment="content" th:with="lang=${data != null ? data.lang : null},
                                                         inputCls='w-full bg-white border border-gray-300 rounded-xl px-4 py-3 text-sm font-semibold text-gray-900 outline-none transition-all hover:border-gray-400 focus:border-blue-500 focus:ring-4 focus:ring-blue-500/10',
                                                         labelCls='block text-sm font-medium text-slate-700 mb-2'">
                    <title-bar th:attr="data-title=${moduleName},data-back-url=${backURL}"
                               data-copy-paste-auto-init="true"></title-bar>

                    <div class="bg-white rounded-2xl shadow-xl shadow-slate-200/50 border border-slate-100 overflow-hidden max-w-2xl mx-auto">
                        <div class="px-8 py-6 border-b border-gray-100 bg-gray-50/50">
                            <h3 class="text-xs font-black uppercase tracking-[0.2em] text-slate-400">%s Configuration</h3>
                        </div>

                        <form th:action="@{/admin/%s/save}" method="post" id="addEditForm">
                            <div class="p-8 lg:p-10 space-y-6">
                                <input type="hidden" name="id" th:value="${data != null ? data.id : 0}"/>
                                <input type="hidden" name="backURL" th:value="${backURL}"/>
                                <input type="hidden" name="actionPerformed" th:value="${actionPerformed}"/>
                %s%s            </div>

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
                """.formatted(label, table, label, seg,
                hasLang() ? "                <input type=\"hidden\" name=\"lang_id\" th:value=\"${currentUserLang != null ? currentUserLang : 1}\"/>\n" : "",
                fields);
    }

    private static String value(Column c) {
        return "${data != null ? data." + CmsModuleCommands.toCamel(c.name()) + " : ''}";
    }

    private static String field(Column c, Rel rel) {
        String name = c.name();
        String label = humanize(name.endsWith("_id") ? name.substring(0, name.length() - 3) : name);
        String required = !c.nullable() && c.defaultValue() == null ? " required" : "";
        String labelTag = "                    <label for=\"" + name + "\" th:class=\"${labelCls}\">" + label + "</label>\n";
        String input;
        switch (c.kind()) {
            case "checkbox" -> {
                String camel = CmsModuleCommands.toCamel(name);
                return """

                                <div class="flex items-center gap-3">
                                    <input type="hidden" name="%s" value="0"/>
                                    <input type="checkbox" id="%s" name="%s" value="1" class="w-5 h-5 rounded text-blue-600 focus:ring-blue-500"
                                           th:checked="${data != null and data.%s != null and data.%s.toString() == '1' or (data != null and data.%s.toString() == 'true')}"/>
                                    <label for="%s" class="text-sm font-medium text-slate-700">%s</label>
                                </div>
                """.formatted(name, name, name, camel, camel, camel, name, label);
            }
            case "select" -> {
                if (rel != null && rel.wrapperFqcn() != null) {
                    String text = "lang.name".equals(rel.label()) ? "${o.lang != null ? o.lang.name : o.id}" : "${o." + rel.label() + "}";
                    input = """
                                        <select id="%s" name="%s" th:class="${inputCls}"%s>
                                            <option value="">Select %s</option>
                                            <option th:each="o : ${%s}" th:value="${o.id}" th:text="%s"
                                                    th:selected="${data != null and data.%s != null and data.%s.toString() == o.id.toString()}"></option>
                                        </select>
                    """.formatted(name, name, required, label, rel.bindKey(), text, CmsModuleCommands.toCamel(name),
                            CmsModuleCommands.toCamel(name));
                } else {
                    input = "                    <input type=\"number\" id=\"" + name + "\" name=\"" + name + "\" th:class=\"${inputCls}\" th:value=\""
                            + value(c) + "\"" + required + "/>\n";
                }
            }
            case "textarea" -> input = "                    <textarea id=\"" + name + "\" name=\"" + name + "\" rows=\"4\" th:class=\"${inputCls}\" th:text=\""
                    + value(c) + "\"" + required + " placeholder=\"Enter " + label + "\"></textarea>\n";
            case "enum" -> {
                StringBuilder options = new StringBuilder();
                for (String v : c.enumValues()) {
                    options.append("                        <option value=\"").append(v).append("\" th:selected=\"${data != null and data.")
                           .append(CmsModuleCommands.toCamel(name)).append(" == '").append(v.replace("'", "\\'")).append("'}\">")
                           .append(humanize(v)).append("</option>\n");
                }
                input = "                    <select id=\"" + name + "\" name=\"" + name + "\" th:class=\"${inputCls}\"" + required + ">\n"
                        + options + "                    </select>\n";
            }
            default -> {
                String type = switch (c.kind()) {
                    case "color" -> "color";
                    case "date" -> "date";
                    case "datetime" -> "datetime-local";
                    case "number", "decimal" -> "number";
                    default -> "text";
                };
                String extra = "decimal".equals(c.kind()) ? " step=\"0.01\"" : "";
                String max = "varchar".equals(c.base()) && c.size() > 0 && c.size() < 100_000 ? " maxlength=\"" + c.size() + "\"" : "";
                input = "                    <input type=\"" + type + "\" id=\"" + name + "\" name=\"" + name + "\" th:class=\"${inputCls}\" th:value=\""
                        + value(c) + "\"" + extra + max + required + " placeholder=\"Enter " + label + "\"/>\n";
            }
        }
        return "\n                <div>\n" + labelTag + input + "                </div>\n";
    }

    private static String langField(Column c) {
        String name = "lang_" + c.name();
        String label = humanize(c.name());
        String required = !c.nullable() && c.defaultValue() == null ? " required" : "";
        String value = "${lang != null ? lang." + c.name() + " : ''}";
        String input = "textarea".equals(c.kind())
                ? "                        <textarea id=\"" + name + "\" name=\"" + name + "\" rows=\"4\" th:class=\"${inputCls}\" th:text=\"" + value + "\"" + required + "></textarea>\n"
                : "                        <input type=\"text\" id=\"" + name + "\" name=\"" + name + "\" th:class=\"${inputCls}\" th:value=\"" + value + "\""
                  + ("varchar".equals(c.base()) && c.size() > 0 && c.size() < 100_000 ? " maxlength=\"" + c.size() + "\"" : "")
                  + required + " placeholder=\"Enter " + label + "\"/>\n";
        return "\n                    <div>\n                        <label for=\"" + name + "\" th:class=\"${labelCls}\">" + label + "</label>\n"
                + input + "                    </div>\n";
    }

    // ── helpers ─────────────────────────────────────────────────────────────

    static String capitalize(String s) {
        return s == null || s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    static String humanize(String snake) {
        StringBuilder b = new StringBuilder();
        for (String p : snake.split("[_\\s-]+")) {
            if (p.isEmpty()) continue;
            if (b.length() > 0) b.append(' ');
            b.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
        }
        return b.toString();
    }

    static String quoteJoin(List<String> items) {
        List<String> q = new ArrayList<>();
        for (String i : items) q.add('"' + i + '"');
        return String.join(", ", q);
    }
}
