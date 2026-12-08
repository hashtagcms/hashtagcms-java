# Frontend Rendering — How a Page Is Built

This document explains, step by step, how the HashtagCMS Java frontend turns a browser
URL into a fully rendered HTML page. It mirrors the PHP edition's LayoutManager flow:
resolve the site + category, load the page data (theme → hooks → modules), then compose
the theme skeleton with each module's rendered view.

> TL;DR: `URL → HomeController → LoadDataProvider (load-data) → ContentResponse → PageRenderer → HTML`

---

## 1. The request enters `HomeController`

All public pages are served by
[`HomeController`](../hashtagcms-frontend/src/main/java/org/hashtagcms/frontend/controller/HomeController.java):

| Route | Handler | Example |
|---|---|---|
| `GET /` | `home()` | the site's home category (`/`) |
| `GET /{p1}/{*rest}` | `path()` | `/example`, `/en/web/example`, `/hi/web/example`, `/en/web/blog/2026/01/my-post` |
| `GET /health` | `health()` | liveness check, answers `Health check OK` (also before the bundle is installed) |

`/` and `/{p1}/{*rest}` also take POST and DELETE, so a form on a CMS page can post to the page itself
(PHP routes every method to its frontend controller).

Both handlers delegate to the private `renderSegments(segments, …)`.

### URL grammar: `/[lang]/[platform]/<category…>`
A leading **language** (matched by ISO code) and **platform** (matched by link-rewrite)
are **optional**, exactly like the PHP edition's `LanguageResolver` → `PlatformResolver`
pipeline. A single servlet filter —
[`LangPlatformResolveFilter`](../hashtagcms-frontend/src/main/java/org/hashtagcms/frontend/web/LangPlatformResolveFilter.java),
registered **before** Spring Security — peels the `/[lang]/[platform]` prefix off every
request, stashes what it found as request attributes, and presents the **stripped** path to
Security and MVC via a request wrapper. That single point gives *every* endpoint
language/platform parity: a POST to `/hi/web/login` is processed by Spring Security as
`/login`, `/en/web/register` hits the register controller, and `/hi/web/example` routes as
`/example` — mirroring PHP, where the prefix is resolved globally by middleware.
`renderSegments` reads the resolved lang/platform from those attributes (falling back to
peeling the segments itself if the filter was bypassed, e.g. in unit tests). So these all
resolve to the **same** page:

| URL | lang | platform | category |
|---|---|---|---|
| `/example` | default (`en`) | default (`web`) | `example` |
| `/web/example` | default | `web` | `example` |
| `/en/example` | `en` | default | `example` |
| `/en/web/example` | `en` | `web` | `example` |
| `/hi/web/example` | **`hi`** (Hindi) | `web` | `example` |
| `/en/web/blog/my-post` | `en` | `web` | `blog/my-post` |
| `/en/web/blog/2026/01/my-post` | `en` | `web` | `blog/2026/01/my-post` (any depth) |

Query params override URL parts: `?lang=` > URL segment > default (same for `platform`,
`category`, `site`, `storeId`). `/en` or `/en/web` with no category renders the localized
**home** page.

The category can be **any depth** (the mapping is `/{p1}/{*rest}`), so deep params like
`/en/web/blog/2026/01/my-post` keep the full remainder as the category. The first segment
is regex-constrained to exclude the static-resource roots (`assets`, `webjars`, `uploads`, `media`, `storage`) so those
requests fall through to the resource handler; admin (`/admin/**`) and API (`/api/hashtagcms/**`) own
their own more-specific prefixes (the filter also skips those roots). Unknown deep paths
resolve to a graceful **404**.

### Maintaining the prefix on links: `h.path(...)` (PHP `htcms_get_path`)
When the current request carried a language or platform segment, the template link helper
**keeps** the resolved `lang/platform` prefix on generated URLs so navigation stays in the
same language/platform — the Java counterpart of PHP's `htcms_get_path` +
`LayoutManager::hasLangOrPlatformInUrl()`:

```html
<a th:href="${h.path('login')}">…</a>   <!-- on /hi/web/example → /ctx/hi/web/login -->
<a th:href="${h.path('/')}">…</a>        <!-- on /hi/web/example → /ctx/hi/web/        -->
<a th:href="${h.path('login')}">…</a>   <!-- on /example (no prefix) → /ctx/login       -->
```

