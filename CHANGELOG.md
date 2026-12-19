# Changelog

All notable changes to HashtagCMS Java are recorded here, newest first. Each release lists what changed, what to do
when upgrading, and the PHP release it keeps in step with, where there is one.

When you change behaviour, add a line under **Unreleased** in the same change. At release time, rename **Unreleased**
to the version and date and start a new empty **Unreleased** section.

## Unreleased

## 1.0.1 (2026-12-19)

### Fixed
- **Festival flags on a PostgreSQL database built by HashtagCMS PHP:** `autoplay`, `loop`, `hover`, `controls` and
  `hide_on_complete` are real `boolean` columns there (Laravel `$table->boolean()`), `smallint` in the library's
  baseline. Saving a festival failed with "column autoplay is of type boolean but expression is of type integer".
  The fields stay `Integer` (0/1) and now read and write either column type (`FlagType`). Nothing to do when
  upgrading. Other entities checked against the PHP schema: no other `boolean` column (`cms_permissions.readonly`
  is a `tinyInteger` in PHP and already mapped as `smallint`).

- **Startup failed in an app with a sign-in of its own:** the website's and the admin panel's security chains,
  "Log out other devices" and the `api`-mode sign-in looked up the one `UserDetailsService` and stopped startup when
  the app had a second one next to the library's ("expected single matching bean but found 2"). They now take the
  library's own user store (`CmsUserDetailsService`, which core's `CustomUserDetailsService` implements) even when
  the app's is `@Primary`; without core they use the app's only (or `@Primary`) one, as before.

- **The rate limiter counted an app's own pages:** it matched any POST whose path *ended* in `/login`, `/contact`,
  `/profile`, `/register`, `/publish`... so an app's `/my/login` or `/my/contact` got a bare 429 after a few tries.
  It now limits the library's own routes only, by exact path: the frontend's, the admin panel's under
  `htcms.admin.prefix` and the API's under `htcms.api.route-prefix` (a custom prefix is followed; before, the cache
  rule matched any `.../cache/<action>`). Same limits and keys as before; the frontend's `POST /comment/saveComment`
  is now counted as `comment` too.

### Added
- **`htcms.api.routes.enabled`** (default `true`): `false` publishes no API route (the private cache API included),
  while the API module's services and the in-process load-data provider and gateways stay, for a website that draws
  its pages from the database and offers no headless API.
- **`htcms.frontend.public-routes.enabled`** (default `true`): `false` leaves the frontend drawing pages only: no
  sign-up, profile, password-reset, contact, newsletter, comment, analytics/KPI, blog list and story, `/sitemap.xml`,
  `/health` or remote cache-clear routes. Their services stay available in-process. `/health` moved from
  `HomeController` to its own `HealthController` (same address and answer).
- **`htcms.session.table`** (default `sessions`): the table database sessions are kept in, so a website can keep
  its sessions apart from PHP's `sessions` table. A plain table name only; anything else stops startup.
- **`htcmsSessionDataSource`:** when the app declares a DataSource bean with this name (with
  `defaultCandidate = false`), database sessions use it instead of the main DataSource, so a website whose main
  pool is read-only can still write its sessions (docs/03, Sessions on several servers).

## 1.0.0 (2026-12-19)

First release of HashtagCMS Java, under Apache 2.0: a Spring Boot 4.2 / Java 21 edition of HashtagCMS with packages
`org.hashtagcms.*`, published to Maven Central under `org.hashtagcms` as modules (`hashtagcms-core`, `-support`,
`-common`, `-contract`, `-api`, `-frontend`, `-admin`, `-starter`, `-bom`, `-testkit`). PHP is the reference: the API,
the admin and the pages behave as in HashtagCMS PHP.

### Running it
- **Four ways to run:** the bundle (admin, API and website in one jar), API only, admin only, or the website alone.
  The website reads the database directly (`htcms.frontend.data.mode=database`, the default) or calls a HashtagCMS
  API (`api`, with `htcms.frontend.data.api-base-url`); in `api` mode it has no database, JPA or Flyway on its
  classpath and works against both the Java and the PHP API. See docs/15.
