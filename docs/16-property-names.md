# Property Names: One `htcms.` Prefix

> **Status: agreed, not implemented yet.** Every HashtagCMS setting moves under the
> `htcms.` prefix. HashtagCMS Java has not been released publicly yet, so this is a clean
> rename: the old names are removed, not kept as aliases.

## Why

Today HashtagCMS settings use five prefix styles: `htcms.`, `cms.`, `hashtagcms.`,
`hashtagcmsapi.`, and keys with no prefix at all. This causes three problems:

- **One area is split across prefixes.** The admin URL is `cms.admin.prefix`, while
  everything else for the admin is under `htcms.admin.*`.
- **One setting has several names.** The API prefix is read under six names.
- **Some keys have no prefix.** Keys like `cache.enabled` and `pagination.*` can clash
  with other libraries in a consumer app.

## The rules

1. **Every HashtagCMS key starts with `htcms.`**, followed by one section per area,
   named after the module or feature.
2. **Keys already under `htcms.` keep their names.** The one exception is `htcms.fe.*`,
   which becomes `htcms.frontend.*` so it sits next to `htcms.admin.*` and `htcms.api.*`.
3. **`cms.<anything>` becomes `htcms.<anything>`**, with the same suffix.
4. **Unprefixed keys get an explicit home.** See the table below.
5. **Kebab case everywhere:** `media-path`, not `media_path` or `mediaPath`.
6. **Spring's own keys are not touched:** `spring.*`, `server.*`, `logging.*`.

## Sections

| Section | Covers |
|---|---|
| `htcms.frontend.*` | Theme, site, lang, platform, assets, domains, blog, data mode (`htcms.frontend.data.*`) |
| `htcms.admin.*` | Admin UI, URL prefix, permissions, pagination, site cloner |
| `htcms.api.*` | URL prefix, internal key, login session, response cache, mobile client versions |
| `htcms.security.*` | Registration, password reset, bcrypt, rate limits |
| `htcms.cache.*` | The cache switch, the default cache config, the cache key environment |
| `htcms.storage.*` | Upload driver and buckets (unchanged) |
| `htcms.jobs.*` | Background jobs |
| `htcms.log-export.*` | Graylog and Last9 log shipping |
| `htcms.analytics.*` | Analytics buffer |
| `htcms.installer.*` | Browser installer (unchanged) |
| `htcms.upgrade.*` | `cms:upgrade` |
| `htcms.http-client.*` | Outgoing HTTP client timeouts and pool |
| `htcms.resilience.*` | Circuit breaker and retry |
| `htcms.executor.*` | Background thread pool |
| `htcms.redis.*`, `htcms.db.*` | Unchanged |

## Old name to new name (old names are removed)

### Frontend

| Old | New |
|---|---|
| `htcms.fe.*` (all 16 keys) | `htcms.frontend.*` (same suffix, e.g. `htcms.frontend.domains`) |
| `cms.frontend.data.mode` | `htcms.frontend.data.mode` |
| `cms.frontend.data.api-base-url` | `htcms.frontend.data.api-base-url` |
| `cms.frontend.data.internal-key` | `htcms.api.internal-key`: one key, read by the API and by a frontend in `api` mode |
| `hashtagcms.redirect-with-message-design.*` | `htcms.frontend.redirect-with-message-design.*` |
| *(new)* | `htcms.frontend.data.config-cache-ttl`, `htcms.frontend.data.data-cache-ttl` |

### Admin

| Old | New |
|---|---|
| `htcms.admin.*` | Unchanged |
| `htcms.admin.media_path` | `htcms.admin.media-path` |
| `cms.admin.prefix` | `htcms.admin.prefix` |
| `app.url` | `htcms.admin.app-url` |
| `pagination.items-per-page`, `pagination.prev-sign`, `pagination.next-sign` | `htcms.admin.pagination.*` |
| `cms.site-cloner.timeout-seconds` | `htcms.admin.site-cloner.timeout-seconds` |

### API

