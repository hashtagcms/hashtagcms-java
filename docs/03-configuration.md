# Configuration

Domain configuration mirrors the three PHP config files, expressed as Spring
properties. `application.properties` keeps only infrastructure (datasource, Redis,
server, Flyway) and imports three grouped files from `config/`:

```properties
spring.config.import=classpath:config/hashtagcms.properties,\
  classpath:config/hashtagcmsadmin.properties,\
  classpath:config/hashtagcmsapi.properties
```

Each file is backed by a typed `@ConfigurationProperties` class (registered via its
module's `@EnableConfigurationProperties`), so values are strongly typed and drive
behaviour rather than being read ad hoc.

| PHP config | Java file | Prefix | Typed binding |
|---|---|---|---|
| `config/hashtagcms.php` | `config/hashtagcms.properties` | `htcms.frontend.*` | `HashtagCmsProperties` |
| `config/hashtagcmsadmin.php` | `config/hashtagcmsadmin.properties` | `htcms.admin.*` | `AdminProperties` |
| `config/hashtagcmsapi.php` | `config/hashtagcmsapi.properties` | `htcms.api.*` | `ApiProperties` |

## `hashtagcms.properties`
Core / frontend configuration (mirrors PHP `hashtagcms.php` `info`).
-   `htcms.frontend.site-name`: Public site name.
-   `htcms.frontend.theme-assets-base`: Base folder of every theme's assets (default `assets/fe`). Which theme a page uses, and so its template and asset folder, comes from the themes table (`directory`), per category.
-   `htcms.frontend.version`: Frontend asset cache-buster (env `FE_RESOURCE_VERSION`), added as `?v=` to theme assets and filled into `%{version}%`. Blank adds nothing.
-   `htcms.frontend.site`: Default site context (UUID) used when the host maps to no site.
-   `htcms.frontend.platform` / `htcms.frontend.lang` / `htcms.frontend.store-id`: Default platform, language, store.
-   `htcms.frontend.media-path`: Public media base path.
-   `htcms.frontend.records-per-page` / `htcms.frontend.blog-per-page`: Listing and blog page sizes.
-   Related keys in the same file: `htcms.frontend.data.*` (frontend data provider — `local` or `remote`), `htcms.admin.pagination.*`, `htcms.cache.enabled`.

## `hashtagcmsadmin.properties`
Controls the admin (backend panel) behaviour (mirrors PHP `hashtagcmsadmin.php` `cmsInfo`).
These feed the admin UI's `adminConfig` object (assembled by `AdminUiConfig`).
-   `htcms.admin.prefix`: Admin path prefix (`/admin`).
-   `htcms.admin.default-page`: Landing controller (`dashboard`).
-   `htcms.admin.site_label`: Admin panel title.
-   `htcms.admin.theme` / `htcms.admin.theme_assets` / `htcms.admin.resource_dir`: Admin theme + asset/view directories.
-   `htcms.admin.app-url`: Absolute app URL for link building (blank = context-relative).
-   `htcms.admin.version`: Backend asset cache-buster (env `BE_RESOURCE_VERSION`), added as `?v=` to admin assets.
-   `htcms.admin.show_delete_popup` / `htcms.admin.show_download_button`: Listing UI toggles.
-   `htcms.admin.permissions.*`: Permission cache tuning (`module-cache-ttl`, `cache-key-prefix`, `cache-ttl`).
-   `AdminProperties` also carries the listing action config (action column title, AJAX actions, action icon CSS, module types, link fields) — previously hardcoded, now editable.

## URL layout: context path and prefixes
Every URL is `<context path><prefix><route>`. All three parts are settings:

| Setting | Env var | Default (bundle) | Example |
|---|---|---|---|
| `server.servlet.context-path` | `SERVER_SERVLET_CONTEXT_PATH` | `/hashtag-cms` | `/` to serve from the root |
| `htcms.admin.prefix` | `HTCMS_ADMIN_PREFIX` | `/admin` | `/cms-admin` |
| `htcms.api.prefix` | `HTCMS_API_PREFIX` | `/api` | `/api/v1` |

For example, `SERVER_SERVLET_CONTEXT_PATH=/` and `HTCMS_API_PREFIX=/api/v1` give
`http://localhost:8082/`, `http://localhost:8082/admin/dashboard` and
`http://localhost:8082/api/v1/`. Links, redirects and asset URLs follow these values;
a root context never produces `//` links. The library modules don't set a context
path, so a consumer app keeps its own.

## `hashtagcmsapi.properties`
API-specific settings (mirrors PHP `hashtagcmsapi.php`).
-   `htcms.api.prefix`: Spring MVC path prefix for API controllers (`/api`).
-   `htcms.api.route-prefix`: Base prefix for API routes (`api/hashtagcms`).
-   `htcms.api.login-session`: Login session lifetime (e.g. `+ 1 year`).
-   `htcms.api.cache.*`: API response caching (`enabled`, `load-data-ttl`, `load-config-ttl`).
-   `htcms.security.rate-limit.*`: Per-endpoint rate limits as `requests,minutes` (see the [Configuration Reference](04-config-reference.md)).

## Media & File Storage (Pluggable Drivers)
HashtagCMS Java has pluggable file storage (`htcms.storage.*`) supporting local disk, Amazon S3 / MinIO, and Google Cloud Storage (GCS).
- `htcms.storage.driver`: `local` (default) \| `s3` \| `minio` \| `gcs`.
- `htcms.storage.local.upload-dir`: Filesystem directory for uploads (`uploads`).
- `htcms.storage.local.base-url`: Web prefix (`/uploads`). Mapped automatically to Spring MVC static resource handlers.
- `htcms.storage.s3.bucket` / `region` / `access-key` / `secret-key` / `endpoint`: S3 / MinIO connection properties.
- `htcms.storage.s3.path-style-access`: Set `true` for MinIO or custom path-style endpoints.
- `htcms.storage.s3.public-url-base`: Optional CDN / distribution base URL (e.g. `https://cdn.example.com`).
- `htcms.storage.gcs.bucket` / `access-key` / `secret-key`: Google Cloud Storage connection properties.

## Environment overrides
Any key can be overridden the usual Spring ways — edit the file, set an environment
variable (`HTCMS_ADMIN_SITE_LABEL=…`), pass `--htcms.admin.site-label=…`, or export
standard environment variables. A complete template of all supported environment variables
with defaults is provided in [`.env.example`](../.env.example) at the repository root.

The datasource, Redis and server port come from the environment in `application.properties`:
```ini
SPRING_DATASOURCE_URL=jdbc:mysql://localhost:3306/mycms
SPRING_DATASOURCE_PASSWORD=secret
SPRING_DATA_REDIS_PASSWORD=secret
```

## Environment placeholders in CMS values

CMS values that differ per environment — most often URLs — can be stored **once** as
a placeholder instead of a full, environment-specific value. At serve time the CMS
replaces `{{env.<key>}}` with the matching property from the current environment
(application properties, OS env vars, `-D` system properties, active-profile config —
anything Spring's `Environment` exposes).

**Syntax**

| Form | Meaning |
|---|---|
| `{{env.services.catalog.url}}` | Replaced with property `services.catalog.url`. Keys may contain dots. |
| `{{env.services.catalog.url\|https://fallback}}` | Uses the fallback after `\|` when the key is unset. |

If a key is unset and no fallback is given, the token is **left intact** and a warning
is logged — so a misconfiguration is visible rather than silently producing a broken
URL. Values without `{{env.` pass through untouched.

**Example** — a `module_props` value stored as:
```
{{env.services.catalog.url}}/products?id=:id
```
resolves to `https://catalog.dev.internal/products?id=…` in dev and
`https://catalog.example.com/products?id=…` in prod, driven purely by
`services.catalog.url` in each environment's config. (`:id` is the existing
module-param substitution and is applied separately.)

**Where it applies** — placeholders are resolved in:

- `site_props` values (site configuration served to the frontend/API),
- `module_props` values,
- a module's `data_handler` when it is used as a **service URL** (the URL, url-service,
  query-service loaders, and the api-url handed to the frontend for later loading).

