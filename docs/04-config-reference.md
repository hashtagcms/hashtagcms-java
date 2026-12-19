# Configuration Reference

A reference for every HashtagCMS configuration key, grouped by the property files that mirror the PHP
config, then the keys kept in `application.properties`. See [Configuration](03-configuration.md) for an
overview and how the files are loaded.

## `config/hashtagcms.properties`

Bound to `HashtagCmsProperties` (prefix `htcms.frontend`), mirroring PHP `hashtagcms.php` `info`.

| Key | Type | Default | Description |
| :--- | :--- | :--- | :--- |
| `htcms.frontend.site-name` | string | `Hashtag CMS` | Public site name. |
| `htcms.frontend.theme-assets-base` | string | `assets/fe` | Base folder of every theme's assets; a theme's folder is `<base>/<themes.directory>`. Themes themselves come from the themes table. |
| `htcms.frontend.version` | string | *(blank)* | Frontend asset cache-buster (env `FE_RESOURCE_VERSION`), added as `?v=`; blank adds nothing. |
| `htcms.frontend.site` | string | *(blank)* | Default site context when the host matches no site's domain and isn't in `htcms.frontend.domains` (PHP `CONTEXT`). |
| `htcms.frontend.platform` | string | `web` | Default platform. |
| `htcms.frontend.lang` | string | `en` | Default language iso code. |
| `htcms.frontend.store-id` | string | `1` | Default store id. |
| `htcms.frontend.media-path` | string | `/storage/media` | Where uploaded files are served from (env `HTCMS_MEDIA_PATH`). With S3, MinIO or GCS: the bucket's public URL plus `/media`. |
| `htcms.frontend.google-tag-manager-key` | string | *(blank)* | Google Tag Manager / gtag id (env `GOOGLE_TAG_MANAGER_KEY`, as in PHP). When set, the modern layout adds the gtag script and a pageView event. |
| `htcms.frontend.records-per-page` | long | `20` | Frontend listing page size. |
| `htcms.frontend.blog-per-page` | long | `10` | Blog listing page size. |
| `htcms.frontend.domains` | string | *(blank)* | `host=context` pairs (env `HTCMS_FRONTEND_DOMAINS`), PHP's `hashtagcms.domains`, e.g. `dev.example.com=htcms,shop.example.com=shop`. Port and a leading `www.` don't count. In `database` mode a site's own `domain` is tried first; in `api` mode every served host must be listed. How a request finds its site (as PHP): (1) the site whose `domain` is the request's address; (2) the site whose domain is the host when the scheme, port and a leading `www.` are ignored; (3) the host in `htcms.frontend.domains` (matched the same way); (4) `htcms.frontend.site`; (5) when the install has only one site, that site, with a warning in the log. Otherwise the website answers 404 "No site matches this domain (<host>)". |
| `htcms.frontend.maintenance-html` | string | `Site is under maintenance` | Body of the 503 page (with `Retry-After: 3600`) while a site is under maintenance. Plain text is wrapped in a minimal page. |
| `htcms.frontend.more-categories-on-blog-listing` | string | *(blank)* | Categories whose posts the blog home lists too, e.g. `support,news` (PHP `more_categories_on_blog_listing`). |
| `htcms.frontend.redirect-with-message-design.css-success` / `css-error` / `css-error-close-button` / `error-close-text` | string | Bootstrap alert classes | Classes of the flash message box (PHP `redirect_with_message_design`). |
| `htcms.frontend.assets-base-url` | string | env `ASSET_URL`, else blank | Where theme assets are served from. Blank serves them from this app; a URL such as `https://cdn.example.com` serves them from a CDN. |
| `htcms.frontend.assets-base-url-by-domain` | string | *(blank)* | Per-host asset addresses, `www.a.com=https://cdn-a.example.com,...`; a listed host wins over `assets-base-url`. |
| `htcms.frontend.mandatory-module-check` | boolean | `true` | A page whose mandatory module returned nothing answers 404 (PHP `setMandatoryCheck`). |
| `htcms.frontend.themed-password-page` | boolean | `true` | Password reset pages render in the theme's `password` category. Turn off only when the seeded category is missing; a standalone page is used then. |
| `htcms.frontend.public-routes.enabled` | boolean | `true` | `false`: the frontend draws pages only. Sign-up (`POST /register`), profile, password reset, the contact, newsletter and comment forms, analytics/KPI publish, the blog list and story pages, `/sitemap.xml`, `/health` and the remote cache-clear route do not answer (their controllers are not made); the services and gateways behind them stay available. The form sign-in (`POST /login`) is not affected. See [Configuration](03-configuration.md#hashtagcmsproperties). |

**Related keys** (same file, existing prefixes):

| Key | Type | Default | Description |
| :--- | :--- | :--- | :--- |
| `htcms.frontend.data.mode` | string | `database` | Frontend data source: `database` (in-process, needs the API module) or `api` (HTTP to an API, no database). `local` and `remote` are the same as `database` and `api`. Any other value stops startup. In `api` mode visitors sign in through the API and remember-me is off. |
| `htcms.frontend.data.api-base-url` | string | *(empty)* | The API's base URL including its prefix, e.g. `https://admin.example.com/hashtag-cms/api/hashtagcms`. Required in `api` mode. |
| `htcms.frontend.data.config-cache-ttl` | duration | `60m` | `api` mode: how long the frontend keeps its copy of a site config. |
| `htcms.frontend.data.data-cache-ttl` | duration | `30m` | `api` mode: how long the frontend keeps its copy of a page's data. Signed-in visitors and form posts are never served from it; `?cacheDown=true` refreshes one page for a signed-in staff user; `POST /cms/cache/clear` with the internal key clears all. |
| `htcms.frontend.data.api-asset-path` | string | `/assets/hashtagcms/fe` | `api` mode: one of the asset folders the frontend looks for in the theme HTML an API sends (PHP's `ASSET_URL` plus `assets_path.base_path`), after the default favicon's folder and before its own. It turns that folder back into placeholders and serves its own copy of the theme's assets. |
| `htcms.api.internal-key` | string | *(empty)* | Shared secret between a frontend in `api` mode and the API (`HTCMS_API_INTERNAL_KEY`), sent as `X-Htcms-Internal-Key`. With it the API believes `X-Forwarded-For`, returns password-reset tokens instead of mailing them, and accepts a comment's `user_id`. Use the same value on both sides; PHP: `HASHTAGCMS_API_INTERNAL_KEY`. |
| `htcms.admin.pagination.items-per-page` | long | `20` | Global pagination limit. |
| `htcms.admin.pagination.prev-sign` / `htcms.admin.pagination.next-sign` | string | `<<` / `>>` | Paginator labels. |
| `htcms.cache.enabled` | boolean | `true` | Master switch for internal caching (env `HTCMS_CACHE_ENABLED`). In `api` mode it also covers the frontend's own copies. |

**SEO: one address per page, hreflang, sitemap.** See [SEO: Canonical URLs, hreflang and the Sitemap](20-seo-canonical-urls-and-sitemap.md).

| Key | Type | Default | Description |
| :--- | :--- | :--- | :--- |
| `htcms.seo.redirect-default-prefix` | boolean | `true` | 301 `/en/web/x`, `/web/x`, `/hi/x` and a trailing slash to the canonical address (GET and HEAD frontend requests only). PHP: `HASHTAGCMS_REDIRECT_DEFAULT_PREFIX`. |
| `htcms.seo.hreflang` | boolean | `true` | hreflang + x-default links in the page head, load-data `meta.alternates` and the sitemap. PHP: `HASHTAGCMS_HREFLANG`. |
| `htcms.seo.sitemap` | boolean | `true` | Serve `/sitemap.xml`. PHP: `HASHTAGCMS_SITEMAP`. Not served at all with `htcms.frontend.public-routes.enabled=false`. |
| `htcms.seo.sitemap-cache-ttl` | duration | `60m` | How long the API keeps a site's sitemap data (`0` = built on every request); any admin save clears it. In `api` mode the frontend keeps its copy for `htcms.frontend.data.config-cache-ttl`. |
| *(site prop)* `canonical_base` | string | *(none)* | Fixed base of every canonical URL, e.g. `https://www.example.com`, for a frontend or CDN on another host than the site's Domain. |

**Extra databases for Query modules** (`NamedDataSourceProperties`, prefix `htcms.datasources`). See [Query Modules on Another Database](18-multiple-databases.md).

| Key | Type | Default | Description |
| :--- | :--- | :--- | :--- |
| `htcms.datasources.<name>.url` | string | *(required)* | JDBC URL of an extra database. A Query or QueryService module whose Description is `<name>` runs its query there. |
| `htcms.datasources.<name>.username` / `.password` | string | *(none)* | Credentials (`HTCMS_DATASOURCES_<NAME>_PASSWORD`). |
| `htcms.datasources.<name>.driver-class-name` | string | *(from the URL)* | Driver class, when it can't be found from the URL. |
| `htcms.datasources.<name>.maximum-pool-size` | int | `5` | Pool size for this database. |
| `htcms.datasources.<name>.read-only` | boolean | `true` | Open connections read-only. |

---

## `config/hashtagcmsadmin.properties`

Bound to `AdminProperties` (prefix `htcms.admin`), mirroring PHP `hashtagcmsadmin.php` `cmsInfo`.

| Key | Type | Default | Description |
| :--- | :--- | :--- | :--- |
| `htcms.admin.prefix` | string | `/admin` | Admin path prefix (PHP `cmsInfo.base_path`, env `HASHTAGCMS_ADMIN_BASE_PATH`). The admin's sign-in is `<prefix>/login`, with `<prefix>/password/forgot` and `<prefix>/logout`. Every admin link and form follows it, e.g. `--htcms.admin.prefix=/cms-admin` or env `HTCMS_ADMIN_PREFIX=/cms-admin`; `/admin` then answers 404. |
| `htcms.admin.default-page` | string | `dashboard` | Landing controller when none is given. |
| `htcms.admin.site_label` | string | `HashtagCMS - Admin` | Admin panel title. |
| `htcms.admin.url` | string | *(blank)* | The admin panel's address when it runs on another server (env `HTCMS_ADMIN_URL`), e.g. `https://admin.example.com/admin`. Staff who sign in on the website go there, and the website's admin links point there. Blank: this app's admin when it has the admin module, else staff go to the home page. |
| `htcms.admin.app-url` | string | *(blank)* | Absolute app URL; blank = context-relative links. |
| `htcms.admin.version` | string | *(build id)* | Backend asset cache-buster (env `BE_RESOURCE_VERSION`), added as `?v=` to admin assets. Also what `cms:version` prints. |
| `htcms.admin.theme-base` | string | `be` | Admin theme parent folder (the `be` in `be/modern`). |
| `htcms.admin.theme-folder` | string | `modern` | **Admin theme folder — single knob.** Drives all four paths below; set to e.g. `classic` to switch themes. |
| `htcms.admin.theme` | string | *(derived)* `<base>/<folder>` | Admin theme id. Set to override the derived value. |
| `htcms.admin.theme_assets` | string | *(derived)* `assets/<base>/<folder>` | Admin asset base. Set to override. |
| `htcms.admin.resource_dir` | string | *(derived)* `<base>/<folder>` | Admin view directory. Set to override. |
| `htcms.admin.common_view_path` | string | *(derived)* `views/<base>/<folder>/common` | Shared admin fragments path. Set to override. |
| `htcms.admin.media-path` | string | `/storage/media` | Media base path. |
| `htcms.admin.show_delete_popup` | boolean | `true` | Confirm before delete (with "Don't ask again" for the rest of the browser session). |
| `htcms.admin.show_download_button` | boolean | `true` | Show the listing download button. |
| `htcms.admin.records-per-page` | long | `20` | Listing page size. |
| `htcms.admin.permissions.module-cache-ttl` | long | `86400` | Permission module cache TTL (seconds). |
| `htcms.admin.permissions.cache-key-prefix` | string | `cms_permissions_` | Permission cache key prefix. |
| `htcms.admin.permissions.cache-ttl` | long | `0` | Permission cache TTL (seconds); `0` = off. |
| `htcms.admin.permissions.read-only-actions` | list | `read,download` | Actions a read-only module grant still allows; every other action is refused. See [Admin Permissions](17-admin-permissions.md). |
| `htcms.admin.debug-logging` | boolean | `false` | Verbose module and permission logging (PHP `cmsInfo.debug_logging`). Leave off in production. |
| `htcms.admin.query-logging` | boolean | `true` | Record every admin insert, update, delete and publish in the `logs` table (the admin Logs module; PHP `QueryLogger`). |
| `htcms.admin.chart-pages` | int | `10` | Pages listed in the dashboard chart widgets (PHP `chartPages`). |
| `htcms.admin.json-query-in-query-module` | boolean | `false` | Allow a Query module's query to be written as JSON (env `HTCMS_JSON_QUERY_IN_QUERY_MODULE`). |
| `htcms.admin.image-supported-by-browsers` | list | `apng,avif,gif,jpg,…` | Image extensions the media picker previews. |
| `htcms.admin.media.upload-path` | string | `media` | Media upload folder name (PHP `media.upload_path`). |
| `htcms.admin.site-cloner.timeout-seconds` | long | `3600` | A site clone still running this long after its first attempt fails. |
| `htcms.admin.dev-user-id` | long | *(none)* | Development only: the user id the admin assumes when nobody is signed in. Never set it on a public server. |

`AdminProperties` additionally exposes the listing action config (`action-field-title`,
`action-as-ajax`, `action-icon-css`, `module-types`, `make-field-as-link`) with the
shipped defaults; override them under `htcms.admin.*` if needed.

---

## `config/hashtagcmsapi.properties`

Bound to `ApiProperties` (prefix `htcms.api`), mirroring PHP `hashtagcmsapi.php`.

| Key | Type | Default | Description |
| :--- | :--- | :--- | :--- |
| `htcms.api.route-prefix` | string | `api/hashtagcms` | Base path of every API route, as PHP's `route_prefix` (env `HTCMS_API_PREFIX`). Blank serves the API from the root. |
| `htcms.api.routes.enabled` | boolean | `true` | `false`: no API route answers (env `HTCMS_API_ROUTES_ENABLED`), the private cache API included; the module's services and the in-process load-data provider and gateways stay, so a website in `database` mode still draws pages. |
| `htcms.api.login-session` | string | `+ 1 year` | Login session lifetime. |
| `htcms.api.login-session-expiry-format` | string | `yyyy-MM-dd'T'HH:mm:ss.SSS'Z'` | Expiry timestamp format. |
| `htcms.api.cache.enabled` | boolean | `true` | API response caching master switch. |
| `htcms.api.cache.load-data-ttl` | long | `14400` | How long a page's data (`LOAD_DATA`) and each module's data (`LOAD_DATA_MODULE_CACHE`) stay cached, in seconds, in memory or Redis; `0` = until an admin change or a cache clear. |
| `htcms.api.cache.load-data-mobile-ttl` | long | `14400` | Kept for PHP's config surface. load-data-mobile shares load-data's cache entries (as in PHP), so `load-data-ttl` applies. |
| `htcms.api.cache.load-config-ttl` | long | `14400` | How long a site config (`SITE_CONFIG_CACHE`) stays cached, in seconds; `0` = until an admin change or a cache clear. |
| `htcms.api.etag.enabled` | boolean | `true` | GET/HEAD answers under the API prefix carry an `ETag`; a matching `If-None-Match` gets `304 Not Modified` with no body (env `HTCMS_API_ETAG`, PHP's `Etag` middleware). |
| `htcms.api.client-version.android` / `.ios` | string | `1.0.0` | App versions the API reports to mobile clients. |
| `htcms.security.rate-limit.enabled` | boolean | `true` | Rate limiting on/off (`HTCMS_SECURITY_RATE_LIMIT_ENABLED`). Only the library's own routes are limited, by exact path: the frontend's, the admin panel's sign-in and password routes under `htcms.admin.prefix`, and the API's under `htcms.api.route-prefix`; an app's own paths (`/my/login`) never are. |
| `htcms.security.rate-limit.login` | string | `10,1` | `requests,minutes` for login (frontend and API). |
| `htcms.security.rate-limit.register` | string | `5,1` | Registration. |
| `htcms.security.rate-limit.password-reset` | string | `5,1` | Password reset email and reset (frontend forms and the API's `password/forgot` and `password/reset`). |
| `htcms.security.rate-limit.contact` | string | `2,1` | Contact form. |
| `htcms.security.rate-limit.comment` | string | `5,1` | Posting a comment (API). |
| `htcms.security.rate-limit.newsletter` | string | `2,1` | Newsletter, subscribe and configure. |
| `htcms.security.rate-limit.profile` | string | `5,1` | Profile updates (frontend and API). |
| `htcms.security.rate-limit.kpi` | string | `100,1` | KPI / analytics publish. |
| `htcms.security.rate-limit.cache` | string | `60,1` | Cache-management calls (`private/cache/v1/*`). |

---

## `config/hashtagcmslog.properties`

`htcms.log-export.*` (`LogExportProperties`), the Graylog and Last9 log shipping. Every key is listed in
[Configuration → External log shipping](03-configuration.md#external-log-shipping).

---

## Keys in `application.properties`

| Key | Type | Default | Description |
| :--- | :--- | :--- | :--- |
| `htcms.redis.enabled` | boolean | `false` | Cache in Redis (`spring.data.redis.*`) instead of memory (env `REDIS_ENABLED`). Without Redis the cache is Caffeine (`spring.cache.type=caffeine`), in memory, with the TTLs and size limit below. |
| `htcms.cache.ttl` | duration | `4h` | How long every other cache (`JPA_REPOSITORY`, an app's own `@Cacheable`) keeps an entry, in memory or Redis; `0` = no expiry. |
| `htcms.cache.max-entries` | long | `10000` | In-memory cache only: the most entries each cache holds; the least used go first. |
| `htcms.cache.key-env` | string | `local` (bundle), `dev` (modules) | Environment name inside cache keys, so environments sharing a Redis don't mix. |
| `htcms.cache.disable-default-config` | boolean | `false` | `true` drops HashtagCMS's Redis cache configuration, to use your own. |
| `htcms.jobs.*` | | | Background job queue, see [Configuration → Background jobs](03-configuration.md#background-jobs). |
| `htcms.storage.*` | | | File storage, see [Configuration → Media & File Storage](03-configuration.md#media--file-storage-pluggable-drivers). |
| `htcms.security.registration-enabled` | boolean | `true` | Public sign-up on `/register` (env `HTCMS_SECURITY_REGISTRATION_ENABLED`). |
| `htcms.security.remember-me-key` | string | *(generated per start)* | Signs remember-me cookies (env `REMEMBER_ME_KEY`). Set it in production. |
| `htcms.session.store` | string | `database` | `database` (PHP's `sessions` table, shared by every server, as in Laravel) or `memory` (each server's own memory); env `HTCMS_SESSION_STORE`. A website in `api` mode has no database and uses `memory`. Any other value, or `database` set in a website in `api` mode, stops startup. See [Configuration → Sessions on several servers](03-configuration.md#sessions-on-several-servers). |
| `htcms.session.table` | string | `sessions` | The table database sessions are kept in; env `HTCMS_SESSION_TABLE`. Default PHP's `sessions`. Another table must have the same columns (`id`, `user_id`, `ip_address`, `user_agent`, `payload`, `last_activity`). A plain identifier only (letters, digits, `_`, not starting with a digit); anything else stops startup. Sessions use the `htcmsSessionDataSource` bean when the app declares one, else the main DataSource. See [Configuration → Sessions on several servers](03-configuration.md#sessions-on-several-servers). |
| `htcms.security.bcrypt-rounds` | int | `12` | BCrypt cost for new password hashes (env `BCRYPT_ROUNDS`). |
| `htcms.security.password-reset.*` | | | `base-url`, `expire-minutes`, `from`, see [Configuration → Password reset mail](03-configuration.md#password-reset-mail). |
| `htcms.mail.sendmail-path` | string | `/usr/sbin/sendmail` | sendmail used when no SMTP server is set up. |
| `htcms.db.migrate` | boolean | `false` | Apply new HashtagCMS migrations at startup (env `HTCMS_DB_MIGRATE`), from `classpath:db/hashtagcms/<database>`, recorded in `htcms_schema_history`. Tables only; data and the admin come from `cms:install`. |
| `htcms.installer.enabled` | boolean | `true` | The bundle's web installer (env `HTCMS_INSTALLER_ENABLED`). `false` removes `/install`. |
| `htcms.installer.claim-minutes` | int | `30` | An idle installer claim lapses after this (env `HTCMS_INSTALLER_CLAIM_MINUTES`). |
| `htcms.installer.claim-file` | string | *(temp folder)* | Where the claim is kept; a shared path when several instances share one database. |
| `htcms.analytics.flush-interval-seconds` | long | `10` | Page and category view counts are kept in memory and written this often. |
| `spring.threads.virtual.enabled` | boolean | `true` | Virtual threads for requests and HashtagCMS tasks (env `SPRING_THREADS_VIRTUAL_ENABLED`). |
| `htcms.executor.threads` | int | `8` | Page modules loaded at once across the server (env `HTCMS_EXECUTOR_THREADS`). |
| `htcms.executor.virtual` | boolean | as `spring.threads.virtual.enabled` | `false`: a fixed pool of platform threads for module loading. |
| `htcms.data.parallel` / `parallel-tasks` | boolean / int | `true` / `4` | Site clone and `cms:exportdata` handle several tables at once (env `HTCMS_DATA_PARALLEL`, `HTCMS_DATA_PARALLEL_TASKS`); never on SQLite. |
| `htcms.cache.warmup.enabled` / `parallel-tasks` | boolean / int | `false` / `4` | Warm the site config and home pages at startup, in the background (env `HTCMS_CACHE_WARMUP_ENABLED`, `HTCMS_CACHE_WARMUP_PARALLEL_TASKS`). |
| `htcms.mail.async` | boolean | `true` | Password reset mail goes out after the response (env `HTCMS_MAIL_ASYNC`). |
| `htcms.http-client.connect-timeout` / `request-time-out` / `socket-timeout` | int (ms) | `2000` | Outgoing HTTP calls (Service modules, `api` mode). |
| `htcms.http-client.max-conn-total` / `max-conn-per-route` | int | `50` / `20` | Outgoing connection pool. |
| `htcms.security.service-urls.allowed-hosts` | list | empty (any host) | When set, Service modules may call only these hosts (`*.example.com` allows subdomains). Cloud metadata and link-local addresses are always refused, redirects included. |
| `htcms.security.service-urls.block-private` | boolean | `false` | Also refuse loopback and private networks for Service module calls. |
| `htcms.placeholders.allowed-prefixes` | list | empty | When set, `{{env.KEY}}` resolves only keys under these prefixes. Secret and connection keys never resolve. |
| `htcms.resilience.*` | int | see `Resilience4jVariables` | Circuit breaker and retry for Service modules: `failure-rate-threshold` (50), `slow-call-rate-threshold` (50), `wait-duration-in-open-state` (2), `permitted-number-of-calls-in-half-open-state` (10), `sliding-window-size` (100), `minimum-number-of-calls` (10), `slow-call-duration-threshold` (50), `custom-retry` (1). |
| `htcms.upgrade.repository` | string | `hashtagcms/hashtagcms-java` | GitHub repository `cms:upgrade` reads releases from. |
| `htcms.db.postgres-untyped-strings` | boolean | `true` | On PostgreSQL, add `stringtype=unspecified` to the URL so values bound as strings convert as on MySQL. |

Spring keys the bundle sets with an environment variable: `spring.datasource.*` (`SPRING_DATASOURCE_*` or
`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`; default `jdbc:mysql://localhost:3306/hashtagcms`, `root`),
`server.port` (`PORT` or `SERVER_PORT`, `8082`), `server.servlet.context-path`
(`SERVER_SERVLET_CONTEXT_PATH`, `/hashtag-cms`), `spring.jpa.open-in-view` (`SPRING_JPA_OPEN_IN_VIEW`,
`false`), `spring.flyway.enabled` (`SPRING_FLYWAY_ENABLED`, `false`: your own Flyway, never the CMS's), `spring.thymeleaf.cache`
(`SPRING_THYMELEAF_CACHE`, `true`) and the upload limits `spring.servlet.multipart.max-file-size` /
`max-request-size` (`50MB` / `100MB`).

> **Note:** The API lives at the same paths as PHP's: `{route-prefix}/health-check`,
> `{route-prefix}/public/...`, `{route-prefix}/private/...` and `{route-prefix}/user/...`, with
> `api/hashtagcms` as the default prefix. `htcms.api.route-prefix` (env `HTCMS_API_PREFIX`) is the only
> setting for it. The prefix is normalized (leading slash added, trailing slashes trimmed) and applied to
> every API controller by `ApiWebConfig`. Other properties (cache TTLs) mirror the PHP config surface; rate limits are `htcms.security.rate-limit.*`.