| Old | New |
|---|---|
| `cms.api.prefix` | `htcms.api.prefix` |
| `cms.api.route-prefix`, `cms.api.routePrefix`, `hashtagcmsapi.route-prefix`, `hashtagcmsapi.route_prefix`, env `HASHTAGCMS_API_PREFIX` | `htcms.api.route-prefix` |
| `cms.api.login-session`, `cms.api.login-session-expiry-format` | `htcms.api.login-session`, `htcms.api.login-session-expiry-format` |
| `cms.api.cache.*` | `htcms.api.cache.*` |
| `htcms.api.internal-key` | Unchanged |
| `base.android.version`, `base.ios.version` | `htcms.api.client-version.android`, `htcms.api.client-version.ios` |

### Security

| Old | New |
|---|---|
| `htcms.security.*` | Unchanged |
| `cms.security.registration-enabled` | `htcms.security.registration-enabled` |
| `cms.security.rate-limit.*` | `htcms.security.rate-limit.*` |

### Cache, jobs, logs and the rest

| Old | New |
|---|---|
| `cache.enabled` | `htcms.cache.enabled` |
| `disable.default.cache.config` | `htcms.cache.disable-default-config` |
| `prop.env` | `htcms.cache.key-env` (environment name used in cache keys) |
| `cms.jobs.*` | `htcms.jobs.*` |
| `cms.log-export.*` | `htcms.log-export.*` |
| `cms.analytics.flush-interval-seconds` | `htcms.analytics.flush-interval-seconds` |
| `cms.upgrade.repository` | `htcms.upgrade.repository` |
| `http-client.config.*` | `htcms.http-client.*` |
| `resilience4j.config.*` | `htcms.resilience.*` |
| `executor.service.thread.size` | `htcms.executor.threads` |
| `dist.dir.path` | Removed: set in `application.properties` but not read anywhere |
| `cms.consumer.custom-provider.enabled` | Not a HashtagCMS setting. It belongs to the example consumer app and stays there |

## No aliases

The rename happens before the first public release, so the old names are dropped.

- **Code.** The code reads only the new names. The fallbacks that read several names
  for one setting are removed: for example, `ApiWebConfig` no longer checks
  `cms.api.routePrefix`, `hashtagcmsapi.*` or `HASHTAGCMS_API_PREFIX`.
- **Environment variables.** HashtagCMS variables follow the new keys, using Spring's
  standard mapping: `htcms.frontend.data.mode` is set with `HTCMS_FRONTEND_DATA_MODE`,
  and `htcms.api.prefix` with `HTCMS_API_PREFIX`. Placeholders such as
  `${CMS_FRONTEND_DATA_MODE:...}` and `${CMS_LOG_EXPORT_ENABLED:...}` are removed from the
  shipped files.
- **Other places that use the names** are updated in the same step:
  - the `./cms` and `./htcms` launchers and the `.env` writer used by
    `cms:setup-standalone`
  - `docker-compose.yml` and the `Dockerfile`
  - tests, the testkit and the example consumer app
  - every doc page
- **Exception:** variables that follow a vendor's convention stay as they are: `AWS_*`, `GCS_*`,
  `GRAYLOG_*`, `LAST9_*`, `APP_URL`, `REDIS_ENABLED`, `FE_RESOURCE_VERSION`,
  `BE_RESOURCE_VERSION`.

## Where they live

The shipped files keep their split, and each one uses only the new names:

| File | Sections |
|---|---|
| `config/hashtagcms.properties` | `htcms.frontend.*`, `htcms.cache.*` |
| `config/hashtagcmsadmin.properties` | `htcms.admin.*` |
| `config/hashtagcmsapi.properties` | `htcms.api.*` |
| `config/hashtagcmslog.properties` | `htcms.log-export.*` |
| `application.properties` | Spring keys, plus `htcms.storage.*`, `htcms.security.*`, `htcms.installer.*`, `htcms.redis.*` |

Override any of them in `config/application.properties` next to the jar, with an
environment variable, or with a `--htcms....=` command-line argument.

## See also

- [Configuration Reference](04-config-reference.md): updated with the new names when this is implemented.
- [Headless Frontend](15-headless-frontend.md): the first feature that uses the new names.
