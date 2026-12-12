# Console Commands Reference

HashtagCMS Java provides a console — **`./htcms`** — the equivalent of Laravel's
`php artisan`. It exposes `cms:*` commands to install the CMS, scaffold code, and
manage data, backed by the same Spring context the web app uses.

> **One command, `./htcms`.** It runs the server (`./htcms serve`, `dev`, `stop`,
> `status`, `build`, `assets`, ...: see [RUNNING.md](../RUNNING.md)) and the application's
> `cms:*` **commands**, documented on this page. (It replaces the old `./cms` script.)

## Running Commands

The bundle jar has two run modes (mirroring Laravel's split of `artisan` vs the web
entrypoint), chosen from the first argument:

- **web** — `java -jar hashtagcms-app.jar` (no `cms:*` arg) boots the embedded server.
- **cli** — `java -jar hashtagcms-app.jar cms:<command> …` runs one command with the
  web server disabled, then exits.

For a `cms:*` command, `./htcms` uses cli mode. It runs the newest built jar, honours `JAVA_HOME`
(the project requires **JDK 21**), and points Java at the project's `config/application.properties`, as `./htcms serve`
does, so CLI runs use the same database and prefixes as the server. It also keeps a value with spaces
(`--site-name 'My Site'`) together.

```bash
# Build the jar once (or use ./htcms build):
mvn -DskipTests -pl hashtagcms-app -am package

./htcms cms:help             # list every command (also: ./htcms with no arguments)
./htcms cms:install --help   # options of a single command
```

Commands use the database from `config/application.properties`, the environment or the defaults in the jar. To
target a **different** database (e.g. a fresh install), set it in the environment —
these are read as standard Spring properties and don't interfere with command parsing:

```bash
SPRING_DATASOURCE_URL="jdbc:mysql://localhost:3306/newdb" \
SPRING_DATASOURCE_USERNAME=root SPRING_DATASOURCE_PASSWORD=secret \
  ./htcms cms:install
```

Options are `--kebab-case`; quote values that contain spaces.

---

## Available Commands

### Installation & Setup

#### cms:install

Install HashtagCMS: create the schema and seed data.