- **Inside your own app:** add `hashtagcms-starter` (or single modules) to a Spring Boot app and run
  `java -jar my-app.jar cms:install`. The admin has its own security chain and sign-in page, so a host app's own
  `SecurityFilterChain` leaves it secured.
- **Databases:** MySQL 8, MariaDB, PostgreSQL 13+ and SQLite (`jdbc:sqlite:./hashtagcms.db`, for a demo or a small
  site with no database server). Query modules can run on extra databases declared under `htcms.datasources.<name>`
  (docs/18).
- **Settings** are standard Spring Boot: defaults in the jar, your values in `config/application.properties` (copy
  `config/application.properties.example`), environment variables and command-line arguments on top. Every
  HashtagCMS key starts with `htcms.` (docs/16).
- **`./htcms`** runs the server (`serve`, `dev` with hot reload, `stop`, `restart`, `status`, `build`, `test`,
  `assets`, `logs`) and every `cms:*` command.
- **Docker:** `docker-compose.yml` starts the app with its own MySQL, as a non-root user, with a health check and a
  volume for uploads.
- **Several servers or containers:** sessions are kept in PHP's `sessions` table by default, as in Laravel, so
  every server sees the same sign-in, admin site and form tokens, with no Redis needed
  (`htcms.session.store=memory` keeps them in memory; docs/03).
- **Log out other devices:** a button on the admin dashboard and the website profile page ends the user's other
  sessions and remember-me cookies; this browser stays signed in (docs/03).
- **`clear-cache` permission:** the private cache API (`/private/cache/v1/*`) takes an admin, or a Staff user
  whose role has `clear-cache` (seeded, given to no role).
- **Health checks:** `/actuator/health/liveness` and `/actuator/health/readiness` (database included) for Docker,
  Kubernetes and load balancers, next to the plain `/health` (docs/03).
- Virtual threads by default; page modules load in parallel and see the request's site, language and user.

### Installing and upgrading
- **Web installer** at `/install`: the first browser to open it owns it (claim cookie, lapses after 30 idle minutes,
  `cms:install-unlock` frees it); it closes once the site is installed.
- **`cms:install`** creates the schema, seeds the CMS data (the same seed as PHP), and with `--admin-email` sets up
  the site and the first admin (`--site-name`, `--site-title`, `--site-domain`, `--site-context`, `--admin-name`).
  `cms:language-install hi` (or `zh`) adds PHP's translations.
- **Schema:** one Flyway baseline (`V1__baseline.sql`) per database in
  `classpath:db/hashtagcms/<mysql|postgresql|sqlite>`, recorded in its own `htcms_schema_history` table, so a host
  app's own Flyway (`db/migration`, `flyway_schema_history`) runs beside it untouched. Later releases ship new
  migrations, applied by `cms:upgrade --migrate` or `htcms.db.migrate=true`.
- `HashtagCmsInstalledEvent` lets add-ons register their admin modules and permissions on install, or later with
  `cms:packages-register`.

### Website
- Pages render as in PHP: themes from the themes table (`views/fe/<directory>`), theme and category head and footer
  HTML, modules in hooks and in the skeleton (`%{cms.module.<alias>}%`), modules inside module views, the scripts
  stack, the flash message box, festivals with Lottie players, right-to-left languages, the 404 page and the
  maintenance page (503).
- **Module types:** Static, Query (SQL, or JSON with `htcms.admin.json-query-in-query-module`), Service, UrlService,
  QueryService, ServiceLater and Custom, with PHP's parameter rules: queries are bound from the page's context values,
  and only UrlService passes the visitor's parameters (its data_key_map keys).
- **SEO:** one address per page (the default language and platform are left out of the URL, other forms answer 301),
  `<link rel="canonical">`, hreflang links, `/sitemap.xml` and the generator tag (docs/20).
- **Routing as in PHP:** site by domain (and `htcms.frontend.domains`), language and platform from the URL or the
  `x-lang` / `x-platform` headers, dynamic category patterns (`{year}/{slug?}`), and per-category page controllers
  (`CmsPageController`).
- Sign-in, registration, password reset, profile, comments, contact and newsletter forms, blog lists and stories,
  read counts and Google Tag Manager.
