# Changelog

All notable changes to HashtagCMS Java are recorded here, newest first. Each release lists what changed, what to do
when upgrading, and the PHP release it keeps in step with, where there is one.

When you change behaviour, add a line under **Unreleased** in the same change. At release time, rename **Unreleased**
to the version and date and start a new empty **Unreleased** section.

## Unreleased

Everything since the code first published on GitHub (commit `18a07e8e`, 2026-12-04). 1.0.0 is not on Maven Central
yet, so these changes will ship in the first Maven Central release.

- **Licence check for add-on modules is back** (from the old private edition, reworked): `org.hashtagcms.common.license` (`LicenseEnforcer`, `AbstractModuleLicenseGuard`, `@ConditionalOnLicense`, settings `htcms.license.*`, env `HTCMS_LICENSE_KEY`) plus testkit helpers. HashtagCMS itself never asks for a key and nothing changes for a normal install: `license-client-jvm` is an optional dependency, so the check only switches on when an add-on that needs a licence brings it, and even then only for that add-on. Each add-on gets its own trial. See docs/21-licensing-add-ons.md.
- **Deleted rows are hidden everywhere, like PHP**: every entity with `deleted_at` (37) carries `@SQLRestriction("deleted_at IS NULL")`, so `findAll()`, `findById()`, JPQL and relations skip soft-deleted rows the way PHP's `SoftDeletes` does (before, forms and lists such as Site Properties' platforms, Category Settings' themes or Site Settings showed deleted rows). Links from a live row to a deleted one (country zone/currency, site texts, country names, theme site) now read as empty instead of failing, and the native and JDBC queries that list rows (frontend platform/language/theme/category/module lookups, Site Settings, dropdowns, suggestions) check `deleted_at` too. Installer and CLI counts still see every row.
- **One command, `./htcms`**: the server commands moved from `./cms` into `./htcms` (`./htcms serve` (also `run`, `start`), `dev`, `stop`, `restart`, `status`, `build`, `test`, `assets`, `logs`); `cms:*` commands are unchanged and `./htcms help` lists both. `./cms` is removed: use `./htcms serve` for `./cms run`, the other names are the same.
- **Category Settings shows only the site's own categories**: the Available Pool listed every site's categories; like PHP it now lists the current site's only, and the page opens on the site picked in the admin (it used the first site when no `site_id` was given).
- **Records HashtagCMS can't run without can't be deleted**: the admin now refuses to delete site 1, user 1, language 1 and platform 1; a site's default language, platform, theme or category; a theme a category still uses; a hook a module placement or a theme still uses; and the core admin modules (Dashboard, Sites, CMS Modules, Authors, Roles, Roles Rights) with the menus that hold them. Each refusal says why; editing is not affected. Before, only the last record of a module (`minResults`) was kept. See "Records that can't be deleted" in docs/17-admin-permissions.md.
- **Site Props can't delete `site_installed`**: like PHP, `/admin/siteprop` now refuses to delete it ("This record is used by HashtagCMS itself and cannot be deleted."); before, only Site Settings refused. Editing it still works.
- **Deleting a site removes its staff links and gallery rows**: `site_user` and `galleries` had no foreign key to `sites`, so a deleted site left those rows behind. The `site_id` foreign keys with ON DELETE CASCADE are now in the V1 baseline (MySQL/MariaDB, PostgreSQL, SQLite). V1 changed, so a database installed before this change must be installed again (Flyway reports a checksum mismatch otherwise).
- **Site Settings lists every item on the left again**: admin-ui-kit 2.0.8 had started hiding items already attached to the site from the left (Available) list; 2.1.2 shows the whole list again, as before.
- **Site Cloner shows a background copy's progress**, as in PHP 3.1.4: the screen follows the clone job by itself (every 2 seconds) and shows one bar per step (done, running or waiting), then the results list; it used to answer only "Cloning has started in the background ... Status: <url>". The status answer (`site/clone/status/{job}`) adds `state`, `done_steps`, `total_steps` and `stages`, the same as PHP. Admin assets rebuilt on `@hashtagcms/admin-ui-kit` 2.1.2; default `htcms.admin.version` is now `101220261300`. Each step lists its own rows under its bar (what was copied, what already existed and was left, what failed, in red) with ok/failed counts (`stages[].results`, `ok`, `failed`); PHP keeps its step history (`steps`) in the status answer. Shown by `@hashtagcms/admin-ui-kit` 2.1.3.
- **A custom admin prefix works everywhere**: with `htcms.admin.prefix` set to anything but `/admin` (e.g. `/cms-admin`), 24 admin forms still posted to `/admin/...` (save buttons of city, page, blog, category, festival, site and others, plus the dashboard tiles), Author > Permission's back link and the too-large-upload redirect went to `/admin`, and Gallery > Sorting fell back to `/hashtag-cms/admin`. They all build the address from the prefix now; a test keeps templates from writing `/admin/` again. PHP's matching setting is now `HASHTAGCMS_ADMIN_BASE_PATH`.
- **SEO: one address per page**, as in PHP 3.1.4: the site's default language and platform are left out of every URL (`/example`); another language or platform keeps both (`/hi/web/example`). `/en/web/example`, `/web/example`, `/hi/example` and a trailing slash answer a 301 to the canonical address (`htcms.seo.redirect-default-prefix`). Pages print `<link rel="canonical">` and, with more than one language, hreflang + x-default links (`htcms.seo.hreflang`); a Meta Canonical set in the admin wins. load-data returns `meta.canonicalUrl` and `meta.alternates`. Site prop `canonical_base` fixes the base. `h.path()` and `h.languageUrl()` follow the rule. See docs/20.
- **Admin: `window.Laravel` removed**, as in PHP 3.1.4: admin assets rebuilt on `@hashtagcms/admin-ui-kit` 2.1.0, which reads the CSRF token and admin config only from `window.HashtagCms` (`csrfToken`, `adminConfig`); the admin layout no longer sets `window.Laravel`. A custom admin script should read `window.HashtagCms`.
- **Service modules showed nothing when the service worked**: Service, QueryService and UrlService modules handed the service's answer to the view as one string, so `data[0]['download_url']` failed and the module was left out of the page (on /example, all three). A JSON answer is now decoded into lists and maps, as PHP's `->json()` does, and load-data sends it as JSON; an answer that is not JSON stays text.
- **Caches expire and have a size limit**: the TTL settings (`htcms.api.cache.load-data-ttl`, `load-config-ttl`) were read but never applied, so nothing ever expired, in memory or in Redis, and the in-memory cache (Spring's `simple` map) had no size limit. Without Redis the cache is now Caffeine: each cache holds at most `htcms.cache.max-entries` (10000) entries and expires them after its TTL. Redis gets the same TTLs. Page and module data use `load-data-ttl`, site configs `load-config-ttl`, the api-mode frontend copies their own `config-cache-ttl` / `data-cache-ttl`, everything else the new `htcms.cache.ttl` (4h). Only the request parameters a UrlService module reads make their own page cache entry, so `?utm=...` or junk parameters can't fill the cache.
- **Module parameters work as in PHP** (Query, Service, UrlService, QueryService):
  - **Two sources, kept apart**: the page's context values (site_id, lang_id, platform_id, category_id and the category's URL pattern values such as link_rewrite) and the visitor's request parameters (query string or form). The bundled frontend passed no request parameters at all, so `/example?limit=10` never reached the UrlService module; in api mode the visitor's parameters were mixed into the context values, so `?link_rewrite=x` could stand in for a URL value.
  - **Query** (and the query of a QueryService): every `:name` the SQL uses is bound from the context values, listed in data_key_map or not, never from the visitor (PHP `findAndReplaceGlobalIds`).
  - **Service**: sends the URL's own query string plus service_params; the visitor's input is not used.
  - **UrlService**: the URL's query string, then service_params, then each data_key_map key from the visitor (`?limit=10` sets `limit=10`, filling `limit=:limit` or adding it); a key the visitor didn't send is left out, so the service uses its own default.
  - **QueryService**: query_as `param` sends the first row's columns as the service's arguments (Java filled only `:col` placeholders); service_params are not used, as in PHP.
  - GET sends the arguments in the query string; POST and PUT send all of them, the URL's own query included, as the JSON body (PHP `Http::post($url, $args)`). `:name` placeholders in the URL path are still filled (Java only).
  - The load-data cache key includes the request parameters (PHP hashes them the same way), and a module's cache key includes the page's URL pattern values and, for UrlService, the visitor's data_key_map values.