For a first install step by step, see the [Installation Guide](01-installation.md#creating-the-tables-and-the-first-admin).
Apps that use HashtagCMS as a dependency run it with their own jar, with the same options:
`java -jar my-app.jar cms:install --admin-email you@co.com --admin-password 'Secret1!'` (it starts without the web
server and exits when done). The other `cms:*` commands are in the bundle only.

**Usage**:
```bash
./htcms cms:install
./htcms cms:install --admin-email you@co.com --admin-password 'Secret1!'
./htcms cms:install --admin-email you@co.com --site-name 'My Site' --site-domain https://www.example.com
```

**What it does**:
- Verifies the database connection
- Creates the schema by running the bundled Flyway migrations for the connected database
  (`db/hashtagcms/mysql` for MySQL and MariaDB, `postgresql`, or `sqlite`, picked from the JDBC URL)
- Seeds the CMS tables from the JSON snapshots at `classpath:db/seed/*.json`
  (foreign-key checks are disabled during the load)
- With `--admin-email`, finishes the install as the browser installer would (PHP: the same): names the
  site and sets its domain and a new context, once, then creates the Staff admin. Without it no admin is
  created and `/install` stays open, so you finish the setup in the browser (PHP: the same)
- Publishes `HashtagCmsInstalledEvent` (source `console`) once the seed has loaded cleanly, so
  add-ons can add their admin modules and permissions (see [cms:packages-register](#cmspackages-register)).
  A listener that throws makes the command report the failure instead of "Install complete."

**Options**:

| Option | Default | Description |
|---|---|---|
| `--langs` | `en` | Comma-separated languages to install, e.g. `en,fr` (adds each to every seeded site with its translations) |
| `--schema-only` | `false` | Create schema only; skip seeding |
| `--force` | `false` | Seed even tables that already contain rows |
| `--admin-email` | — | After seeding, reset/create this Staff admin |
| `--admin-password` | — | Password for `--admin-email` (a random one is printed once when left out) |
| `--admin-name` | `Admin` | The admin's name |
| `--site-name` | `HashtagCMS` | Site name (with `--admin-email`) |
| `--site-title` | the site name | Site title |
| `--site-domain` | `htcms.admin.app-url` / `APP_URL`, else `http://localhost:<server.port>` | Scheme, host and port the site answers on. The frontend finds the site by it. |
| `--site-context` | a new UUID | Site context |

**Interactive**: No. Idempotent — already-populated tables are skipped.

---

#### cms:packages-register

For an add-on added to a site that is already installed: publishes `HashtagCmsInstalledEvent`
(source `packages-register`) so the add-on adds its admin modules and permissions the same way it
would during `cms:install`. The PHP edition's command also runs package migrations first; Java
add-ons bring their own schema, so there is nothing to migrate.

```bash
./htcms cms:packages-register
```

An add-on listens like this, and must be idempotent because the event can come more than once:

```java
@Component
class InvoiceModules {
    private final JdbcTemplate jdbc;
    InvoiceModules(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @EventListener
    public void register(HashtagCmsInstalledEvent event) {
        jdbc.update("INSERT INTO cms_modules (name, controller_name, ...) SELECT 'Invoices', 'invoice', ... "
                + "WHERE NOT EXISTS (SELECT 1 FROM cms_modules WHERE controller_name = 'invoice')");
    }
}
```

The web installer publishes the same event (source `browser`) after its seed step.

---

#### cms:install-unlock

Frees the web installer. The browser that opens `/install` first owns it until the
install finishes; if that browser is gone, run this so the next one to open `/install`
gets it. An unused claim also lapses by itself after `htcms.installer.claim-minutes`
(30 by default).

```bash
./htcms cms:install-unlock
```

---

#### cms:help

List every `cms:*` command with a one-line description. `./htcms` with no arguments, `./htcms -h` and
`./htcms cms` do the same. `./htcms cms:help cms:install` tells you to run `./htcms cms:install --help`,
which prints that command's options.

```bash
./htcms cms:help
```

---

#### cms:version

Display the current HashtagCMS version: the admin build id `htcms.admin.version` (env `BE_RESOURCE_VERSION`).

**Usage**:
```bash
./htcms cms:version
```

**Output**:
```
Hashtag CMS (Java) — version 091220261100
```

---

#### cms:showInstructions

Print getting-started instructions.

**Usage**:
```bash
./htcms cms:showInstructions
```

---

#### cms:user-password

Set (reset) a user's password, encoded with BCrypt (strength 12) — the same encoding
the web login verifies against. There is no PHP equivalent (Laravel uses `tinker`).

**Usage**:
```bash
./htcms cms:user-password admin@admin.com 'S3cret!'
```

**Options**: None (email and password are positional arguments).

---

#### cms:version-bump

PHP: `cms:version-bump`. Bump the asset versions added to CSS, JS and image URLs as `?v=`, so
browsers and CDNs fetch the new files after a release. The values go into `config/application.properties`; the
app reads them at start-up, so restart it afterwards (`./htcms restart`).

| Key | Used by |
|---|---|
| `htcms.frontend.version` (PHP `FE_RESOURCE_VERSION`) | `%{version}%`, `h.css()`, `h.js()`, `h.image()`, `h.asset()` |
| `htcms.admin.version` (PHP `BE_RESOURCE_VERSION`) | `#adminAssets.asset()` in admin templates |

**Usage**:
```bash
./htcms cms:version-bump              # both, set to the current date and time (ddMMyyyyHHmm)
./htcms cms:version-bump --fe         # only the frontend
./htcms cms:version-bump --be         # only the admin panel
./htcms cms:version-bump --set 3.1.2  # a value of your own
./htcms cms:version-bump --show       # print the current values, change nothing
./htcms cms:version-bump --config-file /srv/htcms/config/application.properties
```

Like every `./htcms` command it starts the app in CLI mode, so the database settings must be set.

---

#### cms:upgrade

Upgrade a jar-based install from a GitHub release. A running JVM can't load a newer jar's
migrations, so it is two runs:

```bash
./htcms cms:upgrade --dry-run          # the target version and the pending migrations, nothing changed
./htcms cms:upgrade                    # latest release (or --version v1.2.0): back up, download, verify
./htcms cms:upgrade --migrate          # with the new jar: apply its Flyway migrations, clear the caches
./htcms restart
```

| Option | Default | Description |
|---|---|---|
| `--version` | latest | Release tag to upgrade to, e.g. `v1.2.0` |
| `--dry-run` | `false` | Only show the target version and pending migrations |
| `--migrate` | `false` | Apply pending migrations and clear caches (run after the download) |

The release comes from `htcms.upgrade.repository` (default `hashtagcms/hashtagcms-java`). See
[GitHub Setup and Upgrade](14-github-setup-and-upgrade.md#2-upgrading-cmsupgrade) for what is backed up.

---

#### cms:setup-standalone

PHP: `cms:setup-standalone`. Turns this install into a frontend with no database of its own that reads
a HashtagCMS API ([Headless Frontend](15-headless-frontend.md)). It writes the settings into
`config/application.properties`: `htcms.frontend.data.mode=api`, `htcms.frontend.data.api-base-url` and, when given,
`htcms.api.internal-key`. Restart afterwards (`./htcms restart`).

```bash
./htcms cms:setup-standalone --api-url https://admin.example.com/hashtag-cms/api/hashtagcms
./htcms cms:setup-standalone --api-url https://admin.example.com/hashtag-cms/api/hashtagcms --internal-key 's3cret' --force
```

| Option | Default | Description |
|---|---|---|
| `--api-url` | *(required)* | The API's base URL, including its prefix |
| `--internal-key` | — | Shared secret, the same as the API's `htcms.api.internal-key` |
| `--config-file` | `config/application.properties` | The file to update |
| `--force` | `false` | Overwrite keys the file already sets |

Views and assets ship inside the jars, so unlike PHP nothing is published: override a template by
putting a file with the same path on the classpath.

---

## Code Generation

### cms:module _(Full Scaffold)_

Scaffold an **entire** admin-panel module in one command — entity, wrapper,
controller, view template, Flyway migration, **and** the `cms_modules` menu row.
The other `cms:*` generators below produce one file each; `cms:module` produces the
whole module. Run it in a terminal to be prompted for the required values, or pass
everything as options.

**Usage**:
```bash
# Simple lookup module (a translatable-free `name` column)
./htcms cms:module --name Tags --controller tag --fields "slug:string,priority:int"

# Multilingual module (name lives per-language, like Country)
./htcms cms:module --name Brands --controller brand --with-lang \
  --fields "logo:string,rank:int,active:bool" --icon "fa fa-tag"

# Preview only — writes nothing
./htcms cms:module --name Products --controller product --dry-run
```

**Options / prompts**:

| Option | Default | Description |
|---|---|---|
| `--name` | *(prompted)* | Menu label, e.g. `Products` |
| `--controller` | *(prompted)* | URL/controller segment (singular, lower-case), e.g. `product` |
| `--fields` | *(none)* | Scalar columns: `name[:type][,name[:type]…]`. Types: `string`, `text`, `int`, `long`, `bool`, `decimal`, `date` (default `string`). |
| `--with-lang` | `false` | Create a translatable `*_langs` table (the `name` label lives per language). |
| `--sub-title` | `Manage <name>` | Sub-title shown in the UI |
| `--icon` | `fa fa-cube` | Font Awesome icon class |
| `--parent-id` | `0` | Parent module id (0 = top level) |
| `--position` | `100` | Sort position |
| `--dry-run` | `false` | Print the file plan and exit without writing. |
| `--skip-db-row` | `false` | Generate files but do not insert the `cms_modules` row (useful with no DB). |
| `--output` | `generated` | Output dir — **used only outside the monorepo** (see below). |
| `--force` | `false` | Overwrite files that already exist. |

**What it generates** (for controller `brand`, `--with-lang`):

| File | Purpose |
|---|---|
| `…/core/model/Brand.java` | JPA entity |
| `…/core/model/BrandLang.java` | translations (only with `--with-lang`) |
| `…/admin/cmsmodel/BrandWrapper.java` | Eloquent wrapper |
| `…/admin/cmsmodel/BrandLangWrapper.java` | lang wrapper (only with `--with-lang`) |
| `…/admin/controller/BrandController.java` | controller with a working `/save` |
| `…/templates/views/be/modern/brand/addedit.html` | add/edit form |
| `…/core/resources/db/hashtagcms/{mysql,postgresql,sqlite}/V<n>__create_brands.sql` | table(s), one migration per supported database |
| `cms_modules` row | left-nav entry |

**Where files land** — when run inside the HashtagCMS monorepo, files are written
straight into `hashtagcms-core` / `hashtagcms-admin` (packages `org.hashtagcms.core.*`
and `org.hashtagcms.admin.*`); the migration version auto-increments (`V<max+1>__…`, the same number in all
three folders).
Run **outside** the monorepo (e.g. in a consuming app) and everything is written
under `--output` (default `generated/`) using `org.hashtagcms.app.*` packages — move the
files into your source tree.

**Auto-wiring** — the generated controller carries `@HashtagAdminController` and the
wrapper carries `@EloquentModel`, so Spring component scanning registers both
automatically. **No `AdminAutoConfiguration` edit is needed.** (In a consuming app,
make sure your `@ComponentScan` covers the packages the files were moved into.)

**After generating**: rebuild (`./htcms build`), apply the migration (enable Flyway or
run `cms:install` on a fresh DB), and restart — the module appears in the left-nav.

> The single-file generators below (`cms:controller`, `cms:model`, `cms:validator`)
> remain useful for adding one piece to an existing module or customising output
> packages. `cms:module` is the fast path for a brand-new module.

---

Like PHP's, these generators **read the table from the live database**: create the table first
(or run `cms:module`). `Product` reads `products` (or `product`); `--table` picks another. A
`<singular>_langs` table makes the module multilingual, and each `*_id` column becomes a relation
and a dropdown when a wrapper for the related table exists (the CMS's own, such as `ZoneWrapper`,
or one you generated). Rules follow PHP: `required` for NOT NULL columns without a default,
`max:N` for strings, `numeric`, `integer`, `date`, and `nullable|` otherwise. Columns the CMS fills
itself (`id`, `created_at`, `updated_at`, `deleted_at`, `insert_by`, `update_by`, `user_id`,
`position`) are left off forms and rules.

#### cms:controller

Create an admin controller extending `BaseController`, and its `addedit.html` form, from the table.
The controller has the listing columns (`id`, `lang.name`, `zone.name`, ...), `dataWith`, a
`bindData` dropdown per relation, and a `/save` handler with the table's rules, checkbox and date
handling and the language fields. The form has a field per column: dropdown, checkbox, number,
date / date-time, textarea, colour picker or enum list.

**Usage**:
```bash
./htcms cms:controller Product --module product
```

**Options**:

| Option | Default | Description |
|---|---|---|
| `--table` | *(name's plural)* | Table to read |
| `--module` | *(lower-cased name)* | URL segment |
| `--package` | `org.hashtagcms.app.controller` | Java package |
| `--model-package` | `org.hashtagcms.app.model` | Entity package, when the CMS has no entity for the table |
| `--wrapper-package` | `org.hashtagcms.app.cmsmodel` | Wrapper package, when the CMS has no wrapper for the table |
| `--output` | `generated` | Output directory (the form goes to `<output>/templates/views/be/modern/<module>/`) |
| `--force` | `false` | Overwrite if the file exists |

---

#### cms:model

Create the JPA entity (and the `_langs` entity) and the `EloquentWrapper` from the table: one field
per column, a `belongsTo` per `*_id` column, `hasOne("lang")` / `hasMany("langs")` for a `_langs`
table, and soft deletes when the table has `deleted_at`. When the CMS already has an entity for the
table, only the wrapper is written.

**Usage**:
```bash
./htcms cms:model Product
```

**Options**: `--table`, `--package` (`org.hashtagcms.app.cmsmodel`), `--model-package`
(`org.hashtagcms.app.model`), `--output` (`generated`), `--force`.

---

#### cms:validator

Create a validator rules class with the table's rules (main columns, then `lang_*` for the `_langs`
table), used with `HashtagCmsValidator`.

**Usage**:
```bash
./htcms cms:validator Product
```

**Options**: `--table`, `--package` (`org.hashtagcms.app.validation`), `--output` (`generated`), `--force`.

---

#### cms:auth

Create a frontend auth controller stub.

**Usage**:
```bash
./htcms cms:auth
```

**Options**: `--package` (`org.hashtagcms.app.controller`), `--output` (`generated`), `--force`.

> Generators write starter `.java` files under `--output` (default `generated/`);
> move them into your source tree. Existing files aren't overwritten without `--force`.

---

## Data & Operations

#### cms:validation

List a table's columns (name, type, nullability) and print its validation rules, as PHP does,
ready to paste into `Map.ofEntries(...)`. When the table has a `<singular>_langs` table, its rules
follow as `lang_*` keys.

**Usage**:
```bash
./htcms cms:validation users
```

---

#### cms:exportdata

Export tables' rows to JSON files, one `<table>.json` per table. With no table every base
table is exported.

**Usage**:
```bash
./htcms cms:exportdata cms_modules --output export
./htcms cms:exportdata --output export
./htcms cms:exportdata --tables=sites,cms_modules --limit=100
./htcms cms:exportdata --exclude=cms_logs,background_jobs --unique-columns='{"cms_modules":["controller_name"]}'
```

**Options** (the same as PHP's):

| Option | Default | Description |
|---|---|---|
| `--tables` | all | Comma-separated tables to export (a table name as the first argument also works). |
| `--exclude` | — | Comma-separated tables to leave out. |
| `--limit` | all | Most rows per table. |
| `--output` | `export` | Output folder. |
| `--unique-columns` | see below | JSON of table to the columns `cms:importdata --check-existing` matches on. |

Next to the files it writes `_unique_columns.json`: per table the columns from `--unique-columns`,
else PHP's defaults (`users` → `email`, `roles`/`permissions` → `name`, `countries`/`languages`/
`currencies` → `code`, `sites` → `domain`, `country_langs`/`category_langs` → their two ids), else
`id`, else a common unique column (`email`, `username`, `code`, `slug`, `uuid`), else the `*_id`
columns. Temporal columns are stored in MySQL string form so re-import is lossless. Several tables are
exported at once (`htcms.data.parallel-tasks`, default 4), except on SQLite.

---

#### cms:importdata

Import rows from a JSON file produced by `cms:exportdata`, or every file in the folder it wrote
(the Java side of PHP's seeder classes).

**Usage**:
```bash
./htcms cms:importdata export/cms_modules.json
./htcms cms:importdata export/cms_modules.json --table cms_modules
./htcms cms:importdata export --check-existing --update-domain
```

**Options**:

| Option | Default | Description |
|---|---|---|
| `--table` | file name | Target table, for a single file. |
| `--check-existing` | `false` | Skip rows already in the table, matched on the columns in the export's `_unique_columns.json` (else PHP's defaults, else `id`). Without it a row whose id exists fails the import. |
| `--update-domain` | `false` | Afterwards set every site's `domain` to the host of `htcms.admin.app-url` (or `APP_URL`), as PHP does with `APP_URL`. |

A folder is loaded with foreign keys relaxed, as the seed is, so file order doesn't matter; a
single file keeps them checked. PHP's `--class` (which seeder to run) and `--force` (run in
production) have no Java counterpart: the folder is the set of files, and there is no production
prompt.

---

#### cms:test-adminpanel

Runs the admin panel's test suite with Maven, from the root of a source checkout.

```bash
./htcms cms:test-adminpanel
./htcms cms:test-adminpanel --filter='PermissionService*'
./htcms cms:test-adminpanel --group=policy
```

| Option | Description |
|---|---|
| `--filter` | Only tests matching this Surefire `-Dtest` pattern (PHP `--filter`). |
| `--group` | Only tests with this JUnit tag (`-Dgroups`, PHP `--group`). |

PHP's `--testdox` and `--no-dusk` have no counterpart: Maven prints each test class's result, and
there are no Dusk browser tests in Java.

---

#### cms:register-modules-from-view-folder

Scan a theme's template folder and register each template as a Frontend Module
(a row in `modules`).

**Usage**:
```bash
./htcms cms:register-modules-from-view-folder --site-id 1
./htcms cms:register-modules-from-view-folder --path path/to/views/fe/modern --site-id 1
```

**Options**:

| Option | Default | Description |
|---|---|---|
| `--path` | `hashtagcms-frontend/…/views/fe/modern` | Directory of templates to scan |
| `--site-id` | `1` | Site to register the modules for |

**What it does**: for each `.html`, derives `view_name`, a `MODULE_*` alias, and a
title-cased name; skips folders `auth/_layout_/_services_/example/fragments` and
modules that already exist.

---

#### cms:language-install

Install languages: insert into `langs` and link each to a site in `lang_site`.

**Usage**:
```bash
./htcms cms:language-install fr,de,ar --site-id 1
```

**Options**: `--site-id` (default `1`); `--langs fr,de` works as well as the argument (PHP's form).

**What it does** (PHP: `cms:language-install`), for each ISO code:

1. Inserts the language when it is missing (name and RTL flag from a built-in table for common
   languages; `ar/he/ur/fa` are flagged RTL).
2. Links it to the site (`lang_site`).
3. Copies the default language's rows in every `*_langs` content table (categories, pages, static
   content, countries, site text, ...) to the new language, only in tables where it has no rows yet, so
   the content exists in the new language, ready to translate in the admin.
4. Applies the bundled translations where there are some (Hindi and Chinese, from PHP's seed files),
   only to the rows copied just now, so text already translated in the admin is never overwritten.
5. Updates the site's language count.

Re-runs report "already present". `cms:install --langs en,fr` uses the same steps.

---

## Fresh Install Walkthrough

```bash
# 1. create an empty database
mysql -uroot -p -e "CREATE DATABASE mycms CHARACTER SET utf8mb4;"

# 2. create schema + seed, with a known admin login
SPRING_DATASOURCE_URL="jdbc:mysql://localhost:3306/mycms" \
  ./htcms cms:install --admin-email you@co.com --admin-password 'Secret1!'

# 3. optional: add languages / register theme modules
SPRING_DATASOURCE_URL="jdbc:mysql://localhost:3306/mycms" ./htcms cms:language-install fr,de
SPRING_DATASOURCE_URL="jdbc:mysql://localhost:3306/mycms" ./htcms cms:register-modules-from-view-folder
```

The seed is a snapshot of the reference dataset (sites, hooks, categories, modules,
`cms_modules`, roles, users, world cities, …). Because it includes a `users` snapshot,
always set your own admin via `--admin-email/--admin-password` (or `cms:user-password`)
rather than relying on the seed's password.

---

## Next Steps

- [Configuration](03-configuration.md) — Configure your CMS
- [Configuration Reference](04-config-reference.md) — All configuration keys