- Theme assets with a version (`?v=`), served by the app or a CDN (`htcms.frontend.assets-base-url`); media on local
  disk, S3, MinIO or GCS (`HTCMS_MEDIA_PATH`).
- Template helpers from PHP on `h` (`h.languageUrl`, `h.siteProps`, `h.configData`, `h.sharedData`,
  `h.headerMenuHtml`, `h.getFormattedDate` and more).

### Admin
- The modules of the PHP admin, built on `@hashtagcms/admin-ui-kit` 2.1.3, with PHP's save rules and validation
  messages (translatable through `validation_<lang>.properties`). HashtagCMS's own menu items sit under a
  "HashtagCMS" heading (`cms_modules.menu_group`), apart from your app's modules.
- Its own sign-in page at `<htcms.admin.prefix>/login` (staff only) with forgot and reset password; the prefix is
  configurable.
- **Permissions as PHP's policy:** read, edit, delete, publish and download rights, read-only grants, contributors
  limited to their own records, site admins to their own sites, and the rank rule (you manage only people and roles
  below you). Your own actions with `@AdminAction`, `can()` and `${@cms.can(...)}`; module policies with
  `ModulePolicy` (docs/17).
- Records HashtagCMS needs (site 1, user 1, a site's default language, platform, theme and category, the core
  modules) can't be deleted; soft-deleted rows are hidden everywhere.
- **Background jobs** for site clone and language copy, with live progress, retries and resume, on the `database`,
  `redis`, `sqs` or `sync` driver (`htcms.jobs.*`).
- **Events and webhooks:** every admin change fires `CmsDataChanged`; `htcms.events.webhooks[n].*` posts it as signed
  JSON (docs/19).
- CSV download, content copier, site cloner, Site Settings, Category Settings, Page Manager, gallery, festivals and
  the audit log.

### API
- PHP's paths under `/api/hashtagcms` (`htcms.api.route-prefix`) and PHP's JSON: site configs, load-data,
  load-data-mobile, load-module, load-hook, blog latests and story, sitemap, comments, contact, newsletter,
  analytics, user register, login, profile and password reset, and the private cache routes.
- Bearer tokens, the internal key for a trusted frontend, ETag / 304 on GET answers, and PHP's error bodies.
- `format=html` on load-module and load-hook answers the HTML alone (`text/html`): the module (or the hook's modules)
  rendered through the theme templates as the website renders it; without it the answer is JSON. A server without the frontend
  answers `501` to `format=html`. See docs/15.
- load-module and load-hook answer only the module or the hook, with no `meta`: a module has `id`, `name`, `alias`,
  `viewName`, `dataType`, `data` and `moduleProps` (its query, cache and admin settings are not sent); a hook has
  `id`, `name`, `alias`, `direction` and its `modules`. Same as PHP.
- `withCss` and `withJs` with `format=html`: the theme's and the category's stylesheets (before the HTML) and scripts
  (after it), taken from their header and footer content. Without `format=html` they add `css` and `js` lists to the
  JSON (`{"href"}`, `{"src"}` or `{"inline"}`, with the tag's other attributes). Same as PHP.

### Security
- Rate limits for sign-in, password reset, forms, comments, profile and cache actions (`htcms.security.rate-limit.*`).
- Password reset never reveals which e-mails are registered; public form input is stored as plain text; CSV cells
  are spreadsheet-safe; service modules can't reach cloud metadata or link-local addresses; `{{env.*}}` never prints
  secrets; `?cacheDown=true` works for staff only.

### Caching and operations
- In-memory cache (Caffeine, with TTLs and a size limit) or Redis (`REDIS_ENABLED=true`); if Redis is down, pages
  come from the database. Optional cache warm-up at startup.
- Log shipping (Graylog, Last9) and the admin audit log.
- Code generators that read the table: `cms:module`, `cms:controller`, `cms:model`, `cms:validator`,
  `cms:validation`.
- `cms:exportdata` / `cms:importdata`, `cms:version-bump`, `cms:setup-standalone`, `cms:upgrade`.
- Licence checks for add-on modules (`org.hashtagcms.common.license`, docs/21); HashtagCMS itself never asks for a
  key.
