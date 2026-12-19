# Configuration

Domain configuration mirrors the PHP config files, expressed as Spring
properties. `application.properties` keeps infrastructure (datasource, Redis,
server, Flyway, jobs, storage, security, installer) and imports four grouped files from `config/`:

```properties
spring.config.import=classpath:config/hashtagcms.properties,\
  classpath:config/hashtagcmsadmin.properties,\
  classpath:config/hashtagcmsapi.properties,\
  classpath:config/hashtagcmslog.properties
```

Each file is backed by a typed `@ConfigurationProperties` class (registered via its
module's `@EnableConfigurationProperties`), so values are strongly typed and drive
behaviour rather than being read ad hoc.

| PHP config | Java file | Prefix | Typed binding |
|---|---|---|---|
| `config/hashtagcms.php` | `config/hashtagcms.properties` | `htcms.frontend.*` | `HashtagCmsProperties` |
| `config/hashtagcmsadmin.php` | `config/hashtagcmsadmin.properties` | `htcms.admin.*` | `AdminProperties` |
| `config/hashtagcmsapi.php` | `config/hashtagcmsapi.properties` | `htcms.api.*` | `ApiProperties` |
| `config/hashtagcmslog.php` | `config/hashtagcmslog.properties` | `htcms.log-export.*` | `LogExportProperties` |

## `hashtagcms.properties`
Core / frontend configuration (mirrors PHP `hashtagcms.php` `info`).
-   `htcms.frontend.site-name`: Public site name.
-   `htcms.frontend.theme-assets-base`: Base folder of every theme's assets (default `assets/fe`). Which theme a page uses, and so its template and asset folder, comes from the themes table (`directory`), per category.
-   `htcms.frontend.version`: Frontend asset cache-buster (env `FE_RESOURCE_VERSION`), added as `?v=` to theme assets and filled into `%{version}%`. Blank adds nothing.
-   `htcms.frontend.site`: Default site context used when the host matches no site's domain and isn't in `htcms.frontend.domains` (PHP `CONTEXT`).
-   `htcms.frontend.platform` / `htcms.frontend.lang` / `htcms.frontend.store-id`: Default platform, language, store.
-   `htcms.frontend.media-path`: Where uploaded files are served from (env `HTCMS_MEDIA_PATH`, default `/storage/media`). With S3, MinIO or GCS set it to the bucket's public URL plus `/media`.
-   `htcms.frontend.records-per-page` / `htcms.frontend.blog-per-page`: Listing and blog page sizes.
-   `htcms.frontend.domains`: `host=context` pairs (env `HTCMS_FRONTEND_DOMAINS`), PHP's `hashtagcms.domains`: one install serves many sites, and one site can answer on several hosts. Required for every host in `api` mode.
-   How a request finds its site (as PHP): (1) the site whose `domain` is the request's address; (2) the site whose domain is the host when the scheme, port and a leading `www.` are ignored; (3) the host in `htcms.frontend.domains` (matched the same way); (4) `htcms.frontend.site`; (5) when the install has only one site, that site, with a warning in the log. Otherwise the website answers 404 "No site matches this domain (<host>)".
-   `htcms.frontend.maintenance-html`: Body of the 503 page shown while a site's "Under maintenance" flag is on.
-   `htcms.frontend.public-routes.enabled` (default `true`): `false` leaves the frontend drawing pages only. The
    routes around them do not answer (their controllers are not made): `POST /register`, `/profile`, `/password/*`,
    the contact, newsletter and comment forms, `/analytics/publish` and `/kpi/publish`, the blog list and story pages
    (`/blog/latest`, `/blog/story/...`), `/sitemap.xml`, `/health` and, in `api` mode, `/cms/cache/clear`. The
    services behind them (`PasswordResetService`, the gateways, the load-data provider) stay available to call. For an
    app that keeps its own versions of these pages; the form sign-in (`POST /login`) is not affected.
-   Related keys in the same file: `htcms.frontend.data.*` (frontend data source: `database`, the default, or `api`; see [Headless Frontend](15-headless-frontend.md)), `htcms.admin.pagination.*`, `htcms.cache.enabled`, `htcms.datasources.*` ([Query Modules on Another Database](18-multiple-databases.md)).

## `hashtagcmsadmin.properties`
Controls the admin (backend panel) behaviour (mirrors PHP `hashtagcmsadmin.php` `cmsInfo`).
These feed the admin UI's `adminConfig` object (assembled by `AdminUiConfig`).
-   `htcms.admin.prefix`: Admin path prefix (`/admin`).
-   `htcms.admin.default-page`: Landing controller (`dashboard`).
-   `htcms.admin.site_label`: Admin panel title.
-   `htcms.admin.theme-base` / `htcms.admin.theme-folder`: Admin theme (`be` / `modern`). `theme-folder` is the single knob; `htcms.admin.theme`, `theme_assets`, `resource_dir` and `common_view_path` are derived from it and only need setting to override one path.
-   `htcms.admin.app-url`: Absolute app URL for link building (blank = context-relative).
-   `htcms.admin.version`: Backend asset cache-buster (env `BE_RESOURCE_VERSION`), added as `?v=` to admin assets.
-   `htcms.admin.show_delete_popup` / `htcms.admin.show_download_button`: Listing UI toggles.
-   `htcms.admin.permissions.*`: Permission cache tuning (`module-cache-ttl`, `cache-key-prefix`, `cache-ttl`) and `read-only-actions` (see [Admin Permissions](17-admin-permissions.md)).
-   `AdminProperties` also carries the listing action config (action column title, AJAX actions, action icon CSS, module types, link fields) — previously hardcoded, now editable.

## URL layout: context path and prefixes
Every URL is `<context path><prefix><route>`. All three parts are settings:

| Setting | Env var | Default (bundle) | Example |
|---|---|---|---|
| `server.servlet.context-path` | `SERVER_SERVLET_CONTEXT_PATH` | `/hashtag-cms` | `/` to serve from the root |
| `htcms.admin.prefix` | `HTCMS_ADMIN_PREFIX` | `/admin` | `/cms-admin` |
| `htcms.api.route-prefix` | `HTCMS_API_PREFIX` | `api/hashtagcms` (as PHP) | `api/v1` |

For example, `SERVER_SERVLET_CONTEXT_PATH=/` and `HTCMS_API_PREFIX=api/v1` give
`http://localhost:8082/`, `http://localhost:8082/admin/dashboard` and
`http://localhost:8082/api/v1/`. Links, redirects and asset URLs follow these values;
a root context never produces `//` links. The library modules don't set a context
path, so a consumer app keeps its own.

## `hashtagcmsapi.properties`
API-specific settings (mirrors PHP `hashtagcmsapi.php`).
-   `htcms.api.route-prefix`: Base path of every API route (`api/hashtagcms`, PHP `route_prefix`).
-   `htcms.api.login-session`: Login session lifetime (e.g. `+ 1 year`).
-   `htcms.api.cache.*`: API response caching (`enabled`, `load-data-ttl`, `load-data-mobile-ttl`, `load-config-ttl`).
-   `htcms.api.internal-key` (env `HTCMS_API_INTERNAL_KEY`): Shared secret with a frontend in `api` mode (see [Headless Frontend](15-headless-frontend.md#the-internal-key-in-api-mode)).
-   `htcms.api.etag.enabled` (env `HTCMS_API_ETAG`, default `true`): GET/HEAD answers carry an `ETag` made from the
    body; a request with a matching `If-None-Match` gets `304 Not Modified` with no body (PHP's `Etag` middleware).
-   `htcms.api.routes.enabled` (env `HTCMS_API_ROUTES_ENABLED`, default `true`): `false` publishes no API: no route
    under the prefix answers, the private cache API included. The module's services and the in-process load-data
    provider and gateways stay, so a website in `database` mode still draws its pages.
-   `htcms.security.rate-limit.*`: Per-endpoint rate limits as `requests,minutes` (see the [Configuration Reference](04-config-reference.md)).
    Only the library's own routes are counted, by their exact paths: the frontend's (`POST /login`, `/register`, ...),
    the admin panel's sign-in and password routes under `htcms.admin.prefix`, and the API's under
    `htcms.api.route-prefix`. An app's own `/my/login` or `/account/contact` is never limited, and a route group that
    is switched off is not limited either.

## Media & File Storage (Pluggable Drivers)
HashtagCMS Java has pluggable file storage (`htcms.storage.*`) supporting local disk, Amazon S3 / MinIO, and Google Cloud Storage (GCS).
- `htcms.storage.driver`: `local` (default) \| `s3` \| `minio` \| `gcs`.
- `htcms.storage.local.upload-dir`: Filesystem directory for uploads (`uploads`).
- `htcms.storage.local.base-url`: Web prefix (`/uploads`). Mapped automatically to Spring MVC static resource handlers.
- `htcms.storage.s3.bucket` / `region` / `access-key` / `secret-key` / `endpoint`: S3 / MinIO connection properties.
- `htcms.storage.s3.path-style-access`: Set `true` for MinIO or custom path-style endpoints.
- `htcms.storage.s3.public-url-base`: Optional CDN / distribution base URL (e.g. `https://cdn.example.com`).
- `htcms.storage.gcs.bucket` / `access-key` / `secret-key` / `public-url-base`: Google Cloud Storage connection properties.
- `htcms.storage.allowed-extensions`: Comma-separated upload extensions. Blank allows images, audio and video, office documents, PDF, text/CSV, zip and fonts; HTML, SVG, JavaScript and other types a browser would run are never allowed by default.

With the `local` driver, keep `uploads/` on a disk that survives a redeploy (the Docker setup mounts the
`hashtagcms-uploads` volume there).

## Your settings: `config/application.properties`
Every key has a default inside the jar, so HashtagCMS runs with no settings file at all. To change a key,
the standard Spring Boot way applies. Highest first:

1. **Command line**: `java -jar app.jar --server.port=9090`.
2. **Environment variables**, the usual way on servers and in Docker. The name is the key in upper case,
   with `.` as `_` and the dashes dropped (`spring.datasource.password` becomes `SPRING_DATASOURCE_PASSWORD`,
   `htcms.admin.site-label` becomes `HTCMS_ADMIN_SITELABEL`). The shipped files also name a short variable for
   some keys, for example `HTCMS_API_PREFIX` or `REDIS_ENABLED`.
3. **`config/application.properties`**: your file, next to the jar (the project folder for the bundle). Copy
   [`config/application.properties.example`](../config/application.properties.example), which lists the common
   keys with their defaults, and uncomment what you change. Git ignores the copy.
4. **The defaults** in the jar.

```properties
# config/application.properties
spring.datasource.url=jdbc:mysql://localhost:3306/mycms
spring.datasource.username=mycms
spring.datasource.password=secret
server.port=8080
```

Spring Boot reads `config/application.properties` from the folder the app starts in; `./htcms`
points Java at the project's `config/` folder, so they read it from any folder. A file elsewhere works with
`--spring.config.additional-location=/etc/hashtagcms/`. HashtagCMS does not read a `.env` file.

Redis is optional and off by default (`REDIS_ENABLED=false`): the cache is then in memory (Caffeine, at most
`htcms.cache.max-entries` entries per cache, each expiring after its TTL) and nothing connects to Redis. Both
memory and Redis use the same TTLs: `htcms.api.cache.load-data-ttl` for page and module data,
`htcms.api.cache.load-config-ttl` for site configs, `htcms.cache.ttl` for the rest. Only the request parameters a
UrlService module reads (its data_key_map keys) make a separate page entry; `?utm=...` and other parameters share it. With `REDIS_ENABLED=true`, a Redis that is down or unreachable does not take the site down: startup logs an
error naming the host and port, pages are served without the cache (a warning at most once a minute), and Redis
calls give up after 2 seconds (`spring.data.redis.connect-timeout` / `spring.data.redis.timeout`). Jobs queued with
`htcms.jobs.driver=redis` wait until Redis is back.

## Database

- **Supported:** MySQL 8, MariaDB 10.6+, PostgreSQL 13+ and SQLite. The JDBC URL picks the driver, the
  Hibernate dialect and the migration folder (`db/hashtagcms/mysql`, `postgresql` or `sqlite`); all four
  drivers ship in `hashtagcms-core`. SQLite is for one server (a demo, local work or a small site); see
  [Running Without a Database Server](09-running-without-a-database.md#sqlite--a-single-file-database).
- **Defaults:** `jdbc:mysql://localhost:3306/hashtagcms`, user `root`, no password. Change them with
  `spring.datasource.url`, `username` and `password` in `config/application.properties`, or the environment
  variables `SPRING_DATASOURCE_*` (or the shorter `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`).
- **No session held open while a page is drawn:** `spring.jpa.open-in-view=false` (env
  `SPRING_JPA_OPEN_IN_VIEW`). Each request gives its connection back as soon as the controller is done,
  and pages load what they show in the controller or service. If you add a template that reads a lazy
  relation, load it in your controller; turning the setting back on works too, but holds a connection
  for the whole request.
- **PostgreSQL:** HashtagCMS adds `stringtype=unspecified` to the URL (unless the URL sets `stringtype`),
  so values bound as strings (dates and numbers from forms) convert as on MySQL. Turn it off with
  `htcms.db.postgres-untyped-strings=false`.
- **A PostgreSQL database made by HashtagCMS PHP:** works as is, sharing the tables with the PHP admin. Laravel
  makes the festival flags (`autoplay`, `loop`, `hover`, `controls`, `hide_on_complete`) real `boolean` columns
  where the library's own migrations make `smallint`; since 1.0.1 the festival entity reads and writes both
  (`FlagType`), so saving a festival no longer fails with "column autoplay is of type boolean". To keep the
  website's sessions apart from PHP's, see `htcms.session.table` in
  [Sessions on several servers](#sessions-on-several-servers).
- **More databases for Query modules:** `htcms.datasources.<name>.*`, see
  [Query Modules on Another Database](18-multiple-databases.md).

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

**Secrets are never resolved.** These values end up in public responses, so a key that
names a secret or a connection setting is refused and treated as unset (its fallback is
used, or the token stays as it is): any key with a part such as `password`, `secret`,
`token`, `key`, `credential`, `private`, `user` or `username`, and everything under
`spring.datasource`, `htcms.datasources`, `spring.mail`, `spring.data.redis`,
`htcms.security`, `htcms.api.internal*` and similar. To narrow it further, set
`htcms.placeholders.allowed-prefixes` (comma separated, for example `services.,cdn.`):
then only keys under those prefixes resolve.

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

### External log shipping

Like PHP's `config/hashtagcmslog.php`, the log can also be sent to Graylog (GELF over TCP or UDP) or to
Last9 or any OTLP/HTTP logs endpoint. It is off by default and does not change the normal log output.

| Key | Env | Default | What it does |
| :--- | :--- | :--- | :--- |
| `htcms.log-export.enabled` | `HTCMS_LOG_EXPORT_ENABLED` | `false` | Master switch. |
| `htcms.log-export.driver` | `HTCMS_LOG_EXPORT_DRIVER` | `none` | `none`, `graylog` or `last9`. |
| `htcms.log-export.min-level` | `HTCMS_LOG_EXPORT_MIN_LEVEL` | `error` | Lowest level sent: `debug`, `info`, `notice`, `warning`, `error`, `critical`, `alert`, `emergency`. |
| `htcms.log-export.async` | `HTCMS_LOG_EXPORT_ASYNC` | `true` | Send from a background thread; when its buffer is full, entries are dropped rather than blocking. |
| `htcms.log-export.queue-capacity` | `HTCMS_LOG_EXPORT_QUEUE_CAPACITY` | `1000` | Size of that buffer. |
| `htcms.log-export.app` / `env` | `HTCMS_LOG_EXPORT_ENV` | app name / `production` | Labels sent with each entry. |
| `htcms.log-export.redact-keys` | | `password,…,refresh_token` | Context keys replaced with `[REDACTED]`. |
| `htcms.log-export.graylog.host` / `port` / `protocol` | `GRAYLOG_HOST`, `GRAYLOG_PORT`, `GRAYLOG_PROTOCOL` | — / `12201` / `tcp` | Graylog server. |
| `htcms.log-export.last9.endpoint` | `LAST9_OTLP_ENDPOINT` | | e.g. `https://otlp.last9.io/v1/logs`. |
| `htcms.log-export.last9.auth-header` / `auth-value` | `LAST9_AUTH_HEADER`, `LAST9_AUTH_VALUE` | `Authorization` / — | Auth header sent to it. |
| `htcms.log-export.last9.timeout` | `LAST9_TIMEOUT` | `2` | Seconds per request. |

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
When the visitor ticks **Remember Me** on the login form (field `remember`), form login issues a
signed, HttpOnly `remember-me` cookie valid for 14 days, so the session survives a browser restart.
Without the tick, sign-in lasts as long as the session. The cookie is signed with
`htcms.security.remember-me-key` (env `REMEMBER_ME_KEY`): set it in production (for example
`openssl rand -base64 32`). Unset, a key is generated at each start, so remember-me cookies stop working
after a restart. Remember-me is off in `api` mode ([Headless Frontend](15-headless-frontend.md#sign-in-in-api-mode)).

**Log out other devices.** A signed-in user can end every other sign-in they have: the button is on the admin
dashboard (`POST <admin prefix>/logout-other-devices`) and on the website's profile page
(`POST /profile/logout-other-devices`). It deletes the user's other sessions and gives them a new
`users.remember_token`, which every remember-me cookie is signed with, so no other browser can sign straight back
in. The browser that asked stays signed in (its remember-me cookie is re-issued). API tokens are not touched. With
`htcms.session.store=memory` only sessions on the same server are ended; their remember-me cookies stop working on
every server. Not available in `api` mode, which has no user store of its own.
Configured in `WebSecurityConfig`.

## Sessions on several servers
Sessions are kept in the database by default, as in Laravel (`htcms.session.store=database`, env
`HTCMS_SESSION_STORE`), so one server or many behind one address work the same way with nothing to set up. In
memory instead, a visitor's next request could reach a server that has never seen their session: they would look
signed out, and an admin save would fail its CSRF check. The two stores:

- **Sessions in the database (default):** `htcms.session.store=database`. Every server
  reads and writes the same rows of the `sessions` table, the table PHP uses (`id`, `user_id`, `ip_address`,
  `user_agent`, `payload`, `last_activity`), so no new table and no Redis is needed. A row is written only when
  the session changes, otherwise `last_activity` moves forward at most once a minute. Signing out deletes the
  row, so it ends on every server. Each server deletes expired rows every 10 minutes. The idle timeout is
  `server.servlet.session.timeout` (default 30 minutes) and the cookie keeps its usual name
  (`server.servlet.session.cookie.name`, default `JSESSIONID`). Session values must be `Serializable`; one that
  isn't is left out of the row and logged once. Java and PHP can't read each other's session rows. Before the
  CMS is installed the table doesn't exist yet, so the web installer's session is kept in memory and moves into
  the table once it's there. Because sessions live in the table, people stay signed in when the app restarts
  or is redeployed. After an upgrade that changes a class stored in the session, an old row may no longer be
  readable: it is deleted (with a warning in the log) and that visitor simply signs in again.
- **Another table, another pool:** `htcms.session.table` (env `HTCMS_SESSION_TABLE`, default `sessions`) names
  the table, for a website that should not share PHP's `sessions` table (with the same columns; a plain table name
  only). Sessions are written through the app's DataSource, unless the app declares a DataSource bean named
  `htcmsSessionDataSource`: then through that one. This lets a website whose main pool is read-only (a database
  user that may only `SELECT`) keep its sessions with a second, small pool whose user may write only that table:

  ```java
  @Bean(name = "htcmsSessionDataSource", defaultCandidate = false) // never injected as "the" DataSource
  DataSource htcmsSessionDataSource() {
      HikariDataSource ds = new HikariDataSource();
      ds.setJdbcUrl("jdbc:postgresql://db/cms");
      ds.setUsername("site_sessions");   // GRANT SELECT, INSERT, UPDATE, DELETE ON site_sessions
      ds.setPassword(System.getenv("SESSION_DB_PASSWORD"));
      ds.setMaximumPoolSize(3);
      return ds;
  }
  ```

  `defaultCandidate = false` keeps Spring Boot's own DataSource (from `spring.datasource.*`) in place and keeps
  JPA on it.
- **Sessions in memory:** `htcms.session.store=memory`, each server's own memory. Fine for one server; with
  several, turn on sticky sessions on the load balancer. A website in `api` mode has no database, so it always
  keeps sessions in memory (setting `database` there stops startup with this advice).

Either way, also set the same `htcms.security.remember-me-key` on every server, turn on Redis
(`REDIS_ENABLED=true`) so an admin save clears the cache on every server, and keep uploads on shared storage
(S3, MinIO, GCS or a shared volume, see [Media & File Storage](#media--file-storage-pluggable-drivers)).

## Health checks
For Docker, Kubernetes or a load balancer (Spring Boot Actuator; only `health` is exposed, without details):

| URL | Answers 200 when | Use it for |
| :--- | :--- | :--- |
| `/actuator/health/liveness` | the app is running | restart checks (Kubernetes `livenessProbe`) |
| `/actuator/health/readiness` | the app has started and its database answers (503 while the database is down) | sending traffic (`readinessProbe`, load balancer) |
| `/actuator/health` | everything above, plus Redis when it's on | an overall view |
| `/health` | the app is running (plain text `Health check OK`); not there with `htcms.frontend.public-routes.enabled=false` | simple checks, as before |

All of them answer before install too, and sit under the context path (`/hashtag-cms/actuator/health/...` when
`server.servlet.context-path=/hashtag-cms`). A website in `api` mode has no database, so its readiness is just
"started". Standard `management.*` keys change it, for example `management.endpoint.health.group.readiness.include`.

## Password reset mail
The frontend's password reset and the API's `password/forgot` mail a link
`<base>/password/reset/<token>?email=<email>`:

| Key | Env | Default | What it does |
| :--- | :--- | :--- | :--- |
| `htcms.security.password-reset.base-url` | `HTCMS_SECURITY_PASSWORD_RESET_BASE_URL` | *(blank)* | Public site URL including the context path. **Required in production**: when blank, links are sent only for requests to localhost, because the `Host` header can't be trusted. |
| `htcms.security.password-reset.expire-minutes` | `HTCMS_SECURITY_PASSWORD_RESET_EXPIRE_MINUTES` | `60` | How long a link works. |
| `htcms.security.password-reset.from` | `HTCMS_SECURITY_PASSWORD_RESET_FROM` | `no-reply@hashtagcms.local` | Sender address. |
| `htcms.mail.sendmail-path` | | `/usr/sbin/sendmail` | Used when no SMTP server is set up, or SMTP fails. |
| `htcms.mail.async` | `HTCMS_MAIL_ASYNC` | `true` | Send after the response instead of during it. |

Set `spring.mail.*` (env `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT`, `SPRING_MAIL_USERNAME`,
`SPRING_MAIL_PASSWORD`, ...) to send over SMTP. The reset form and the API always give the same
answer, so they don't show which emails are registered.

## Background jobs

Site cloning (`/admin/site/cloneSiteAsync`) and language copies (`/admin/language/translateNow`,
and the copy queued when a language is added) run as durable background jobs. Where they wait is
set with `htcms.jobs.driver` (env `HTCMS_JOBS_DRIVER`, PHP's `QUEUE_CONNECTION`):

| Driver | Where jobs wait | Needs |
| :--- | :--- | :--- |
| `database` (default) | `scheduled_tasks` in the CMS database, run by [db-scheduler](https://github.com/kagkarlsson/db-scheduler) | nothing more |
| `redis` | a Redis list (`htcms:jobs`, with `:delayed` and `:reserved` sets, like Laravel) | `REDIS_ENABLED=true` and `spring.data.redis.*` |
| `sqs` | an Amazon SQS queue, or an SQS-compatible one (ElasticMQ, LocalStack) | `HTCMS_JOBS_SQS_QUEUE_URL`, `AWS_ACCESS_KEY_ID`, `AWS_SECRET_ACCESS_KEY` |
| `sync` | nowhere: the job runs at once in the request that queued it | nothing (development only) |

Status, progress and retries live in `background_jobs` with every driver, and a job whose server
stops is handed out again when its lease (`heartbeat-seconds` × 4) runs out. A server with
`htcms.jobs.consume=false` only queues jobs and leaves running them to the others, so you can keep
job work off the servers that answer visitors. With the default driver, a queued job is a row in the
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

The jobs use two tables, `scheduled_tasks` (the queue) and `background_jobs` (status), created by
the CMS baseline migration (`V1__baseline.sql`). Finished jobs are deleted after `htcms.jobs.retention-days`.

| Key | Default | What it does |
| :--- | :--- | :--- |
| `htcms.jobs.driver` | `database` | `database`, `redis`, `sqs` or `sync` (see above). |
| `htcms.jobs.consume` | `true` | `false`: this server queues jobs but never runs them. |
| `htcms.jobs.redis.queue` | `htcms:jobs` | Redis key of the queue. |
| `htcms.jobs.sqs.queue-url` | | SQS queue URL. The region is read from it when `htcms.jobs.sqs.region` is blank. |
| `htcms.jobs.sqs.access-key` / `secret-key` / `session-token` | `AWS_*` env | SQS credentials. |
| `htcms.jobs.sqs.endpoint` | queue URL's host | Another endpoint, e.g. a local ElasticMQ. |
| `htcms.jobs.sqs.wait-seconds` | `20` | Long-poll wait for new messages (0 to 20). |
| `htcms.jobs.threads` | `2` | Jobs one server runs at the same time. |
| `htcms.jobs.polling-interval-seconds` | `5` | How often a server checks for due jobs. Jobs queued on a server start there at once. |
| `htcms.jobs.heartbeat-seconds` | `30` | Heartbeat of a running job. A job whose server missed 4 heartbeats is taken over. |
| `htcms.jobs.tries` | `3` | Attempts before a job is marked failed. |
| `htcms.jobs.retry-delay-seconds` | `5` | Wait before retry *n* is this × *n*. |
| `htcms.jobs.retention-days` | `7` | Days finished jobs are kept. |
| `htcms.admin.site-cloner.timeout-seconds` | `3600` | A clone still running this long after its first attempt fails. |

For a quick start no queue server is needed: the `database` driver uses the CMS database. Use `redis` or
`sqs` when you already run one and want job traffic out of the database, and `sync` only on a
development machine (the request that queues a job waits for it).

## Threads and parallel work

Requests run on Java 21 virtual threads, and work that doesn't depend on each other runs at the same time.
Every parallel task gets the request's context (the request, the session's site and language, the locale
and the signed-in user), so it behaves as if it ran in the request itself.

| Key | Env | Default | What it does |
| :--- | :--- | :--- | :--- |
| `spring.threads.virtual.enabled` | `SPRING_THREADS_VIRTUAL_ENABLED` | `true` | Requests and HashtagCMS's own tasks run on virtual threads. HashtagCMS sets it for apps built on the modules too. `false` goes back to platform threads. |
| `htcms.executor.threads` | `HTCMS_EXECUTOR_THREADS` | `8` | How many page modules load at once, across the whole server. |
| `htcms.executor.virtual` | | same as `spring.threads.virtual.enabled` | `false` loads modules on a fixed pool of platform threads instead. |
| `htcms.data.parallel` | `HTCMS_DATA_PARALLEL` | `true` | Site clone and `cms:exportdata` work on several tables at once. Never on SQLite, which allows one writer. |
| `htcms.data.parallel-tasks` | `HTCMS_DATA_PARALLEL_TASKS` | `4` | Tables handled at the same time. |
| `htcms.cache.warmup.enabled` | `HTCMS_CACHE_WARMUP_ENABLED` | `false` | At startup, load the site config and home page of every site, language and platform in the background, so the first visitors hit a warm cache. Does nothing when `htcms.cache.enabled=false`. |
| `htcms.cache.warmup.parallel-tasks` | `HTCMS_CACHE_WARMUP_PARALLEL_TASKS` | `4` | Pages warmed at the same time. |
| `htcms.mail.async` | `HTCMS_MAIL_ASYNC` | `true` | Password reset mail is sent after the response, so the form answers at once. |

In `api` mode the frontend asks the API for the site config and the page data at the same time.

## Schema & seed
Schema/seed provisioning is handled by [`cms:install`](02-console-commands.md#cmsinstall) (the bundle, or
`java -jar my-app.jar cms:install` in an app built on the modules) or the bundle's web installer (`/install`).
The CMS migrations live in `classpath:db/hashtagcms/<mysql|postgresql|sqlite>` and are recorded in their own table,
`htcms_schema_history`, apart from your app's Flyway (`db/migration`, `flyway_schema_history`). To apply new CMS
migrations each time the app starts:
```properties
htcms.db.migrate=true    # env HTCMS_DB_MIGRATE
```
It creates and updates tables only; the CMS data and the first admin come from `cms:install`.

See the [Configuration Reference](04-config-reference.md) for every key with types
and defaults.