Resolution is powered by `PlaceholderResolver` (in `core`); it is a plain
`@Component`, so custom controllers/loaders can inject it to resolve their own values.
It is **not** applied to a module's `data_handler` when that field holds a SQL query
or a static-content alias (those are not URLs), nor to raw static-content HTML.

## Logging

**The library modules log through the vendor-neutral SLF4J facade** (Lombok `@Slf4j`),
and declare **no logging backend**. This keeps consumers fully decoupled: an app built
on HashtagCMS chooses its own logging implementation and version, and a log4j (or
logback) upgrade in one never forces a change on the other. SLF4J routes to whatever
backend the running application provides — Logback natively, or Log4j2 via
`log4j-slf4j2-impl`.

### The bundled app — asynchronous Log4j2

The runnable app (`hashtagcms-app`) picks **Log4j2 with fully asynchronous loggers** as
*its* backend, so log writes never block the request thread:

- `spring-boot-starter-logging` (Logback) is excluded and replaced with
  `spring-boot-starter-log4j2` + `com.lmax:disruptor`.
- Every logger is declared as `<AsyncLogger>` / `<AsyncRoot>` in
  [`log4j2-spring.xml`](../hashtagcms-app/src/main/resources/log4j2-spring.xml), which
  hands each event to a background LMAX Disruptor thread.

