# Creating an Admin Module

How to add a new CRUD module to the admin panel (like **Country**, **Zone**, or
**Currency**). HashtagCMS uses a **thin-controller + configuration-DSL** pattern:
almost all behaviour lives in the shared base controller, so a new module is mostly
declaration, not plumbing.

There are two ways to build one:

- **Fast path** — the `cms:*` code generators scaffold most files for you. Start here.
- **By hand** — understand every layer so you can tweak the generated code (or write
  it from scratch). See [Anatomy of a module](#anatomy-of-a-module).

---

## Quick start — one command

The console (`./htcms`, see [Console Commands](02-console-commands.md)) can scaffold a
**whole** module in a single command. A typical new module — say **Brand** — looks
like this:

```bash
# Multilingual module (translatable name, like Country) with extra columns
./htcms cms:module --name Brands --controller brand --with-lang \
  --fields "logo:string,rank:int,active:bool" --icon "fa fa-tag"

# …or a simple lookup module (plain `name` column, like Zone)
./htcms cms:module --name Tags --controller tag --fields "slug:string"
```

That single command generates **all** of these and inserts the sidebar menu row:

| File | Purpose |
|---|---|
| `…/core/model/Brand.java` | JPA entity |
| `…/core/model/BrandLang.java` | translations (with `--with-lang`) |
| `…/admin/cmsmodel/BrandWrapper.java` | Eloquent wrapper |
| `…/admin/cmsmodel/BrandLangWrapper.java` | lang wrapper (with `--with-lang`) |
| `…/admin/controller/BrandController.java` | controller with a working `/save` |
| `…/templates/views/be/modern/brand/addedit.html` | add/edit form |
| `…/core/resources/db/hashtagcms/{mysql,postgresql,sqlite}/V<n>__create_brands.sql` | table(s), one migration per supported database |
| `cms_modules` row | left-nav entry |

Field types for `--fields`: `string`, `text`, `int`, `long`, `bool`, `decimal`, `date`
(default `string`). Use `--dry-run` to preview the file plan, `--force` to overwrite,
and `--skip-db-row` to generate files without touching the database.

**Then**: rebuild (`./htcms build`), apply the migration (enable Flyway or run
`cms:install` on a fresh DB), and restart — the module appears in the left-nav. No
`AdminAutoConfiguration` edit is required: the generated controller
(`@HashtagAdminController`) and wrapper (`@EloquentModel`) are picked up by component
scanning automatically.

> **Where files land** — inside the monorepo they go straight into `hashtagcms-core` /
> `hashtagcms-admin`. Run it in a consuming app instead and files are written under
> `--output` (default `generated/`) using `org.hashtagcms.app.*` packages; move them into
> your source tree and ensure your `@ComponentScan` covers those packages.

### Single-file generators

For a table that already exists (or adding one piece to an existing module), the per-file
generators read the table's columns from the live database, as PHP's do. A `<singular>_langs` table
makes the module multilingual, and each `*_id` column becomes a relation and a dropdown when a wrapper
for the related table exists. Validation rules follow the columns (`required` for NOT NULL without a
default, `max:N` for strings, `numeric`, `integer`, `date`, else `nullable`):

```bash
./htcms cms:controller Product --module product   # controller + form, from the products table
./htcms cms:model Product                          # entity + wrapper, from the products table
./htcms cms:validator Product                      # validator rules class, from the products table
./htcms cms:validation products                    # a table's columns and rules
```

The rest of this page explains what each generated file contains, so you can extend or
hand-write them.

---

## Anatomy of a module

A module spans **three layers across two Maven modules**. Reference implementation:
**Country** (multilingual) and **Zone** (simple lookup).

| Layer | Location | Reference file |
|---|---|---|
| **Entity** (+ `*Lang`) | `hashtagcms-core` → `model/` | `Country.java`, `CountryLang.java` |
| **Repository** | `hashtagcms-core` → `repo/jparepos/` | `CountryRepository.java` (only if you need custom queries / dropdown data) |
| **Wrapper** (+ `*Lang`) | `hashtagcms-admin` → `cmsmodel/` | `CountryWrapper.java`, `CountryLangWrapper.java` |
| **Controller** | `hashtagcms-admin` → `controller/` | `CountryController.java` |
| **View** | `hashtagcms-admin` → `templates/views/be/modern/{module}/addedit.html` | `country/addedit.html` |
| **Bean registration** | `AdminAutoConfiguration` | (library modules only) |
| **Menu entry** | `cms_modules` table | via `cms:module` |

### What you get for free

Extending `BaseController<T, ID>` provides these routes automatically — you never
write them:

| Route | Purpose |
|---|---|
| `GET /`, `/list` | Paginated listing |
| `GET /search?q=` | Search (plain text or JSON filter) |
| `GET /create`, `/add`, `/edit/{id}` | Render the add/edit form |
| `GET /edit?id=` | Edit data as JSON |
| `GET`/`POST /publish/{id}/{status}` | Toggle publish status (only when `actionFields` lists it) |
| `DELETE`/`POST /destroy/{id}` | (Soft) delete (only when `actionFields` lists `delete`) |
| `GET /download` | CSV export of the listing (needs the `download` permission) |

You only write **`configure()`** (declares fields/relations) and **`/save`**
(validation + persistence).

---

## The two flavours

### Simple lookup module (no translations) — e.g. Zone

- Entity: one table, no `*Lang`.
- Wrapper: a few lines, no lang relation.
- Save: `saveEntityData(request, saveData, model)`.

```java
@HashtagAdminController
@RequestMapping("/zone")
public class ZoneController extends BaseController<Zone, Long> {

    @Autowired private HashtagCmsValidator validator;

    public ZoneController(ZoneWrapper wrapper) { super(wrapper); }

    @Override
    protected void configure() {
        dataFields("id", "name", "updated_at");
        actionFields("edit", "delete");
    }

    @PostMapping("/save")
    public String store(@RequestParam Map<String, Object> request, Model model) {
        var validation = validator.validate(request, Map.of("name", "required|max:100"));
        if (validation.fails()) return validationError(validation, request, model);

        Map<String, Object> saveData = pick(request, "id", "name");
        return saveEntityData(request, saveData, model);
    }
}
```

### Multilingual module (translatable name/label) — e.g. Country

Adds a second `*Lang` entity + `*LangWrapper`, and saves via `saveWithLang(...)`.

```java
@HashtagAdminController
@RequestMapping("/country")
public class CountryController extends BaseController<Country, Long> {

    @Autowired private ZoneRepository zoneRepository;
    @Autowired private CurrencyRepository currencyRepository;
    @Autowired private HashtagCmsValidator validator;

    public CountryController(CountryWrapper wrapper) { super(wrapper); }

    @Override
    protected void configure() {
        dataFields("id", "iso_code", "lang.name", "zone.name", "updated_at");
        dataWith("lang", "zone");                              // eager-load relations
        actionFields("edit", "delete");
        bindData("zones",      () -> zoneRepository.findAll()); // dropdown data for the form
        bindData("currencies", () -> currencyRepository.findAll());
    }

    @PostMapping("/save")
    public String store(@RequestParam Map<String, Object> request, Model model) {
        var validation = validator.validate(request, Map.of(
                "zone_id",     "required|numeric",
                "iso_code",    "required|max:255",
                "currency_id", "required|numeric",
                "lang_name",   "required|max:65"));
        if (validation.fails()) return validationError(validation, request, model);

        Map<String, Object> saveData = pick(request,
                "id", "iso_code", "call_prefix", "zone_id", "currency_id", /* … */);
        Map<String, Object> langData = Map.of("name", request.getOrDefault("lang_name", ""));
        return saveWithLang(request, saveData, langData, model);
    }
}
```

---

## Step by step (by hand)

Worked example: a new multilingual module **`Brand`**.

### 1. Entity — `hashtagcms-core/.../model/Brand.java`

Model it on `Country.java`: `@Entity @Table(name = "brands")`, extend `CrudTimeProp`
(gives `created_at / updated_at / insert_by / update_by / deleted_at`), Lombok
`@Data @Builder`. Add `@ManyToOne` / `@ManyToMany` for foreign keys.

### 2. (Multilingual only) `BrandLang.java`

Model it on `CountryLang.java`: a composite `@EmbeddedId` of `(brandId, langId)`, a
`name` column, `@ManyToOne @MapsId("brandId")` back to `Brand`, and override
`enableSoftDelete()` to return `false`.

### 3. Table(s) — Flyway migration

Add `V<n>__create_brands.sql` creating `brands` (and `brand_langs`) in each of
`hashtagcms-core/src/main/resources/db/hashtagcms/mysql`, `postgresql` and `sqlite`, with the same
version number, so every supported database gets the table. Follow the shapes in each folder's
`V1__baseline.sql`. Never edit a released migration; a change is always a new `V<n>`.

### 4. Wrapper — `hashtagcms-admin/.../cmsmodel/BrandWrapper.java`

The Eloquent-style relation map (`@EloquentModel` makes it auto-discovered — no manual
bean needed):

```java
@EloquentModel
public class BrandWrapper extends EloquentWrapper<Brand> {
    public BrandWrapper(BrandLangWrapper brandLang /*, other wrappers */) {
        super(Brand.class);
        super.hasOne("lang", brandLang);                                  // current-lang row
        super.hasMany("langs", brandLang, RelationConfig::disableGlobalScope);
        // super.belongsTo("zone", zoneWrapper);
        super.enableSoftDelete();
    }
}
```

`BrandLangWrapper` just registers the language global scope (see `CountryLangWrapper`):

```java
@EloquentModel
public class BrandLangWrapper extends EloquentWrapper<BrandLang> {
    public BrandLangWrapper() {
        super(BrandLang.class);
        super.addGlobalScope("lang", new LangScope<BrandLang>());
    }
}
```

### 5. Controller — `hashtagcms-admin/.../controller/BrandController.java`

Just `configure()` + `/save` (see the multilingual example above).

### 6. View — `templates/views/be/modern/brand/addedit.html`

Copy `country/addedit.html`. Contracts the base controller expects:

- Form posts to `@{/admin/brand/save}`.
- Hidden inputs: `id`, `backURL`, `actionPerformed`, `lang_id`.
- Each field's `name` attribute must match the keys in your `pick(...)` and validator.
- The translatable name field is `name="lang_name"`, bound from `${data.lang.name}`.

**No listing template is required** — `resolveListingView()` falls back to the generic
`common/listing` view automatically.

### 7. Register the bean — `AdminAutoConfiguration.java` (library modules only)

Every controller shipped **inside the library** is excluded from component-scan and
registered as an *overridable* bean:

```java
@Bean(name = "brandController")
@ConditionalOnMissingBean(name = "brandController")
public BrandController brandController(BrandWrapper wrapper) {
    return new BrandController(wrapper);
}
```

Also add `BrandController.class` to the `excludeFilters` list in the same file.

> **Building a module in a consuming app instead?** Skip this step entirely — do not
> touch `AdminAutoConfiguration`. Just annotate the controller with
> `@HashtagAdminController` and let component-scan pick it up. The
> `@ConditionalOnMissingBean(name = "...")` on each shipped bean is exactly what lets
> your app **override** a shipped controller: declare your own bean with the same name
> (e.g. `countryController`) and it replaces the default — the Laravel
> "publish & override" behaviour.

### 8. Register in the sidebar — `cms_modules` row

The left-nav menu is **DB-driven**, not hardcoded (`ViewRenderer.buildModuleHierarchy`).
Use the wizard:

```bash
./htcms cms:module --name Brands --controller brand --icon "fa fa-tag" --parent-id 0 --position 10
```

`controller_name` must equal your controller's URL segment / bean name; `parent_id`
nests the item under a menu group (`0` = top level). Non-admin roles see a module only
when granted via `cms_permissions`.

**Menu section.** `cms_modules.menu_group` (nullable) is the heading a top-level item is shown under. HashtagCMS's own
items use `HashtagCMS`; your app's items have none by default and sit in their own section, under a line. Give them a
group (e.g. `Shop`) for their own heading: Settings > CMS Modules, "Menu Section". With no group on any item the menu
has no headings at all.

---

## The `configure()` DSL

Set inside `configure()` on the controller. Defined in `BaseController`.

| Method | Purpose |
|---|---|
| `dataFields(String…)` | Listing columns. Dot notation (`lang.name`, `zone.name`) reads a related field. |
| `dataWith(String…)` | Relations to eager-load for the listing. |
| `actionFields(String…)` | Per-row action buttons (`edit`, `delete`). It also says which actions the module offers: delete and publish run only when listed, and an empty `actionFields()` offers none. |
| `bindData(key, supplier)` | Data made available to the form (e.g. dropdown options). |
| `extraData(key, supplier)` | Extra attributes added to the listing response. |
| `dataWhere(DataWhere…)` | Default filters applied to the listing query. |
| `moreActions(list)` / `moreActionBarItems(list)` | Extra row / toolbar actions. |
| `minResults(long)` | Hide delete when row count ≤ this (protect seed rows). |
| `showAddButton(boolean)` | Toggle the "Add New" button. |
| `editView(name)` / `listView(name)` | Override the default view names. |

### Save helpers (call from `/save`)

| Helper | Use when |
|---|---|
| `saveEntityData(request, data, model)` | No translations. |
| `saveWithLang(request, data, langData, model)` | Has a `*Lang` table. |
| `saveDataWithLangAndSite(...)` / `saveDataWithLangAndPlatform(...)` | Also writes a site / platform pivot. |
| `pick(request, "a", "b", …)` | Whitelist request keys into the save map. |
| `validationError(validation, request, model)` | Render the error page when validation fails. |

---

## Checklist for any new module

1. `Brand` entity (+ `BrandLang` if translatable) in **core**.
2. Flyway migration for `brands` (+ `brand_langs`), in the `mysql`, `postgresql` and `sqlite` folders.
3. `BrandWrapper` (+ `BrandLangWrapper`) in **admin/cmsmodel**.
4. `BrandController` — `configure()` + `/save` only.
5. `brand/addedit.html` form template.
6. `@Bean` in `AdminAutoConfiguration` (library only) — or nothing (consuming app).
7. `cms_modules` row via `./htcms cms:module` (sidebar entry).

A simple lookup module (like Zone) skips steps for the `*Lang` entity/wrapper and uses
`saveEntityData` instead of `saveWithLang`.

---

## See also

- [Console Commands](02-console-commands.md) — full reference for the `cms:*` generators.
- [Admin Permissions and Adding Your Own](17-admin-permissions.md) — protecting a custom action such as `export` with `@AdminAction`.
- `hashtagcms-core/src/main/resources/db/hashtagcms/README.md` — schema migrations.