- **Pages now render like PHP's** (a page-by-page comparison of the two frontends):
  - **Story comment form**: a story whose page allows comments shows the "Post a Comment" form again (name, email, comment; signed-in visitors get their name and email filled in), with the saved message and the field errors after a post. The save endpoint was there, but the form was never shown.
  - **Read counts and Google Tag Manager**: every page calls `HashtagCms.Analytics.trackCmsPage` (skipped when the page sets `window.__disable_tracking__`), as in PHP, so page and category read counts go up again. It posts to the app's own `/analytics/publish` (works under a context path and in `api` mode), which now takes the SDK's JSON body and needs no CSRF token, like PHP's `kpi/v1/publish`. Set `htcms.frontend.google-tag-manager-key` (or env `GOOGLE_TAG_MANAGER_KEY`) to add the gtag script and page-view event.
  - **Scripts stack (PHP `@push`)**: a module can put `<script data-stack="scripts">` (or `<style>`/`<link data-stack="styles">`) in its view; it is moved to the end of the page, after the theme's scripts (styles go to the head). The Contact and Newsletter forms use it to start the SDK, so they send in the background and show their message in place again.
  - **Web SDK config**: the page sets `window.HashtagCms.configData.media` (`upload_path`, `http_path`), which the SDK's `HashtagCms.AppConfig` reads for media URLs (PHP set it under `window.Laravel`, where the SDK never looked; both editions now use `window.HashtagCms`). The CSRF token stays in the `csrf-token` meta tag, where the SDK reads it. The head is in PHP's order, and the page body is no longer wrapped in an extra `<div id="content">`.
  - **Form errors**: after a failed sign-in, sign-up or reset-link request, the error shows under its field and the form keeps what was typed (email, name, Remember me), as in PHP. The reset-link answer shows in the form's card.
  - **Language switcher keeps the page**: on `/blog/my-post` it links to `/hi/web/blog/my-post` (it went to `/hi/web/blog`). Same fix in PHP.
  - **Profile**: shows the "Verified User" account status, and the login link brings the visitor back to the profile.
  - **404 page**: same as PHP's: self-contained (no theme CSS), translated, the path with its leading `/`, and a "Go back" button.
  - **Smaller**: the blog list shows "Written By" only when the story has an author (it fell back to the user's name); a story with no date shows no date; the festival Lottie player takes any attribute and leaves out empty styles (new `h.lottiePlayer(...)`), as in PHP.
  - Page content can use the theme placeholders (`%{resource_path}%`, `%{css_path}%`, `%{js_path}%`, `%{img_path}%`). Blade code in content, which PHP runs, is not run in Java.
- **Right-to-left languages**: the page's `<html>` now carries `dir="rtl"` for a language marked RTL (and `dir="ltr"` otherwise), in the modern layout and the built-in document, as in PHP. Before, an Arabic or Hebrew page was laid out left to right.
- **Sitemap**: new `/sitemap.xml` (published, public categories and pages per language, `lastmod`, hreflang alternates; hidden, login-only, unpublished, expired and noindex ones left out) and API `sites/v1/sitemap`, which a frontend in `api` mode uses; same rules and JSON as PHP. `htcms.seo.sitemap`, `htcms.seo.sitemap-cache-ttl`.
- **The generator tag** `<meta name="generator" content="HashtagCMS (https://www.hashtagcms.org/)">` is printed on every page again, first in the head, as in PHP (load-data had it, but the frontend dropped it). Its content is now `HashtagCMS (https://www.hashtagcms.org/)` (was `#CMS (...)`), as in PHP 3.1.4; a frontend in `api` mode still recognises the old tag from an older API.
- **Languages, as in PHP**: a URL segment is a language only when the language is linked to the site (`/fr/...` on a site without French is a category path); a URL without a language uses the site's default language (it used `htcms.frontend.lang`); the site config's `langs` are the site's languages only, and its `defaultData.langId` is the site's.
- **The /example page matches PHP**: the Custom, Query, Service, QueryService, UrlService and ServiceLater example views now show what PHP's do (heading, description, the query or service URL, comments, picture grids, the service error box, Total Results with a "try" link, and the load-on-click response window) instead of raw data. A QueryService module now runs its query first, so its `queryData` is there when the service fails; a UrlService/Service key the visitor didn't pass (`?limit`) is left out of the call, as in PHP, instead of failing the module. The modern layout prints the page render time under the footer (`performance` layout variable, PHP `htcms_get_performance`). New template helpers `h.transHtml(key, fallback, {name: value})` and `h.prettyJson(value)`.
- **Edit pages no longer break for a record with no text in the current language** (Site, Category, Page/Blog, Country, Module property, Static module): the page stopped half-way with an error; now the language fields are just empty, as in PHP.
- **Site Settings > Categories shows category names again** (the list and the other site's list in the copier came without their language row).
- **Site Cloner runs as a background job**, as in PHP: `site/cloneSite` starts the `site-clone` job through `cloneSiteAsync` and answers that it started (job id and status link); with `htcms.jobs.driver=sync` it finishes in the request and shows the results as before.
- **Adding a language copies from the site's default language** (it used to copy from the first language), as in PHP.
- **Events and webhooks.** Every admin create, update, delete, publish, unpublish and sort fires `CmsDataChanged` (action, resource, id, data, changed `before` values, user, site) after the transaction commits. Listen with `@EventListener`, or set `htcms.events.webhooks[n].url/secret/resources/actions` to POST it as signed JSON (`X-HashtagCMS-Signature`) through the job queue, with retries. Same event and body as PHP. See docs/19.
- **`./cms dev`: hot reload for development.** Runs the app from the sources with the `dev` profile: templates and static files are read from `src/main/resources` (an edit shows on the next page load), and a changed Java class or resource is recompiled and DevTools restarts the app. The packaged jar has no DevTools; `./cms dev` no longer means the same as `./cms run`. The City form no longer shows a Zone field (a city's zone always comes from its country, as in PHP).

### Upgrade notes
- **Settings live in `config/application.properties`; `.env` is no longer read.** This is the standard Spring Boot
  way: every key has its default inside the jar, and your own values go in `config/application.properties` in the
  project folder (copy `config/application.properties.example`; git ignores the copy). Environment variables and
  command-line arguments still override it. `./cms` and `./htcms` no longer load `.env`; they point Java at the
  project's `config/` folder, so it is read from any folder. `.env.example` is replaced by
  `config/application.properties.example`. `cms:version-bump` and `cms:setup-standalone` now write
  `htcms.frontend.version`, `htcms.admin.version`, `htcms.frontend.data.mode`, `htcms.frontend.data.api-base-url` and
  `htcms.api.internal-key` into `config/application.properties`; their `--env-file` option is now `--config-file`.
  To upgrade, move each line of your `.env` into `config/application.properties` under its property name
  (`SPRING_DATASOURCE_URL` is `spring.datasource.url`, `SERVER_PORT` is `server.port`; the example file lists them).
- **`cms:install --admin-email` sets up the site too**, as in PHP: new `--site-name`, `--site-title`, `--site-domain`,
  `--site-context` and `--admin-name`. The domain defaults to `htcms.admin.app-url` / `APP_URL`, else
  `http://localhost:<server.port>`, and the context to a new UUID. Before, a console install kept the seed's
  `http://localhost:8081` domain and the same context on every install, so the site was not found on any other host.
  The seed's `site_installed` is now `0` until an installer sets up the site, as in PHP.
- **A plain Spring Boot app with only `hashtagcms-starter` starts.** The admin no longer needs
  `htcms.admin.pagination.prev-sign`, `next-sign` or `htcms.admin.prefix` to be set (defaults `<<`, `>>`, `/admin`);
  only the bundle's own properties files set them before.
- **The API has PHP's paths.** It now lives under `/api/hashtagcms` (PHP's default `route_prefix`) instead of `/api`,
  and answers only the paths PHP has: `health-check`, `public/user/v1/{register,login,password/forgot,password/reset}`,
  `public/configs/v1/site-configs`, `public/sites/v1/{load-data,load-data-mobile,blog/latests,blog/story}`,
  `public/service/v1/{load-module,load-hook}`, `public/common/v1/{comments,comment,contact,newsletter,subscribe,configure}`,
  `public/kpi/v1/publish`, `private/cache/v1/{keys,clear-*}` and `user/v1/{me,validate,profile,logout}`. The
  Java-only shortcuts (`/auth/login`, `/sites/load-data`, `/cache/keys`, `/analytics/publish` and the like) are gone,
  and `private/cache/v1/keys` is GET only, as in PHP. `htcms.api.route-prefix` (env `HTCMS_API_PREFIX`, default
  `api/hashtagcms`) is now the only prefix setting: `htcms.api.prefix` is no longer read. A frontend in `api` mode
  adds `/hashtagcms` to its `api-base-url`, for example `http://localhost:8082/hashtag-cms/api/hashtagcms`.
- **Cache clear routes are POST only.** `cache/clear-all`, `clear-key`, `clear-site-config` and `clear-load-data`
  no longer answer GET (a GET can be fired by an image tag or a link preview). Change any script that uses GET.
- **API errors have `message` and `status`.** The error body is now `{"message", "status", "errors": [...]}`, so it
  reads the same as PHP's; `errors` is unchanged. Not-found messages are PHP's short ones ("Site not found",
  "Lang not found", "Platform not found", "Category not found") and no longer repeat the request's values. An
  unexpected error answers "Internal server error." instead of its own message, which is logged.
- **Docker uses port 8082 and brings its own MySQL.** `docker-compose.yml` no longer needs Orbit's
  `orbit-network`: it starts the bundle with a MySQL container, on port 8082 under `/hashtag-cms`, the same as running
  the jar. If you ran it against Orbit, delete the `db` service and point `SPRING_DATASOURCE_URL` at Orbit's MySQL.
- **The install code is gone.** Remove `HTCMS_INSTALLER_CODE` / `htcms.installer.code` if you set them; the browser
  that opens `/install` first now owns the install (see Security). If several instances share one database, set
  `htcms.installer.claim-file` to a path they share.
- **The API answers with PHP's JSON names.** load-data: `metaData` is now `meta`, and `html.body.bodyContent` and
  `bodyFooter` are `content` and `footer`. site-configs: `lang` is `langs`, `platformData` `platforms`, `zone`
  `zones`, and the one `currency` is a `currencies` list. A client that reads the JSON itself changes those names;
  the contract DTOs read both, and their Java getters are unchanged (`ConfigData.getCurrency()` still gives the
  site's currency). `html.head.headerContent` and `html.body.footer` now start with the theme's own head and footer
  HTML, as in PHP, and the asset placeholders come filled in; see the API entry below.
- **New module `hashtagcms-support`, and helpers changed package.** The database-free helpers moved out of
  `hashtagcms-core` into `hashtagcms-support`, from `org.hashtagcms.core.*` to `org.hashtagcms.support.*`:
  `config.Constants`, `config.DataWhere`, `CacheConstant`, the `exceptions`, `httpclient`, `resilience4j`, `web` and
  `mail` packages, `util.ContextHelper`, `util.PlaceholderResolver`, `util.PublicFormRules`, and the shared security
  (`WebSecurityConfig`, `RateLimitFilter`, `CsrfProtectionMatcher`, the login handlers, `InternalKey`). Change your
  imports. Core depends on support, so your dependencies stay as they are. `hashtagcms-frontend` no longer depends on
  core: a frontend-only app has no JPA, JDBC driver or Flyway on its classpath. The database login is now registered
  by core's `DatabaseLoginConfig`, and the security reads the user through the new `CmsPrincipal` interface.
- **`api` mode needs a site.** A frontend in `api` mode finds its site only in `htcms.frontend.domains` and
  `htcms.frontend.site`, never by asking the database, so set at least one of them or startup stops with the fix. Set
  `htcms.api.internal-key` to the API's key, and use `https` for an API on another host.
- **The API answers 404 for an unknown site or category** (it was 400), as PHP does.
- **The database gateways are registered only in `database` mode.** A consumer app in `api` mode that injected
  `DatabaseContentGateway`, `DatabaseInteractionGateway` or `DatabaseUserGateway` gets the HTTP gateways instead.
- **`hashtagcms-contract` no longer pulls in `hashtagcms-core`.** It holds plain DTOs and the new gateway interfaces
  (`org.hashtagcms.api.gateway`). If your code used core classes only through the contract dependency, add
  `hashtagcms-core` to your own dependencies. `ConfigData` now holds `LangData`, `CurrencyData`, `ZoneData` and
  `CountryData` in place of the JPA `Lang`, `Currency`, `Zone` and `Country`.
- **All settings now use the `htcms.` prefix.** `cms.*` keys became `htcms.*`, `htcms.fe.*` became
  `htcms.frontend.*`, and unprefixed keys moved under a section (`cache.enabled` became `htcms.cache.enabled`,
  `pagination.*` became `htcms.admin.pagination.*`, and so on). HashtagCMS environment variables follow:
  `CMS_*` became `HTCMS_*`, `HTCMS_FE_*` became `HTCMS_FRONTEND_*`, and `CACHE_ENABLED` became `HTCMS_CACHE_ENABLED`.
  The frontend's internal key is now the same `htcms.api.internal-key` (`HTCMS_API_INTERNAL_KEY`) that the API checks.
  The API prefix is read only from `htcms.api.route-prefix`. The old names are not read any
  more. See `docs/16-property-names.md` for the full table. Rename the keys in your `.env` and
  `config/application.properties`.
- **Frontend data mode is `database` or `api`.** `htcms.frontend.data.mode` defaults to `database`; `local` and
  `remote` still work and mean the same. In `api` mode `htcms.frontend.data.api-base-url` must be set, and it now
  includes the API prefix (for example `https://admin.example.com/hashtag-cms/api/hashtagcms`); it has no default. A wrong mode
  value or a missing URL stops startup with the fix. `cms:setup-standalone` writes `api`.
- **Themes come from the themes table only.** `htcms.fe.theme` and `htcms.fe.theme_assets` are removed. Each page uses
  its category's theme, and templates and assets are read from `views/fe/<directory>/` and `assets/fe/<directory>/`.
  A theme with no directory set is reported on the page instead of falling back to `modern`. The only setting left is
  `htcms.frontend.theme-assets-base` (default `assets/fe`).
- **Redis is optional and off by default.** The cache is in memory unless `REDIS_ENABLED=true`
  (`htcms.redis.enabled`). Set it if you used Redis before.
- **Rate limits** are set only through `htcms.security.rate-limit.*`. The unused `htcms.api.throttle.*` settings are removed.
- **Logging** defaults to INFO instead of DEBUG. Set `LOG_LEVEL_HASHTAG_CMS=DEBUG` for more detail.
- **New `V2` migration** (`V2__background_jobs.sql`, MySQL and PostgreSQL) adds the `scheduled_tasks` and
  `background_jobs` tables. Existing installs get them on startup.
- **Existing sites** keep their theme head and footer content. To use the new asset version, edit the theme in the
  admin and add `?v=%{version}%` to the CSS and JS links (new installs get it from the seed).

- **Download needs the `download` permission** (it needed `read`). The new `V3__download_permission` migration adds
  `download` and gives it to every role that has `read`, so nobody loses it. Untick it in Roles rights to stop a role
  from downloading. A read-only grant still allows it (`htcms.admin.permissions.read-only-actions`, default
  `read,download`).

### Installing into your own app (2026-12-08)
- **The CMS migrations have their own place and history.** They moved from `classpath:db/migration/<database>` to
  `classpath:db/hashtagcms/<database>` and are recorded in `htcms_schema_history` instead of `flyway_schema_history`.
  Before, HashtagCMS pointed Spring Boot's Flyway at its own scripts, so a host app's own `db/migration` scripts
  silently stopped running and both shared one history table. A database installed earlier is picked up
  automatically at the last CMS version in `flyway_schema_history`. `cms:install` now also works on a database that
  already has the host's tables (it stopped with "no such table" before).
- **`htcms.db.migrate=true`** (env `HTCMS_DB_MIGRATE`) applies new CMS migrations at startup. It replaces
  `spring.flyway.enabled` for the CMS tables; `SPRING_FLYWAY_*` now only concerns your app's own migrations.
  When an app has no Flyway scripts of its own, `spring.flyway.enabled` defaults to `false`.
- **`cms:install` without the bundle:** any app built on the modules runs it from its own jar,
  `java -jar my-app.jar cms:install --admin-email ... --admin-password ...`, with the same options.
- **The admin has its own sign-in page**, `<htcms.admin.prefix>/login`, with forgot and reset password, remember-me,
  logout (`<prefix>/logout`) and the same rate limits and neutral answers as the website. Staff only: a visitor
  account is refused. An admin-only server needed a hand-made `/login` page before. The website's `/login` stays,
  and in the bundle staff can still sign in there.
- **The admin stays secured when the host app has its own `SecurityFilterChain`.** Before, HashtagCMS's whole
  security setup stepped aside and `/admin/dashboard` opened to anyone. The admin now has its own chain for
  `<prefix>/**`; a host replaces it with a bean named `htcmsAdminSecurityFilterChain`.
- **Finding the site by domain, as PHP does.** A site's own domain now wins over `htcms.frontend.domains` (it was the
  other way round), then the same domain ignoring the port and a leading `www.`, then `htcms.frontend.domains` (also
  ignoring port and `www.`), then `htcms.frontend.site`. When the install has only one site, an unknown host gets that
  site, with a warning in the log. With several sites and no match, the website answers 404 "No site matches this
  domain (host)" instead of an empty 404.
- **`htcms.admin.url`** (env `HTCMS_ADMIN_URL`): on a website without the admin module, staff who sign in go there, and
  the website's admin links point there. Without it they go to the home page (before: to an `/admin/dashboard` that
  server doesn't have).
- With `REDIS_ENABLED=true`, cached rows with a composite id (site, category, page and other language rows) could not
  be read back from Redis. They now round-trip.

### Festivals, checked against PHP (2026-12-08)
- The Festivals list shows the background image as a picture, as PHP does, instead of its file path.
- A new festival gets speed 1 (the form has no speed field, so it was saved empty and the API answered `speed: null`;
  PHP answers 1). An empty body class or extra is saved as null, as PHP does.
- The site config API gives a festival's `startDate` and `endDate` as `2026-12-08 00:00:00`, as PHP does, instead of
  an ISO timestamp.

### Redis outage and CI (2026-12-08)
- With `REDIS_ENABLED=true` and Redis down, every page answered 502. A cache that fails is now a cache miss (pages
  come from the database, one warning a minute), startup logs a clear error naming the Redis host and port, Redis
  calls time out after 2 seconds instead of Lettuce's 10 s connect / 60 s command defaults, and the Redis job queue
  warns once a minute instead of every poll. Redis stays off by default.
- With `REDIS_ENABLED=true`, cached rows with a date column (`java.sql.Timestamp`) could not be read back, so the
  second load of a page answered 500. They now round-trip.
- GitHub Actions: tests (with Redis), an install check on MySQL, MariaDB, PostgreSQL and SQLite, SpotBugs, Semgrep,
  dependency review and Dependabot.

### Audit v7 (2026-12-08)

- **Who manages whom**: one rule for people and roles, in the new `StaffRules` (same as PHP): you can only manage people and roles ranked below you (super admin, then admin, then staff, then visitors). An admin can no longer give an admin role, edit or delete an admin or super admin, delete or edit an admin role, or change their own roles, sites, user type or module permissions; nobody can delete their own account; the super admin roles cannot be deleted or renamed. Modules can refuse a delete through `BaseController.deleteDenied(id)`. See docs/17 "Who can manage whom".
- **Super admin edits their own account**: a super admin can now change their own roles, sites, user type and module permissions. Only the last super admin is stopped from removing their own super admin role or Staff type, so nobody gets locked out.
- **Security**: Page Manager "remove modules" no longer builds SQL from request keys (column allowlist, numbers only, site checked); Page Manager and Gallery check site access; `{{env.*}}` placeholders never print secret-looking variables (`htcms.placeholders.allowed-prefixes`); service modules cannot call cloud metadata or link-local addresses, redirects included (`htcms.security.service-urls.*`); form errors are escaped.
- **Comments API**: a non-numeric `page_id` or `parent_id` answers 400 with the field error, as PHP does (was 422).
- **Fixes**: soft-deleted sites, hooks, currencies, modules, categories and languages no longer show up in lookups and the site cloner; admin saves clear the site caches; HTTP pool 50 total, 20 per route; cache keys no longer collide; countries list works on SQLite; `UniqueRule` binds typed values and takes Laravel's extra where pairs; bad ids answer 400 instead of 500; Site Settings "Remove selected" runs in one transaction; a `{year}/{slug}` pattern keeps each value in its own parameter; `cms:install` without `--admin-email` creates no admin and says to finish in the browser; `cms:version` shows the real version; the release attaches a `.sha256` for the jar; Redis tests skip when no Redis answers.

### QA pass (2026-12-07)
- **SQLite**: new categories, pages, blogs, static modules and module props could not be edited, because their `*_langs` dates were saved as `java.util.Date` text. Dates are saved as timestamps.
- **Languages**: deleting a language removes its rows from every `*_langs` table and `lang_site` (hard delete, in one transaction). A site's default language cannot be deleted.
- **Category > Settings** listed nothing (JS error); fixed.
- **Site settings remove** follows PHP: accepts `site_id` or `siteId`, 422 for bad input, only the site's own rows, keeps the default category and theme and system props, and says what it kept.
- **Admin forms**: validation errors stay on the form with a message, the bad fields marked and the input kept, instead of an error page.
- **Frontend**: the contact and newsletter forms show their confirmation; the password reset page uses the theme (`htcms.frontend.themed-password-page`, default true). Login errors no longer echo text from the URL.
- **API**: JSON 405/404 for a wrong method or unknown path under the prefix; `load-module` and `load-hook` implemented; register returns the user resource; a comment needs `category_id`; `site-configs` without a site answers 400.
- **Admin**: the footer shows the version from the build; dashboard tiles follow read rights; page and blog need content; CSV columns keep the entity's order; the permission create route is gone (PHP has no form). Admin assets rebuilt on `@hashtagcms/admin-ui-kit` 2.0.8; default `BE_RESOURCE_VERSION` is `071220261230`.

### QA pass, round 2 (2026-12-07)
- **Frontend / Profile**: `/profile` showed a heading and no form. It now has the PHP form (name, father's and mother's name, mobile, date of birth, gender) and saves it.
- **Frontend / Header**: a signed-in visitor sees the same three icons as the PHP theme (dashboard for staff, profile, sign out).
- **Admin / Validation messages** name the field as a person reads it, in Laravel's wording: "The page content field is required." instead of "lang_page_content is required."
- **Admin / A signed-in visitor at `/admin`** gets 403 "You don't have permission to access this module." instead of a silent redirect home. A staff user with no module grant is told to ask an administrator to grant modules.
- **Admin / CSV**: no byte order mark, dates as `2026-09-05 10:17:25`, rows by id, and columns in the table's own order (`id, zone_id, currency_id, iso_code, ...`), as in PHP.
- **Admin / Site list**: `site/getSitesForUsers` and `getAllSite` answer the table's snake_case columns, as PHP does and as admin-ui-kit reads them.
- **Admin / Menu modules**: `/create` and `/edit` on Settings, Layout, Localization and Pages Manager go to the module (they answered 404).
- **Admin / Author form**: roles and sites are multi-selects, as in PHP. The role form lists permission keys (`read`, `edit`, ...), as in PHP.
- **API**: `load-data` reports one missing parameter at a time, in a fixed order, with PHP's words ("Lang is missing"). An unauthenticated call answers "Unauthenticated." with the full stop.
- **Admin assets** rebuilt on `@hashtagcms/admin-ui-kit` 2.0.9; `htcms.admin.version` default is `071220261430`.

### Setup and first run (2026-12-08)
- **`./htcms` reads `.env`**, as `./cms` does, so `cms:install` and the other commands use the database in `.env`. `.env` is now git-ignored.
- **`./htcms` commands start again.** Since the 2026-12-07 QA pass every command-line run failed at startup (the API fallback controller needs the web server); it is now only created in a web run.
- **A site that is not installed** answers 503 "Site is not installed" with a link to `/install` on every page, as PHP does, instead of 502 "Page temporarily unavailable". The startup log gives the full install URL with the context path.
- **`.env.example`** has `HTCMS_API_PREFIX=api/hashtagcms` (it said `/api`, which broke every documented API URL), `HTCMS_MEDIA_PATH`, and no `PROP_ENV`. The default database name is `hashtagcms` everywhere (it was `test_htcms` in `application.properties` and `.env.example`).
- **`./cms build`** uses the prebuilt assets when the npm packages are not installed (it failed on a fresh clone). `./cms run` waits for any answer from the server, and the URLs it prints follow `HTCMS_ADMIN_PREFIX`, `HTCMS_API_PREFIX` and a context path of `/` (no more `//admin`).
- **Docker**: uploads are kept in the `hashtagcms-uploads` volume, and the app has a health check. A `cms:install` run with `docker compose exec` needs no restart: module headers load on the first request after install.
- **Frontend / dynamic categories**: `/blog` no longer passes `blog` as the post's `link_rewrite`, and more URL segments than the pattern's required parameters answer 404, as PHP's `RouteResolver` does.
- **Admin / Page and Blog forms** list only the active site's categories that have a link rewrite pattern, as PHP's `parentOnlyDynamic` does (they listed every category).
- **Installers** create the `site_installed` row when it is missing, as PHP does (an UPDATE alone changed nothing).
- **Admin**: a non-numeric language in Content Copier answers 400 and a non-numeric id in Delete Category 422, instead of 500.
- **Docs**: `docs/14` describes the real `cms:upgrade`; the consumer-app example README says it uses the repository's parent POM.
- **Docker** (review v6): the app runs as a non-root `hashtagcms` user, a `.dockerignore` keeps `.git`, `target`, `node_modules` and `.env` out of the build, and Compose connects as a `hashtagcms` database user with `DB_PASSWORD` / `DB_ROOT_PASSWORD` (an existing `hashtagcms-db` volume from before keeps its old root-only login: recreate it). The health check uses `/health`, which also answers before install.
- **Module headers** are read again after the browser installer changes the site's context, and until the database has sites.
- **Rate limiting** drops finished windows once it tracks more than 10,000 clients, so many source addresses cannot grow memory without bound.
- **Admin / upload too large**: goes back to the form only when the Referer is this site.
- **Dynamic categories**: a pattern with required and optional parts (`{year}/{slug?}`) accepts all its parts; only more segments than the pattern has answer 404.
- **Blog form**: the default category is the active site's `blog` category.
- **Release workflow** runs the tests before deploying to Maven Central.
- **`spring.jpa.open-in-view` is off** in the bundle (env `SPRING_JPA_OPEN_IN_VIEW`): a request returns its database connection as soon as the controller is done instead of holding it while the page is drawn. Every admin, frontend and API page and every admin save gave the same result with it on and off.

### PHP strengths brought over (2026-12-08)
- **ETag on the API**: every successful GET/HEAD answer under the API prefix carries an `ETag`, and a request whose `If-None-Match` matches gets `304 Not Modified` with no body, so the frontend in api mode, apps and CDNs download a page's data only when it changed. Admin and frontend pages are untouched. Switch: `htcms.api.etag.enabled` (env `HTCMS_API_ETAG`, default on). PHP has the same middleware but does not apply it to its routes yet.
- **Job queue is configurable** (PHP `QUEUE_CONNECTION`): `htcms.jobs.driver` (env `HTCMS_JOBS_DRIVER`) is `database` (default, as before, no extra server), `redis` (the CMS's Redis, needs `REDIS_ENABLED=true`), `sqs` (Amazon SQS or an SQS-compatible queue, `HTCMS_JOBS_SQS_QUEUE_URL` with the usual `AWS_*` keys, no AWS SDK needed) or `sync` (runs at once, for development). Status, progress, retries and resume stay in `background_jobs` with every driver, and a job whose server dies is picked up again. `htcms.jobs.consume=false` makes a server only queue jobs.
- **`cms:controller`, `cms:model` and `cms:validator` read the table**, as PHP's do. The controller gets its listing columns (`lang.name`, `zone.name`), relations, dropdowns, save code with PHP's rules and an `addedit.html` form with a field per column (dropdown, checkbox, date, textarea, colour, enum); the model gets an entity (plus the `_langs` entity) and a wrapper with `belongsTo` relations; the validator gets the rules. `--table` picks the table. `cms:validation` prints the rules too. Before, they wrote the same name-only template for any table.
- **New `date` validation rule** (Laravel's), used by the generated rules for timestamp columns.

### Concurrency (2026-12-08)
- **Virtual threads are on by default** (Java 21): requests, `@Async` work and page modules each run on a virtual thread. `spring.threads.virtual.enabled` (env `SPRING_THREADS_VIRTUAL_ENABLED`, default true; set by HashtagCMS for starter apps too). Page modules still load in parallel as before, now on virtual threads; `htcms.executor.threads` (default 8) is how many run at once across the server, so a burst cannot drain the database pool. `htcms.executor.virtual=false` goes back to a fixed pool.
- **Site and language reach every parallel task**: a task now sees the same request, session (`admin_site_id`, `lang_id`), locale and signed-in user as the code that started it. Before, module tasks saw no request at all and fell back to site 1 / language 1. New `ContextPropagation` and `ParallelTasks` helpers in `hashtagcms-support`; tested with many sites and languages at once.
- **The frontend fetches the site config alongside load-data** instead of after it.
- **Password reset e-mails are sent after the response** on a virtual thread, so a slow mail server no longer holds the request, and a real account and an unknown e-mail answer in the same time. `htcms.mail.async` (env `HTCMS_MAIL_ASYNC`, default true).
- **Cache warm-up at startup, off by default**: `htcms.cache.warmup.enabled=true` (env `HTCMS_CACHE_WARMUP_ENABLED`) loads the site config and the home page for every site, language and platform in the background once the app is ready; `htcms.cache.warmup.parallel-tasks` (default 4).
- **Site clone and `cms:exportdata` work on several tables at once**: the six pivot tables, then modules, static modules, themes and site properties, then categories and module properties (they need the themes and modules first). Never on SQLite, which takes one writer at a time. `htcms.data.parallel` (env `HTCMS_DATA_PARALLEL`, default true), `htcms.data.parallel-tasks` (default 4). Results are the same as one after the other (checked on PostgreSQL 16 and SQLite).

### Database
- **Seed matches PHP's.** Removed test leftovers from the seed: country 245 "ZY" (Testland) and its name, zone 9
  "Asia-East", and the site's link to country 244. Germany (country 1) needs a zip code and shows the tax label,
  categories start with a read count of 0, and the Sites admin menu entry has position 9, as in PHP. Only a new
  install is affected.
- **SQLite is supported**, for a demo, local work or a small site with no database server. Set
  `SPRING_DATASOURCE_URL=jdbc:sqlite:./hashtagcms.db`; `cms:install`, the web installer, `cms:language-install`, the
  admin and the background jobs work as on MySQL. The driver ships in `hashtagcms-core`, the schema is in the new
  `db/migration/sqlite` folder, and `SqliteDataSource` sets SQLite up (dates as text, foreign keys on, write-ahead
  logging, a 30-second wait for the write lock, and `NOW()`). SQLite allows one writer at a time, so run one server
  on it. See `docs/09-running-without-a-database.md`.
- `cms:module` writes a SQLite migration next to the MySQL and PostgreSQL ones.
- Checked on MariaDB 11.4: a fresh install, the site, languages and the admin work as on MySQL.

### Security
- **Public forms keep plain text.** The contact form cleaned only the comment of script blocks; the name, e-mail and
  phone went into the admin contacts list, which shows cells as HTML, so a visitor could cover the admin page with a
  link. Contact and comment values are now stored as plain text (`PublicFormRules.plainText()`), in the API and in the
  frontend forms, as in PHP 3.1.3. New `PublicFormRulesTest`.
- **Raw brackets in a query string** (`?category[]=a`) reach the API instead of Tomcat's HTML 400
  (`server.tomcat.relaxed-query-chars=[,]` in the bundle).
- **Cache API: a bearer token and an admin role.** `/api/hashtagcms/private/cache/**` accepted any signed-in admin session cookie and
  any Staff user. It now needs a Sanctum-style bearer token (401 "Unauthenticated." without one) for a Staff user with
  the admin, super-admin or super-duper-admin role (else 403 "Forbidden. Admin access required."), as in PHP. A valid
  bearer token now always decides who the API caller is, even when the request also carries a session.
  New `ApiBearerAuthentication`. A missing site answers `{"message":"Valid site context is required","status":400}`.
- **`?cacheDown=true` is for staff.** Anyone could add `?cacheDown=true` to a page URL to skip the cache and refresh
  it, and so load the database or the API at will. It now works only for a signed-in staff user, and PHP's
  `?clear_cache` / `?clearCache` do the same. PHP 3.1.3 limits `?clear_cache` the same way.
- **Site admins stay on their own sites.** The site settings screen and its calls (`site/settings`,
  `saveSettings`, `removeSettings`, `copySettings`, `getBySite`) and the category `insertCategory` and
  `deleteCategory` calls now refuse a site the user has no access to (403 "You do not have access to this site.");
  `site/getAllSite` lists only the user's sites. A super-admin still has every site. PHP 3.1.3 makes the same change.
- **Rate limits as in PHP.** `htcms.security.rate-limit.password-reset` is now `5,1` (was `3,1`) and
  `htcms.security.rate-limit.cache` is `60,1` (was `30,1`), PHP's `throttle_password` and `throttle_admin`.
- **Admin permissions follow PHP's policy:** every admin check goes through `PermissionService` in PHP's order
  (`Viewer::checkPolicy` and `BaseCmsPolicy`). Delete now needs the `delete` right and publish the `publish` right.
  Both used to check `edit`, so an Approver (read, approve, publish) couldn't publish. Read needs the `read` right.
  A read-only grant allows read only. Admins are found by role name (`super-admin`, `super-duper-admin`, `admin`)
  as well as role id 1 or 2. Delete and publish ask the policy again with the record loaded, so contributor
  ownership and module policies see it. The PHP edition works the same way (3.1.3).
- **Module policies:** new `ModulePolicy` interface. A Spring bean for a module (`module()` is its controller name)
  decides that module's checks instead of the standard rules, and `check.standard()` gives the standard answer.
  It is the Java form of PHP's `CustomModulePolicy.php.example`. Admins pass before it is asked.
- **CMS log can't be deleted from:** a module that declares no actions (`actionFields()` with nothing, like the CMS
  log) now offers none, as in PHP. An empty list used to offer every action, so log rows could be deleted by URL.
- **Internal key:** the API believes `X-Forwarded-For` only from a caller with `htcms.api.internal-key`, so rate limits
  count the visitors of a frontend in `api` mode instead of the frontend server, and a forged header from anyone
  else is ignored. The key is compared in constant time.
- **New rate limits:** posting a comment (`htcms.security.rate-limit.comment`, 5 a minute) and the API's
  `password/forgot` (counted as `password-reset`).
- **Admins need a site:** a staff user who is not a super admin and has no granted site (`site_user`) now gets 403
  "User does not have access to any sites." in the admin, as in PHP's `BeMiddleware`. Before, such a user could see and
  manage every site. The site switcher lists only granted sites. If the admin's current site isn't granted, it moves to
  the first granted site. Signing out still works. **Upgrade note:** before upgrading, grant every non-super-admin staff
  user their sites (Authors, then edit the user), or they will be locked out.
- **Cache clear API:** the site value (`?site=` / `x-site`) must be letters, digits, `.`, `_` or `-`, as in PHP. A `*`
  could widen the Redis key pattern to every site; such values now get 400.
- **Public forms (API and frontend):** contact and newsletter follow PHP's rules: name, email and comment required,
  a valid email, name and email at most 255 characters, phone at most 16. Script blocks are removed from contact and
  blog comments. Invalid input gets 400 from the API and 422 from the frontend forms (PHP's error format). The frontend
  newsletter no longer saves the same email twice for a site.
- **API site:** contact and subscribe without a known `site_id` / `site` / `x-site` now get 400 instead of being filed
  under the default or first site.
- **Analytics publish:** a non-integer `categoryId` or `pageId` gets 422 instead of being ignored with 200.
- **Admin edit forms:** opening create, add, edit, copy site or author permissions needs edit rights, as in PHP, so a
  read-only grant can no longer open them.
- **npm dependencies:** `npm audit` is clean in `hashtagcms-admin` and `hashtagcms-frontend` (axios 1.22.0, vue 3.5.47,
  postcss 8.5.34, @babel/core 7.29.17, plus `npm audit fix`). The bundled assets are rebuilt.
- **Admin access:** a controller that is not listed in `cms_modules` now returns 403 for non-admins (it was allowed).
  Only `ajax` and `dashboard` stay open, as in PHP.
- **Delete and publish** run only when the module offers them. Delete no longer accepts GET. Publish accepts POST, and
  GET only with the CSRF token.
- **Contributors** can only change records they own (`insert_by` / `user_id`), as in PHP.
- **Category settings:** `CategoryController.updateThemeAndEtc` wrote column names from the request into SQL and took
  the site from the request. It now accepts only known `category_site` columns and always uses the admin's current site.
- **Custom modules:** a module's `data_handler` (`beanName@method` or a class name) runs only on beans that implement
  `CustomModuleHandler`. Any other class is refused.
- **Login redirect:** after sign-in, `?redirect=` is followed only when it is a path on this site and is not the login
  page (`SafeRedirects.isLoginPage`). Ported from PHP 3.1.2.
- **Rate limits** now also cover subscribe and configure (newsletter limit), profile updates (new `profile` limit,
  5 per minute, as in PHP), and cache actions.
- **Bearer tokens** use the configured API prefix instead of assuming `/api`.
- **Web installer: the first browser owns it.** The install code is gone (`htcms.installer.code` and
  `HTCMS_INSTALLER_CODE` are no longer read, and the log no longer prints a code). The browser that opens `/install`
  first gets a claim cookie (`htcms_install_claim`, HttpOnly, SameSite Strict; only its hash is kept, in a file in the
  temp folder or `htcms.installer.claim-file`), and every installer step needs it. Anyone who opens `/install` later
  sees "Installation in progress" (423) and gets 403 on the steps, even if they would fill in the form first. A claim
  idle for `htcms.installer.claim-minutes` (30) lapses; the new `./htcms cms:install-unlock` frees it at once; a
  finished install releases it. Same as PHP 3.1.3.
- **Password reset no longer reveals who has an account.** The "forgot password" form always answers "If that e-mail
  address is registered, we have e-mailed a password reset link.", and the reset form answers an unknown e-mail like
  a bad token. The API's `password/forgot` gives a stranger the same 200 for a registered and an unknown e-mail, and
  `password/reset` says `INVALID_TOKEN` for both; only a caller with the internal key is told `INVALID_USER` (422).
  Same as PHP 3.1.3.
- **CSV download** leaves out hidden fields such as password hashes, and makes cells that a spreadsheet would read as
  formulas safe.
- **`sanitize()`** matches PHP: it removes script blocks and keeps normal text.

### Frontend
- **Sign-in through the API in `api` mode.** The login form and the sign-in after registering call the API's
  `user/v1/login`. The visitor's API token stays in the session and is sent with the profile, load-data and comments,
  so members-only pages and the profile work. Logout ends the token. In a bundle running in `api` mode the signed-in
  user is still the local user, so the admin works. Remember-me is off in `api` mode, as in PHP. New
  `UserGateway.login` and `logout`.
- **`api` mode works end to end.** New HTTP gateways send content, forms, comments, page views, registration and
  password reset to the API, so a frontend in `api` mode gives the same pages and stored rows as `database` mode.
  - Languages and platforms in the URL are checked against the site config.
  - The frontend keeps its own copy of site configs (`htcms.frontend.data.config-cache-ttl`, 60 minutes) and page data
    (`htcms.frontend.data.data-cache-ttl`, 30 minutes). Signed-in visitors and form posts skip it. `?cacheDown=true`
    refreshes one page, and `POST /cms/cache/clear` with the internal key clears the whole copy.
  - Page views are sent in the background.
  - A page or category the API doesn't know shows the theme's 404 page (it was a 502).
  - Startup warns when no internal key is set, or when `api-base-url` is plain `http` to a host other than localhost.
  - **Works with the PHP API too.** An empty object sent as `[]` is read as none, and the API's filled-in theme asset
    paths go back to placeholders (`PageHtml`: the default favicon's folder, `htcms.frontend.data.api-asset-path`,
    default `/assets/hashtagcms/fe`, or the frontend's own) so the frontend serves its own assets and the theme's
    HTML once. Checked with the same browser flow against both APIs.
- **Forms and the blog use the request's site**, from `htcms.frontend.domains`, before falling back to
  `htcms.frontend.site`.
- **The frontend reads and writes through gateways.** Controllers no longer use repositories or SQL: content (sites,
  language and platform checks, blog lists) goes through `ContentGateway`, forms, comments and page views through
  `InteractionGateway`, and registration, the profile and password reset through `UserGateway`. In a bundle the API
  module's database implementations are used, and pages, forms and stored rows are the same as before. A consumer
  app can replace any gateway with its own bean.
- **Blog home** lists posts with the same query as the API's `blog/latests` (PHP `Page::getLatestBlog`), so the blog
  category plus `htcms.frontend.more-categories-on-blog-listing` are listed in both. Deleted comments are no longer
  counted in `commentsCount`, as in PHP, and posts with the same date are ordered newest id first.
- **`/blog/latest`, `/blog/stories` and `/blog/story/...`** return PHP's `PageResource` keys (`linkRewrite`,
  `categoryLinkRewrite`, `createdAt`, `commentsCount` and so on), as the API does, instead of the raw columns. Their
  `lang` parameter is an ISO code (default `htcms.frontend.lang`) instead of a language id.
- **The bundle honours `api` mode:** with the API and frontend in one app, `htcms.frontend.data.mode=api` (or
  `remote`) used to be ignored, because two data providers competed and the in-process one could win. Each provider
  is now guarded by its mode, so exactly one is registered. A frontend-only jar left in `database` mode fails at
  startup and says to set `api` mode.
- **Template helpers from PHP** on `h`: `h.getFormattedDate(date)` ("2 days ago", PHP `getFormattedDate`),
  `h.languageUrl(iso[, path])` (`htcms_get_language_url`), `h.siteProps()` (`htcms_get_site_props`),
  `h.configData(key)` (`htcms_get_config_data`: `langs`, `platforms`, `categories`, ...), `h.sharedData(alias)`
  (`htcms_get_shared_data`, for modules marked "shared") and `h.resource(path)` (`htcms_get_resource`).
- **Theme assets from a CDN:** `htcms.frontend.assets-base-url` (env `ASSET_URL`, PHP `assets_path.base_url`) serves theme
  CSS, JS and images from another address, and `htcms.frontend.assets-base-url-by-domain` (`host=url,...`) sets one per
  domain. Blank (the default) keeps serving them from the app.
- **Modern theme:** the header has PHP's language switcher when the site has more than one language, the layout sets
  `_siteProps_` for scripts, and blog dates read "2 days ago" as in PHP.
- `ModuleData` (load-data API) carries the module's `shared` flag.
- **Sign-in matches PHP.** Registration needs a 6-character password (was 8), as in PHP. After a password reset the
  user is signed in and sent to the home page with "Your password has been reset!" in the message banner (was: sent to
  the login page). AJAX / JSON logins get `{"message":"Login successful","redirect":...}`, or 422 with
  `{"message", "errors": {"email": [...]}}`; a JSON logout gets 204. Browser forms still redirect. Social login is not
  ported.
- **Contact, newsletter and comment forms answer like PHP.** AJAX or JSON requests get JSON: `{success, message,
  status}` for contact and newsletter (422 with field errors when invalid), and `{success, message, data, count}` for
  comments (400 with `errors` when invalid). Plain form posts go back to the page with `success`, `errors`, `old` or
  `results` flashed. The `isSaved` key is gone. Comments now check name, email and comment, and record the signed-in
  user. A repeat newsletter sign-up gets the same thank-you as a new one, so the form does not reveal who is subscribed.
- **`common/test`** redirects home and shows `?message=` in the page's message banner (`?error=1` for the error style),
  as in PHP. Flash attributes from any redirect now reach the page and its module templates.
- **Members-only pages** are decided only by the page's main (SEO) module. A members-only post in a list module no
  longer locks a public page. The login page no longer sends a guest to itself. Ported from PHP 3.1.2.
- **Asset versions:** new `htcms.frontend.version` (`FE_RESOURCE_VERSION`). Theme content can use `%{version}%`,
  `%{resource_path}%` and `%{image_path}%` (`%{img_path}%` still works). With no version, `?v=%{version}%` is dropped.
  `h.css()`, `h.js()`, `h.image()`, `h.asset()` and `h.img()` add `?v=<version>`.
- **Theme CSS and JS** from the theme's head and footer content are now added to every page (pages were unstyled).
- **Blog:** every post showed the first post opened (cache key now includes the post address). `/blog` lists the latest
  posts instead of "Content not found". A post's heading shows its own title.
- **Maintenance mode:** a site flagged in the admin returns 503 with `Retry-After: 3600`, and the admin stays reachable.
  The message is `htcms.frontend.maintenance-html`.
- **404 page** is styled and uses the site's theme.
- Footer social icons display again.
- **Category with no modules:** the page renders empty with 200, as in PHP, instead of failing. An unknown page is
  still 404.
- **Festivals:** festivals that are published and showing today now reach the page, as in PHP. The first one's body
  class goes before the theme's and its image becomes the page background. Each festival with a lottie file gets its
  own player with its settings (autoplay, loop, controls, hover, mode, speed, direction, size and position). Site config
  (`public/configs/v1/site-configs`) returns them under `festivals`.
- **Modules in the theme skeleton** (`%{cms.module.<alias>}%`) are rendered. They were loaded but the placeholder was
  left on the page.
- **Modules inside module views:** a `%{cms.module.<alias>}%` printed by a module's view is replaced with that module,
  as in PHP. Custom `LoadDataProvider`s can support it with the new `loadModules` method; without it the placeholder
  renders empty.
- **Flash message box:** every page starts with `<div id='__hashtagcms__'>`, holding the
  `__hashtagcms_message__` / `__hashtagcms_message_error__` flash message with a close button (classes under
  `htcms.frontend.redirect-with-message-design.*`, PHP's defaults).
- **Routing, as in PHP:**
  - Known `x-lang` and `x-platform` request headers pick the page's language and platform.
  - `htcms.frontend.domains` (`HTCMS_FRONTEND_DOMAINS`, `host=context,...`) fixes the site for a host, checked before the
    sites' domains (PHP `hashtagcms.domains`).
  - CMS pages answer POST and DELETE as well as GET (with the CSRF token, as before for forms).
  - **Page controllers:** an application bean implementing `CmsPageController` handles the pages of a category whose
    Controller Name matches it, or whose first URL segment does (`/my-shop/...` goes to `myShopController`), like
    PHP's per-category controllers. It can return its own response or render the CMS page with extra data through
    `HomeController.renderCategory`.
  - `htcms.frontend.more-categories-on-blog-listing` adds those categories' posts to the blog home (PHP
    `more_categories_on_blog_listing`).
- **JSON query modules:** with `htcms.admin.json-query-in-query-module=true` (`HTCMS_JSON_QUERY_IN_QUERY_MODULE`), a
  query module's query can be JSON (`from`, `select`, `where`, `orderBy`, `limit`, `offset`), as PHP SmartQuery.
  Values such as `:site_id` are bound, never put in the SQL, and only plain table and column names and the usual
  operators are accepted.
- **Files in S3, MinIO or GCS work end to end:** uploads to S3 failed with "restricted header name: Host" (the JDK
  HTTP client refuses that header); they now go through. Every media link, on the frontend and in the admin previews,
  is built from one media path, as PHP `media_path`: set `HTCMS_MEDIA_PATH` to the bucket's public URL plus `/media`
  (or a CDN). The default `/storage/media` serves local files as before. Tested on MinIO: site favicon, festival
  image and lottie upload to the bucket and show on the page from it.
- **Site favicon:** pages link the site's favicon, or the theme's `img/favicon.png`, as in PHP.
- **Header menu helper:** `h.headerMenuHtml(items, maxLimit)` builds the header menu like PHP
  `htcms_get_header_menu_html`, with child dropdowns and items past the limit under "More".

### Admin
- **Removing a category from a site did nothing.** The admin kit sends only the category (and platform) to
  `category/deleteCategory`, without `site_id`, so nothing was deleted. The category's own site is now used, and a
  call without a category answers 422.
- **Author form like PHP's:** the author types come from the `users.user_type` column (enum or CHECK constraint)
  instead of a fixed Staff/Visitor list, roles and sites show only for Staff, and ticking roles shows what they
  grant (a super-admin role needs no sites). Saving a Visitor leaves their roles and sites as they are, as in PHP.
- **Your own permissions:** add a permission such as `export` in Admin > Permissions and protect a method with
  `@AdminAction("export")` (new, in `hashtagcms-common`). The interceptor checks it before the method runs.
  `BaseController` gains `can(action[, record])` and `authorize(action[, record])`, and templates can ask
  `${@cms.can('export')}` (new `cms` bean, `CmsTemplatePolicy`). All of them go through `PermissionService`, as PHP's
  `#[AdminAction]`, `$this->can()`, `authorize()` and `@can` go through `AdminAccess`. New setting
  `htcms.admin.permissions.read-only-actions` (default `read,download`) lists what a read-only grant still allows.
  The listing hides Download from users without `download`. See `docs/17-admin-permissions.md`.
- **Error pages:** errors such as 403 and 404 show a plain styled page with the status and message, like Laravel's
  error page in PHP, in place of Spring's "Whitelabel Error Page". The message is shown for 4xx only, so exception text
  from a 5xx never reaches the browser or a JSON error body. Override `templates/error.html` to change it.
- **Smaller items from PHP:** `ajax/getInfo` answers 403 without read permission and 404 for an unknown model (was
  200 with an error body). Zones lose the delete button once only 7 are left. A city's zone is always its country's
  zone, and the city form checks PHP's rules (latitude -90 to 90, longitude -180 to 180, field lengths). Listings take
  `?records_per_page=N` (1 to 200), kept for the session. New validation rules `between` and `integer`.
- **Admin UI kit 2.0.6:** the admin is built with `@hashtagcms/admin-ui-kit` 2.0.6 (was 2.0.1). Publish and approve
  toggles send POST with the CSRF token, "Don't ask again" on the delete confirm is remembered for the rest of the
  browser session, and editing a module keeps its saved flags ticked (they showed unticked, so the next save cleared
  them). As in PHP 3.1.3.
- **Delete confirm on by default:** `htcms.admin.show_delete_popup` now defaults to `true`, as in PHP. Admin deletes
  happened with no confirm at all before.
- **Asset versions:** admin assets get `?v=<htcms.admin.version>` (`BE_RESOURCE_VERSION`) through
  `${#adminAssets.asset(...)}`, and the folder comes from `htcms.admin.theme-folder` instead of a hardcoded `be/modern`.
- **Background jobs:** site cloning and language copy run on db-scheduler and are stored in the database. They survive
  restarts, resume from the last step, retry 3 times, and report status from any server
  (`/admin/site/clone/status/{id}`, new `/admin/language/copy/status/{id}`). Settings: `htcms.jobs.*`.
- **Site config cache** is cleared after site saves, site settings changes, re-ordering, theme changes and site clones.
- **Fixed:** creating a site failed but said "saved successfully"; the roles and rights edit page crashed; the content
  copier's "Start Migration" never worked; saving a festival failed on PostgreSQL; publish returned an error for pages,
  festivals, module types and microsites; the site switcher jumped back to the first site; saving a blog stored it as
  a plain page.
- The listing's CSV Download button works.
- **Category save, as in PHP:** the form has the platform appearance fields (theme, header and footer content, icon
  upload or removal, icon CSS, cache and listing flags) plus activation and expiry dates and the B2B language mapping,
  all saved to `category_site`. A link rewrite already used on the site is refused. Marking a category as root clears
  the old root and sets it as the site's category.
- **Site save, as in PHP:** a domain or context already used by another site is refused; the favicon can be uploaded
  or removed, and its preview on the edit page loads (it pointed at a broken relative path; the gallery image preview
  had the same fault).
- **Module save fixed:** the module form posts JSON and Java read it as form fields, so creating or editing a module
  always failed with "There is some error". It now follows PHP: the alias is unique per site and upper case, the view
  name is kebab case, spaces are dropped from the data type, the mandatory flag is saved (`Module.isMandatory`), and
  "update in all sites" writes the module to every site by alias. Errors come back per field, as the form expects.
- **Theme save, as in PHP:** the alias is upper case and unique per site, the directory is kebab case, and the
  skeleton is checked: `%{...}%` tags may not contain spaces, and every `%{cms.hook.X}%` and `%{cms.module.X}%` must
  name a hook and a module of the site that exist. The preview image can be uploaded or removed.
- **Festival save fixed:** the background image and the Lottie file were never saved (the files were ignored). Both
  now upload and can be removed; a Lottie file must be JSON and is stored as `<uuid>.json`, as in PHP. A blank layer
  is 9999999, a missing direction is 1, and a new festival goes to the end of the site's order. The edit page no
  longer risks a crash on the dates.
- **Module and site properties, as in PHP:** the add form takes several modules and platforms (one property for each
  pair). A name already used for the same module, site, platform and group is refused; key and value are required,
  with PHP's messages; "convert to camelCase" follows PHP; "update in all languages" writes the value to every
  language when editing. The site property form no longer offers an "All Platforms" choice PHP does not have.
- **Hooks, platforms and static modules, as in PHP:** hook aliases are upper case and unique; platform link rewrites
  are letters, digits or `_`, lower case and unique; static module aliases are upper case and unique per site.
- **Fixed: creating hooks, modules, platforms, site properties and themes.** These entities had no generated id, so
  Hibernate inserted id 0. MySQL replaced it, but Hibernate kept 0: a second insert in the same request failed (adding
  a site property to two platforms) and the new id was reported as 0. On PostgreSQL the row was stored with id 0, so
  the second one ever created failed.
- Entities: `Category` has `publishAt` and `expireAt`, `CMSModules` has `package`, and the `metaRobots` typo is fixed.

### API
- **load-data and site-configs answer like PHP's API.**
  - `html` is built as PHP's `DataLoader::getHtmlMetaData` builds it: the head is a generator tag, the theme's head
    HTML, the category's (`header_content`, new) and the SEO module's; the footer the theme's, the category's and the
    SEO module's; `head.links` the favicon; `head.meta` all five keys. The asset placeholders are filled in there and
    in `meta.theme` with the theme's asset folder (`htcms.frontend.assets-base-url`, `server.servlet.context-path`,
    `htcms.frontend.theme-assets-base`, `htcms.frontend.version`).
  - PHP's field names (see the upgrade note) and fields: the site's defaults and title, a numeric `langCount`, hook
    `id` and `direction`, module `id`, `siteId`, `placeholder`, `description`, `linkedModule`, `liveEdit` and
    `cacheGroup`, category `activeKey`, `isExternal`, `linkRelation`, `position` and `updateBy` (also in the site
    config's categories, with `content`), site property `groupName`, and `defaultData.themeId` and `category`.
  - A module's data source as PHP's `ModuleResource` sends it: `dataHandler`, `dataKeyMap`, `methodType` and
    `serviceParams` for a `ServiceLater` module and in a `local` or `dev` profile, `queryStatement` and `queryAs`
    only in a `local` or `dev` profile. Outside those, `methodType` and `serviceParams` are no longer sent.
  - `currencies` lists all the site's currencies; with more than one, site-configs used to fail.
  - `storeId` is optional, as in PHP.
- **Modules with the same position keep a fixed order.** In a hook, modules with equal positions now come in
  module-id order, as in PHP (module_site's primary key order). They came in any order before, so a page could
  show its comments above its story.
- **Comments:** `GET /public/common/v1/comments` (by `category_id` and/or `page_id`, `order`) lists a site's comments
  without e-mail addresses, and `POST /public/common/v1/comment` saves one. The user comes from the bearer token, or
  from `user_id` when the caller has the internal key. Same as PHP.
- **Password reset:** `POST /public/user/v1/password/forgot` and `/password/reset`. A caller with the internal key gets
  the token back and sends the mail itself; anyone else gets the link mailed. A refused reset is 422 with `status`
  (`INVALID_TOKEN`, `EXPIRED`); only the internal-key caller is told about an unknown e-mail (`INVALID_USER`), see
  Security. Same as PHP.
- **Blog story:** `GET /public/sites/v1/blog/story` (`category`, default `blog`, and `link_rewrite`) returns one post
  with the same keys as `blog/latests`, or 404. Same as PHP.
- **Site config items have PHP's fields:** in `sites/site-configs`, `lang`, `currency`, `zone` and `countries` are plain
  objects with the fields of PHP's `LangResource`, `CurrencyResource`, `ZoneResource` and `CountryResource`, instead of
  the database rows. They no longer carry `createdAt`, `updatedAt`, `deletedAt`, `primaryKey` or empty `langs` and
  `sites`. The currency adds the site's `conversionRateForSite`, `markup` and `markupType`; each country has its `name`
  in the requested language and `zoneId` and `currencyId` in place of the nested zone and currency.
- Logout without a token returns 401.
- Cache clear without a site returns 400. With a site, the in-memory cache drops only that site's entries.
- **Auth responses match PHP.** Login and profile update return PHP's `UserResource`: `id`, `name`, `email`,
  `emailVerifiedAt`, `facebookUserId`, `googleUserId`, `userType`, `roles` (names), `sites` (contexts) and `profile`
  when the user has one. The token `scope` is an array (`["*"]`) instead of a string. Register returns the new user as
  PHP does (`name`, `email`, `user_type`, `created_at`, `updated_at`, `id`).
- **`me` and `v1/validate` wrap the user in `data`** (`{"data": {...}}`), as Laravel does for a bare resource. Clients
  that read the flat object need to read `data`.
- Login, register and profile validation errors are 422 with PHP's field map (`{"email": ["..."]}`) instead of a single
  `message`. Wrong credentials still return `{"message": "Email or password is incorrect."}`.
- **Blog latests (`sites/v1/blog/latests`) matches PHP.** Rows have PHP's `PageResource` fields (`categoryLinkRewrite`,
  `userName`, `pageContent`, `commentsCount`, ...) instead of raw columns. It reads `lang` / `platform` from the query or
  the `x-lang` / `x-platform` headers, takes several categories (`category=a,b` or `category[]=a&category[]=b`), adds
  `htcms.frontend.more-categories-on-blog-listing` when no category is given, skips expired pages, supports `?page=`, and no
  longer limits the list to `content_type = blog`. The result is cached with the site's load-data cache. A post whose
  author account was deleted is still listed (PHP 3.1.3 does the same).
- **Query modules on another database:** declare extra databases under `htcms.datasources.<name>` (url,
  username, password) and type the name in a Query or QueryService module's Description to run its query there,
  as PHP does with a `config/database.php` connection. Connections are pooled, opened on first use and read-only.
  Any other Description uses the CMS's own database. See `docs/18-multiple-databases.md`.
- **Service modules match PHP:** a Service module is called whatever its `individual_cache` says (it used to be
  skipped when caching was on, so it came back empty), and Service and UrlService modules send their
  `service_params` (`a=1&b=2`) with the call: in the query string for GET, as the JSON body for POST and PUT.

### Console
- **`./cms` follows the app's port.** It watched `APP_PORT` (default 8082) while the app listened on `SERVER_PORT`, so
  with `SERVER_PORT` set in `.env` the script never saw the app start and could not stop it. It now reads
  `SERVER_PORT` / `PORT` and `SERVER_SERVLET_CONTEXT_PATH` and passes them to the app (`APP_PORT` and `CONTEXT_PATH`
  still work). Its help and `./htcms` now say which script does what: `./cms` runs the server, `./htcms` runs the CMS
  commands.
- **Docs for new developers.** One start path: the README's Installation section, then a rewritten RUNNING.md for
  day-to-day use; docs/00 says where to start for each goal and links the PHP **Key terms**. docs/01 builds with
  `package` and explains when `mvn install` is needed. The README says which module to add for each use. docs/15 (the
  frontend on the API) is marked built, and docs/09 (SQLite or H2) and docs/15 say how they differ. docs/15 explains
  the API prefix difference with PHP. "Enterprise Edition" is gone from the scripts and the release workflow.
- **Install event for add-ons:** new `HashtagCmsInstalledEvent` (core), published by `cms:install` and the web
  installer once the seed has loaded, and by the new `cms:packages-register` for an add-on added to an installed site.
  Add-ons listen with `@EventListener` to add their admin modules and permissions, as PHP packages do with
  `HashtagCmsInstalled`. A listener that throws makes the step report the failure.
- **Export and import options from PHP:** `cms:exportdata` takes `--tables`, `--exclude`, `--limit` and
  `--unique-columns` (the table argument is now optional; no table means every table) and writes
  `_unique_columns.json`. `cms:importdata` takes a whole export folder, `--check-existing` (skip rows already there)
  and `--update-domain` (set the sites' domain from `htcms.admin.app-url`). `cms:test-adminpanel` takes `--group`.
- **Install seeds what PHP seeds.** The Home category is published, the seeded pages and categories belong to the
  first admin (so the blog shows an author), and `cms:language-install hi` (or `zh`) adds PHP's Hindi and Chinese
  translations of the categories, pages, countries, site title and static content. Text already translated is
  never overwritten.
- In `api` mode, the token the API returns on registration is revoked; the frontend signs in on its own.
- New `cms:version-bump [--fe] [--be] [--set=] [--show] [--env-file=]` writes a new `FE_RESOURCE_VERSION` and/or
  `BE_RESOURCE_VERSION` to `.env` (the current date and time by default). Run `./cms restart` afterwards.
- `./htcms` commands exit when done (the job scheduler no longer starts in command-line runs).

## 1.0.0 (on GitHub 2026-12-04, not yet on Maven Central)

First public release under Apache 2.0: a Spring Boot 4.2 / Java 21 port of HashtagCMS with packages `org.hashtagcms.*`,
log shipping (Graylog, Last9) and the admin audit log, MySQL, MariaDB and PostgreSQL support, the
`hashtagcms-starter` module, and the web installer protected by a one-time install code.