To tune it:
- **Levels** — edit the `<AsyncLogger>` entries, or override at runtime with Spring's
  `logging.level.<package>=DEBUG` properties.
- **Log to a file** — add a `<RollingFile>` appender under `<Appenders>` and reference
  it from `<AsyncRoot>` (it stays asynchronous).

### Consumer apps choose their own backend

Because the libraries only depend on SLF4J, a consumer app is free to:
- keep Spring Boot's **default Logback** (what the example consumer app does), or
- opt into **async Log4j2** exactly as `hashtagcms-app` does (exclude
  `spring-boot-starter-logging`, add `spring-boot-starter-log4j2` + `disruptor`, and a
  `log4j2-spring.xml`).

Either way, HashtagCMS imposes no logging backend or version on the consumer.

> Async note: with asynchronous loggers, a hard crash can lose the last few
> not-yet-flushed log lines — the standard async trade-off. If specific audit logs must
> be guaranteed, put those on a synchronous logger/appender while the rest stay async.

## Persistent login
Form login issues a signed, HttpOnly `remember-me` cookie on **every** successful
login (`alwaysRemember`, 14-day validity), so sessions survive browser restarts
without the "Remember Me" checkbox. Configured in `WebSecurityConfig`.

## Background jobs

Site cloning (`/admin/site/cloneSiteAsync`) and language copies (`/admin/language/translateNow`,
and the copy queued when a language is added) run as durable background jobs on
[db-scheduler](https://github.com/kagkarlsson/db-scheduler). A queued job is a row in the
database, not a thread in one server's memory, so:

- **It survives restarts.** A job queued before a restart runs after it.
- **It works across servers.** Every server runs a small scheduler that claims due jobs with a
  row lock, so each job runs on exactly one server. If that server stops mid-job, its heartbeat
  stops and another server takes the job over within about two minutes.
- **It resumes.** A clone saves each of its 4 steps and a language copy saves each table, so a
  retry or a takeover continues from the last finished step.
- **It retries.** A failed attempt is retried after 5 s, then 10 s; after 3 attempts the job is
  marked `failed` with the error. Bad input fails at once.
- **Any server can report on it.** `GET /admin/site/clone/status/{jobId}` and
  `GET /admin/language/copy/status/{jobId}` return `queued`, `processing`, `retrying`,
  `completed` or `failed`, with progress, results and the last error.

The jobs use two tables, `scheduled_tasks` (the queue) and `background_jobs` (status), from the
`V2__background_jobs` migration. An install that has not run it gets them on startup. Finished
jobs are deleted after `htcms.jobs.retention-days`.

| Key | Default | What it does |
| :--- | :--- | :--- |
| `htcms.jobs.threads` | `2` | Jobs one server runs at the same time. |
| `htcms.jobs.polling-interval-seconds` | `5` | How often a server checks for due jobs. Jobs queued on a server start there at once. |
| `htcms.jobs.heartbeat-seconds` | `30` | Heartbeat of a running job. A job whose server missed 4 heartbeats is taken over. |
| `htcms.jobs.tries` | `3` | Attempts before a job is marked failed. |
| `htcms.jobs.retry-delay-seconds` | `5` | Wait before retry *n* is this × *n*. |
| `htcms.jobs.retention-days` | `7` | Days finished jobs are kept. |
| `htcms.admin.site-cloner.timeout-seconds` | `3600` | A clone still running this long after its first attempt fails. |

## Schema & seed
Schema/seed provisioning is handled by [`cms:install`](02-console-commands.md#cmsinstall).
Flyway ships in `core`, disabled by default; to run it on web startup instead:
```properties
spring.flyway.enabled=true
spring.flyway.baseline-on-migrate=true
```

See the [Configuration Reference](04-config-reference.md) for every key with types
and defaults.
