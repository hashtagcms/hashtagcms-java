# Configuration Reference

A comprehensive reference for every configuration key, grouped by the three property
files that mirror the PHP config. See [Configuration](03-configuration.md) for an
overview and how the files are loaded.

## `config/hashtagcms.properties`

Bound to `HashtagCmsProperties` (prefix `htcms.frontend`), mirroring PHP `hashtagcms.php` `info`.

| Key | Type | Default | Description |
| :--- | :--- | :--- | :--- |
| `htcms.frontend.site-name` | string | `Hashtag CMS` | Public site name. |
| `htcms.frontend.theme-assets-base` | string | `assets/fe` | Base folder of every theme's assets; a theme's folder is `<base>/<themes.directory>`. Themes themselves come from the themes table. |
| `htcms.frontend.version` | string | *(blank)* | Frontend asset cache-buster (env `FE_RESOURCE_VERSION`), added as `?v=`; blank adds nothing. |
| `htcms.frontend.site` | string | *(uuid)* | Default site context when the host maps to no site. |
| `htcms.frontend.platform` | string | `web` | Default platform. |
| `htcms.frontend.lang` | string | `en` | Default language iso code. |
| `htcms.frontend.store-id` | string | `1` | Default store id. |
| `htcms.frontend.media-path` | string | `/storage/media` | Public media base path. |
| `htcms.frontend.records-per-page` | long | `20` | Frontend listing page size. |
| `htcms.frontend.blog-per-page` | long | `10` | Blog listing page size. |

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
| `htcms.cache.enabled` | boolean | `false` | Master switch for internal caching. |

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
| `htcms.admin.prefix` | string | `/admin` | Admin path prefix (PHP `cmsInfo.base_path`). |
| `htcms.admin.default-page` | string | `dashboard` | Landing controller when none is given. |
| `htcms.admin.site_label` | string | `HashtagCMS - Admin` | Admin panel title. |
| `htcms.admin.app-url` | string | *(blank)* | Absolute app URL; blank = context-relative links. |
| `htcms.admin.version` | string | *(build id)* | Backend asset cache-buster (env `BE_RESOURCE_VERSION`), added as `?v=` to admin assets. |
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

`AdminProperties` additionally exposes the listing action config (`action-field-title`,
`action-as-ajax`, `action-icon-css`, `module-types`, `make-field-as-link`) with the
shipped defaults; override them under `htcms.admin.*` if needed.

---

## `config/hashtagcmsapi.properties`

Bound to `ApiProperties` (prefix `htcms.api`), mirroring PHP `hashtagcmsapi.php`.

| Key | Type | Default | Description |
| :--- | :--- | :--- | :--- |
| `htcms.api.route-prefix` | string | `api/hashtagcms` | Base path of every API route, as PHP's `route_prefix` (env `HTCMS_API_PREFIX`). Blank serves the API from the root. |
| `htcms.api.login-session` | string | `+ 1 year` | Login session lifetime. |
| `htcms.api.login-session-expiry-format` | string | `yyyy-MM-dd'T'HH:mm:ss.SSS'Z'` | Expiry timestamp format. |
| `htcms.api.cache.enabled` | boolean | `true` | API response caching master switch. |
| `htcms.api.cache.load-data-ttl` | long | `14400` | load-data cache TTL (seconds). |
| `htcms.api.cache.load-data-mobile-ttl` | long | `14400` | load-data (mobile) cache TTL (seconds). |
| `htcms.api.cache.load-config-ttl` | long | `14400` | load-config cache TTL (seconds). |
| `htcms.security.rate-limit.enabled` | boolean | `true` | Rate limiting on/off (`HTCMS_SECURITY_RATE_LIMIT_ENABLED`). |
| `htcms.security.rate-limit.login` | string | `10,1` | `requests,minutes` for login (frontend and API). |
| `htcms.security.rate-limit.register` | string | `5,1` | Registration. |
| `htcms.security.rate-limit.password-reset` | string | `5,1` | Password reset email and reset (frontend forms and the API's `password/forgot` and `password/reset`). |
| `htcms.security.rate-limit.contact` | string | `2,1` | Contact form. |
| `htcms.security.rate-limit.comment` | string | `5,1` | Posting a comment (API). |
| `htcms.security.rate-limit.newsletter` | string | `2,1` | Newsletter, subscribe and configure. |
| `htcms.security.rate-limit.profile` | string | `5,1` | Profile updates (frontend and API). |
| `htcms.security.rate-limit.kpi` | string | `100,1` | KPI / analytics publish. |
| `htcms.security.rate-limit.cache` | string | `60,1` | Cache-management calls (`private/cache/v1/*`). |

> **Note:** The API lives at the same paths as PHP's: `{route-prefix}/health-check`,
> `{route-prefix}/public/...`, `{route-prefix}/private/...` and `{route-prefix}/user/...`, with
> `api/hashtagcms` as the default prefix. `htcms.api.route-prefix` (env `HTCMS_API_PREFIX`) is the only
> setting for it. The prefix is normalized (leading slash added, trailing slashes trimmed) and applied to
> every API controller by `ApiWebConfig`. Other properties (cache TTLs) mirror the PHP config surface; rate limits are `htcms.security.rate-limit.*`.
