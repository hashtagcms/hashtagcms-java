# Configuration Reference

A comprehensive reference for every configuration key, grouped by the three property
files that mirror the PHP config. See [Configuration](03-configuration.md) for an
overview and how the files are loaded.

## `config/hashtagcms.properties`

Bound to `HashtagCmsProperties` (prefix `htcms.fe`), mirroring PHP `hashtagcms.php` `info`.

| Key | Type | Default | Description |
| :--- | :--- | :--- | :--- |
| `htcms.fe.site-name` | string | `Hashtag CMS` | Public site name. |
| `htcms.fe.theme-assets-base` | string | `assets/fe` | Base folder of every theme's assets; a theme's folder is `<base>/<themes.directory>`. Themes themselves come from the themes table. |
| `htcms.fe.version` | string | *(blank)* | Frontend asset cache-buster (env `FE_RESOURCE_VERSION`), added as `?v=`; blank adds nothing. |
| `htcms.fe.site` | string | *(uuid)* | Default site context when the host maps to no site. |
| `htcms.fe.platform` | string | `web` | Default platform. |
| `htcms.fe.lang` | string | `en` | Default language iso code. |
| `htcms.fe.store-id` | string | `1` | Default store id. |
| `htcms.fe.media-path` | string | `/storage/media` | Public media base path. |
| `htcms.fe.records-per-page` | long | `20` | Frontend listing page size. |
| `htcms.fe.blog-per-page` | long | `10` | Blog listing page size. |

**Related keys** (same file, existing prefixes):

| Key | Type | Default | Description |
| :--- | :--- | :--- | :--- |
| `cms.frontend.data.mode` | string | `local` | Frontend data source: `local` (in-process) or `remote` (HTTP API). |
| `cms.frontend.data.api-base-url` | string | *(url)* | Remote API base URL (remote mode). |
| `app.url` | string | *(url)* | Application URL. |
| `pagination.items-per-page` | long | `20` | Global pagination limit. |
| `pagination.prev-sign` / `pagination.next-sign` | string | `<<` / `>>` | Paginator labels. |
| `cache.enabled` | boolean | `false` | Master switch for internal caching. |

---

## `config/hashtagcmsadmin.properties`

Bound to `AdminProperties` (prefix `htcms.admin`), mirroring PHP `hashtagcmsadmin.php` `cmsInfo`.

| Key | Type | Default | Description |
| :--- | :--- | :--- | :--- |
| `cms.admin.prefix` | string | `/admin` | Admin path prefix (PHP `cmsInfo.base_path`). |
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
| `htcms.admin.media_path` | string | `/storage/media` | Media base path. |
| `htcms.admin.show_delete_popup` | boolean | `true` | Confirm before delete (with "Don't ask again" for the rest of the browser session). |
| `htcms.admin.show_download_button` | boolean | `true` | Show the listing download button. |
| `htcms.admin.records-per-page` | long | `20` | Listing page size. |
| `htcms.admin.permissions.module-cache-ttl` | long | `86400` | Permission module cache TTL (seconds). |
| `htcms.admin.permissions.cache-key-prefix` | string | `cms_permissions_` | Permission cache key prefix. |
| `htcms.admin.permissions.cache-ttl` | long | `0` | Permission cache TTL (seconds); `0` = off. |

`AdminProperties` additionally exposes the listing action config (`action-field-title`,
`action-as-ajax`, `action-icon-css`, `module-types`, `make-field-as-link`) with the
shipped defaults; override them under `htcms.admin.*` if needed.

---

## `config/hashtagcmsapi.properties`

Bound to `ApiProperties` (prefix `cms.api`), mirroring PHP `hashtagcmsapi.php`.

| Key | Type | Default | Description |
| :--- | :--- | :--- | :--- |
| `cms.api.prefix` | string | `/api` | Spring MVC path prefix for API controllers. |
| `cms.api.route-prefix` | string | `api/hashtagcms` | Base prefix for API routes (PHP `route_prefix`). |
| `cms.api.login-session` | string | `+ 1 year` | Login session lifetime. |
| `cms.api.login-session-expiry-format` | string | `yyyy-MM-dd'T'HH:mm:ss.SSS'Z'` | Expiry timestamp format. |
| `cms.api.cache.enabled` | boolean | `true` | API response caching master switch. |
| `cms.api.cache.load-data-ttl` | long | `14400` | load-data cache TTL (seconds). |
| `cms.api.cache.load-data-mobile-ttl` | long | `14400` | load-data (mobile) cache TTL (seconds). |
| `cms.api.cache.load-config-ttl` | long | `14400` | load-config cache TTL (seconds). |
| `cms.security.rate-limit.enabled` | boolean | `true` | Rate limiting on/off (`CMS_SECURITY_RATE_LIMIT_ENABLED`). |
| `cms.security.rate-limit.login` | string | `10,1` | `requests,minutes` for login (frontend and API). |
| `cms.security.rate-limit.register` | string | `5,1` | Registration. |
| `cms.security.rate-limit.password-reset` | string | `3,1` | Password reset email and reset. |
| `cms.security.rate-limit.contact` | string | `2,1` | Contact form. |
| `cms.security.rate-limit.newsletter` | string | `2,1` | Newsletter, subscribe and configure. |
| `cms.security.rate-limit.profile` | string | `5,1` | Profile updates (frontend and API). |
| `cms.security.rate-limit.kpi` | string | `100,1` | KPI / analytics publish. |
| `cms.security.rate-limit.cache` | string | `30,1` | Cache-management calls, GET or POST. |

> **Note:** The API path prefix is actively wired via `ApiWebConfig`. You can configure it using
> `cms.api.prefix` (e.g. `/api`), `cms.api.route-prefix` (e.g. `api/hashtagcms`), PHP config key
> `hashtagcmsapi.route_prefix`, or environment variable `HASHTAGCMS_API_PREFIX`. Prefixes are
> automatically normalized (leading slash ensured, trailing slashes trimmed) and dynamically applied
> across all API endpoints. Other properties (cache TTLs) mirror the PHP config surface; rate limits are `cms.security.rate-limit.*`.