`HomeController` passes `langOrPlatformInUrl` to `PageRenderer.render(...)`, which binds the
per-render helper to the `lang/platform` prefix (from the resolved page `meta`) via
`FrontendHelper.withUrlPrefix(...)`. Admin links use **`h.adminPath('dashboard')`** (PHP
`htcms_admin_path`) instead — always context-relative to the admin base path
(`htcms.admin.prefix`, default `/admin`) and **never** language-prefixed, since the admin app
owns its own `/admin/**` routes. Static assets (`h.css`, `h.js`, `h.image`, `h.img`, `h.asset`) are never prefixed.

**Server-issued redirects keep the prefix too.** So that a localized flow never drops back to
the default language, the auth redirects reuse
[`LangPlatformRedirects`](../hashtagcms-support/src/main/java/org/hashtagcms/support/web/LangPlatformRedirects.java)
(support, reading the filter's request attributes): Spring Security's login **success** (default
home target — staff still go to the un-prefixed admin panel), login **failure**, and
**logout** handlers; plus the controller redirects for register, password reset, the
guest-only bounce, and the **required-login** bounce (which also returns the visitor to the
original localized URL after sign-in). E.g. a failed login on `/hi/web/login` returns to
`/hi/web/login`, and logging out from `/hi/web/logout` lands on `/hi/web/`.

## 2. Resolve the request context

`renderCategory` builds a `LoadDataRequest` from (in order of precedence) query params →
Host-based site resolution → configured defaults:

- **site** — `?site=` → `SiteResolver`: the site whose `domain` is the request's address → the site whose
  domain is the host ignoring scheme, port and `www.` → `htcms.frontend.domains` → `htcms.frontend.site` → the
  only site (with a warning). Yields the site **context** string; with none, the page is 404 "No site matches this
  domain (<host>)".
- **platform** — `?platform=` → `htcms.frontend.platform` (default `web`).
- **lang** — `?lang=` → `htcms.frontend.lang` (default `en`, an ISO code).
- **category** — the path segment (`/` for home), overridable via `?category=`.
- **storeId** — `?storeId=` → `htcms.frontend.store-id` (default `1`).

```java
LoadDataRequest request = LoadDataRequest.builder()
        .site(site).platform(platform).lang(lang)
        .category(resolvedCategory).storeId(storeId).build();
```

### Guest-only pages
Before loading, `login` and `register` redirect to `/` if the visitor is already
authenticated (Laravel's `guest` middleware).

## 3. Load the page data via the `LoadDataProvider` SPI

```java
ContentResponse data = loadDataProvider.loadData(request, headers, queryParams, false);
```

[`LoadDataProvider`](../hashtagcms-contract/src/main/java/org/hashtagcms/api/spi/LoadDataProvider.java)
is a pluggable seam with two shipped implementations:

- **`LocalLoadDataProvider`** (default) — calls the in-process
  [`LoadDataService`](../hashtagcms-api/src/main/java/org/hashtagcms/api/service/LoadDataService.java)
  directly (same JVM, same DB).
- **`RemoteLoadDataProvider`** (`htcms.frontend.data.mode=api`) — calls a HashtagCMS API (Java or PHP)
  over HTTP, so the frontend runs with no database of its own. See [Headless Frontend](15-headless-frontend.md).

This is the exact same code path the `/api/hashtagcms/public/sites/v1/load-data` endpoint uses, so web pages
and headless clients always see identical data.

### What `LoadDataService` assembles
For the resolved site/lang/platform/category it builds a `ContentResponse` whose
`MetaData` carries everything the page needs:

- **site** info, **language**, **platform**, **default data**, **site props**
- the resolved **category** (title, SEO meta, `requiredLogin`, …)
- the category's **theme**, and — crucially — the theme's **hooks**, each populated with
  its ordered **modules** for this site/category/platform (from the `module_site` pivot).

Results are cached (in memory, or in Redis with `REDIS_ENABLED=true`) per site+lang+platform+category;
on a cache miss the modules are computed in parallel on virtual threads (at most `htcms.executor.threads`,
default 8, at once), each with the request's site and language context, and each by
its loader (see §6), and a `ModuleLoadedEvent` / `PageLoadedEvent` is published (see §7).

## 4. Required-login guard

After load, if the category has `requiredLogin = 1` and the visitor is not authenticated,
`HomeController` redirects to `/login?redirect=<intended>` (returned here after sign-in) —
the Laravel "auth" middleware equivalent. `/profile` is the canonical example.

## 5. Compose the HTML in `PageRenderer`

```java
return pageRenderer.render(data, extras);
```

[`PageRenderer`](../hashtagcms-frontend/src/main/java/org/hashtagcms/frontend/render/PageRenderer.java)
assembles the document:

1. **Skeleton** — start from `theme.skeleton`, the HTML shell containing hook
   placeholders like `%{cms.hook.HOOK_HEADER}%`.
2. **Hooks → modules** — for each hook, render its modules (ordered by `position`) and
   `String.replace` the hook's placeholder with the combined module HTML.
3. **Head & footer** — wrap with the theme's `headerContent` / `footerContent`; set
   `<title>` (category meta-title → title → site name) and SEO `<meta>` (description,
   keywords) from the category; apply the theme `bodyClass`.
4. **Asset placeholders** — substitute the asset placeholders below with the category
   theme's asset folder (`assets/fe/<theme.directory>`); strip any leftover
   `%{cms.hook.*}%` / `%{cms.data*}%` markers.

### Asset placeholders and versions
Theme head, footer and skeleton content (and a theme's `_layout_` and `errors/404` templates)
can use these placeholders, the same names as PHP:

| Placeholder | Becomes |
|---|---|
| `%{resource_path}%` | `<context>/assets/fe/<directory>` |
| `%{css_path}%` | `…/css` |
| `%{js_path}%` | `…/js` |
| `%{image_path}%` | `…/img` (`%{img_path}%` also works) |
| `%{version}%` | the frontend asset version, `htcms.frontend.version` |

Write a versioned asset as `<link rel="stylesheet" href="%{css_path}%/app.css?v=%{version}%" />`.
When no version is set, the whole `?v=%{version}%` (or `&v=`, `version=`) is dropped, so the
URL stays clean. Change `htcms.frontend.version` (env `FE_RESOURCE_VERSION`) on each release to make
browsers fetch fresh files: `./htcms cms:version-bump` does it for you.

In Thymeleaf templates use the helpers; each adds `?v=<version>` (or `&v=` when the URL
already has a query), and nothing when no version is set:

| Helper | PHP | Result |
|---|---|---|
| `h.css('app.css')` | `htcms_get_css_resource` | `…/css/app.css?v=…` |
| `h.js('app.js')` | `htcms_get_js_resource` | `…/js/app.js?v=…` |
| `h.image('logo.png')` / `h.img(...)` | `htcms_get_image_resource` | `…/img/logo.png?v=…` |
| `h.asset('fonts/a.woff2')` | — | `…/fonts/a.woff2?v=…` |

Admin templates use `${#adminAssets.asset('css/app.css')}` (PHP `htcms_admin_asset`): the
admin theme folder (`htcms.admin.theme-folder`) plus `?v=<htcms.admin.version>` (env
`BE_RESOURCE_VERSION`).

Themes come from the `themes` table, never from properties. A page uses its category's
theme: templates from `views/fe/<directory>/…` and assets from `assets/fe/<directory>/…`.
A site can have many themes, so different categories can render from different templates
and asset folders. The 404 page uses the site's own theme (`sites.theme_id`). Only the base
folder of all theme assets is a property (`htcms.frontend.theme-assets-base`, default `assets/fe`,
like PHP's `assets_path.base_path`). A theme with no `directory` set renders a short message
asking for one.

### Variables available to every module template
Each module view is a Thymeleaf template rendered with:
`data` (module payload), `moduleProps`, `module`, `site`, `lang`, `category`,
`h` (a theme-aware [`FrontendHelper`](../hashtagcms-frontend/src/main/java/org/hashtagcms/frontend/render/FrontendHelper.java)
for `h.css()`, `h.js()`, `h.image()`, `h.asset()`), `auth` (`{loggedIn, name, staff}`), plus any request `extras`
(e.g. `errorMessage`, `redirect`).

### Resilience
Every module renders inside its own try/catch: a failing module degrades to an HTML
comment (`<!-- module X failed to render -->`) instead of breaking the page — matching
PHP's per-module isolation.

## 6. Module types

The module's `dataType` selects a loader
([`ModuleLoaderService`](../hashtagcms-api/src/main/java/org/hashtagcms/api/moduleloaders/ModuleLoaderService.java)
→ a `ModuleLoader`), and its `viewName` selects the Thymeleaf template:

| `dataType` | Source | Notes |
|---|---|---|
| **Static** | `static_module_contents` | payload **is** the content HTML; `viewName = no-view-needed` |
| **Query** | a SQL query (`data_handler`), on the database named in Description if [declared](18-multiple-databases.md) | rows passed to the view as `data` |
| **Service** | an external HTTP GET (`data_handler`) | with a resilience circuit breaker |
| **QueryService / UrlService / ServiceLater** | service + query hybrids / deferred | external data with DB params or lazy loading |
| **Custom** | app code | consumer-provided module logic |

## 7. Events (extensibility)

During load the CMS publishes Spring application events host apps can subscribe to with
`@EventListener` (see [07-extending-hashtagcms.md](07-extending-hashtagcms.md)):

- `ModuleLoadedEvent(module, data)` — after a module is loaded (cache miss)
- `PageLoadedEvent(data)` — after the page payload is assembled
- `UserVisitEvent(type, id)` — posted by `/analytics/publish`; the default
  `RecordUserVisitListener` increments `read_count`

## 8. Forms and actions on frontend pages

Public POST endpoints backing page forms:

| Endpoint | Controller |
|---|---|
| `POST /register` | `AuthController` (register + auto-login; login/logout via Spring Security) |
| `POST /common/contact`, `/common/newsletter` (`/subscribe`, `/configure`) | `FrontendFormController` |
| `POST /comment/saveComment`, `GET /comment/getComments` | `FrontendFormController` |
| `POST /profile` (or `/profile/store`), `GET /profile/me` | `ProfileController` |
| `GET /blog/latest` (or `/blog/stories`), `/blog/story/{slug}`, `/blog/story/{category}/{slug}` | `BlogController` |
| `GET /password/reset`, `POST /password/email`, `GET /password/reset/{token}`, `POST /password/reset` | `PasswordController` |
| `POST /analytics/publish` (or `/kpi/publish`) | `AnalyticsController` |
| `POST /cms/cache/clear` (`api` mode only, needs the internal key) | `FrontendCacheController` |

## 9. Status codes

- **200** — page rendered.
- **302** — guest hitting a `requiredLogin` page → `/login?redirect=…`; or an
  authenticated user hitting `/login` or `/register`.
- **404** — no category/page exists for the path (`ResourceNotFoundException`), or the page's mandatory
  module found nothing (`htcms.frontend.mandatory-module-check`).
- **502** — content existed but could not be assembled (unexpected load/render error).
- **503** — the site's "Under maintenance" flag is on (`htcms.frontend.maintenance-html`, with
  `Retry-After: 3600`); or, in the bundle, the CMS is not installed yet ("Site is not installed" with a
  link to `/install`, as PHP answers).

## 10. Key configuration (`htcms.frontend.*`)

| Property | Default | Meaning |
|---|---|---|
| `htcms.frontend.site` | – | fallback site **context** when Host doesn't match a domain |
| `htcms.frontend.platform` | `web` | default platform link-rewrite |
| `htcms.frontend.lang` | `en` | default language ISO code |
| `htcms.frontend.store-id` | `1` | default store id |
| `htcms.frontend.theme-assets-base` | `assets/fe` | base folder of every theme's assets (`<base>/<themes.directory>`) |
| `htcms.frontend.version` | *(blank)* | frontend asset version, added as `?v=` (env `FE_RESOURCE_VERSION`) |
| `htcms.frontend.domains` | *(blank)* | `host=context` pairs checked before the sites' own domains |
| `htcms.frontend.data.mode` | `database` | `database` (in-process) or `api` (HTTP, no database) |

See [04-config-reference.md](04-config-reference.md) for the full list.

---

### End-to-end example: `GET /blog`
1. `HomeController.category("blog")` → build `LoadDataRequest{site, platform=web, lang=en, category=blog}`.
2. `LoadDataProvider.loadData(...)` → `LoadDataService` resolves the `blog` category + its
   theme, hooks, and modules → `ContentResponse`.
3. `blog` is not `requiredLogin`, so no redirect.
4. `PageRenderer.render(...)` fills the theme skeleton's hook placeholders with each
   module's rendered view (header, the blog listing module, footer, …).
5. Response: **200** with the composed HTML.
