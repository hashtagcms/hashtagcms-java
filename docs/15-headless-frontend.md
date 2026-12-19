# Headless Frontend: the Frontend Reads the API Instead of a Database

> **Status: built.** Setting `htcms.frontend.data.mode=api` runs the HashtagCMS Java frontend with no database of its
> own: it gets pages, site settings, forms and sign-in from a HashtagCMS API (Java or PHP). This is not the same as
> [running without a database server](09-running-without-a-database.md), which is the whole CMS on SQLite or
> in-memory H2. One known limit: module placeholders that need `load-module` render empty in `api` mode. The
> [How it was built](#how-it-was-built) section at the end records the steps.

## Why

HashtagCMS is made of three parts: the **API**, the **admin**, and the **frontend**. People
run them in different ways:

| How you run it | Modules | Database |
|---|---|---|
| API only | `hashtagcms-api` | Yes, always |
| Admin only | `hashtagcms-admin` | Yes, always |
| Frontend only | `hashtagcms-frontend` | **No.** Everything comes from an API over HTTP |
| Bundle (the `hashtagcms-app` jar) | All of them | Yes. By default the frontend reads the database in the same process, with no HTTP hop |

The admin and the API always own the database. The frontend is the only part that can
run either way. That makes a true headless setup possible: one API with the database,
and any number of frontend servers with no database at all, for example on other
domains or other machines.

PHP HashtagCMS already does this with `HASHTAGCMS_ENABLE_EXTERNAL_API=true`. The Java
frontend follows the same idea.

## The setting

```properties
htcms.frontend.data.mode=database   # default
htcms.frontend.data.mode=api
```

All settings use the `htcms.` prefix (see [Property Names](16-property-names.md)).

| Value | Same as | Meaning |
|---|---|---|
| `database` (default) | `local` | The frontend reads the database in-process. Needs the API module on the classpath, so it is for the bundle. |
| `api` | `remote` | The frontend calls an API over HTTP and never opens a database connection. |

`local` and `remote` are kept as equal names for `database` and `api`. All four
values are valid, and none of them logs a warning.

In `api` mode the frontend also needs:

```properties
htcms.frontend.data.api-base-url=https://admin.example.com/hashtag-cms/api/hashtagcms   # includes the API prefix
htcms.api.internal-key=...   # optional; the same key the API checks
htcms.frontend.domains=www.example.com=htcms   # host=site context pairs
```

If `api-base-url` is missing in `api` mode, the app refuses to start and says why.
Otherwise it would quietly point at a default that doesn't exist. Any mode value other
than the four above also stops startup, with the list of valid values.

The internal key has one name, `htcms.api.internal-key`. The API checks it, and a
frontend in `api` mode sends it, so both sides set the same key.

### Where to set it

Spring Boot reads these, highest priority first:

1. A command-line argument: `--htcms.frontend.data.mode=api`
2. An environment variable: `HTCMS_FRONTEND_DATA_MODE=api` (handy for Docker).
3. `config/application.properties` next to the jar
4. `application.properties` inside the jar, which gives the default `database`

`./htcms cms:setup-standalone --api-url ...` writes the `api` mode settings for you.

## How it works

### Gateways

Controllers and templates never talk to repositories, JDBC, or HTTP directly. They talk
to three **gateway** interfaces in `hashtagcms-contract` (package `org.hashtagcms.api.gateway`), plus the existing
`LoadDataProvider`:

| Interface | Covers |
|---|---|
| `LoadDataProvider` | Page data and modules (load-data) and the site config (langs, platforms, categories). Kept as it is, because consumer apps and the testkit already replace it |
| `ContentGateway` | Site lookup by context or domain, language and platform checks for the URL prefix, blog listings and a single blog story |
| `UserGateway` | Register, profile, password reset. Sign-in and sign-out stay in the frontend's security setup, which uses this gateway (step 5) |
| `InteractionGateway` | Contact form, newsletter, comments, analytics (page and category views) |

Sites are named by their context in every call, as in the API, so one call works in both modes. Rows the API returns
as JSON objects (blog lists, comments) are maps with the API's camelCase keys.

Each gateway has two implementations, and the mode decides which one Spring registers:

| | `database` mode | `api` mode |
|---|---|---|
| Lives in | `hashtagcms-api` | `hashtagcms-frontend` |
| Does | Calls the API's services directly, in the same process | Calls the API's HTTP endpoints |
| Registered when | `htcms.frontend.data.mode` is `database` or `local` | `htcms.frontend.data.mode` is `api` or `remote` |

Each implementation is guarded by its mode (`FrontendDataMode.Database` or `FrontendDataMode.Api`), so the result
doesn't depend on which auto-configuration runs first. If a frontend-only jar starts in
`database` mode, there is no database gateway to register, and startup fails with a
message telling you to set `htcms.frontend.data.mode=api`.

Because the database implementations call the same services as the API's HTTP
endpoints, each query exists only once. A frontend in `api` mode and a bundled frontend
get exactly the same data.

A consumer app can replace any gateway with its own bean. For example, a custom
`UserGateway` can plug in a different login system. This works the same way
`LoadDataProvider` can be replaced today.

### Module layout

```
hashtagcms-frontend   controllers, templates, API gateways (HTTP)
   │       └─ depends on ─▶ hashtagcms-contract, hashtagcms-support   (no JPA)
   │
   ╰ ─ ─ api mode: HTTP ─ ─▶ hashtagcms-api   endpoints, services, database gateways
                                  └─ depends on ─▶ hashtagcms-core ─▶ database

hashtagcms-admin  ─▶ hashtagcms-core ─▶ database          (unchanged)

hashtagcms-contract   DTOs + the three gateway interfaces, no JPA
hashtagcms-support    non-database helpers moved out of core: web security and
                      rate limits, HTTP client, resilience, password-reset mail,
                      exceptions, language/platform URL helpers, form rules, constants
hashtagcms-core       JPA models, repositories, Flyway, the database login
                      (depends on hashtagcms-support)
```

A frontend-only deployment ships `hashtagcms-frontend`, `hashtagcms-contract` and
`hashtagcms-support`. No JPA, JDBC driver or Flyway is on the classpath. Because it is
enforced by the build, the frontend can't reach a database by accident.

The shared security reads the signed-in user through `org.hashtagcms.support.security.CmsPrincipal`
(user id, display name, staff or not). Core's `CustomUserDetails` and the frontend's
`VisitorPrincipal` both implement it, so neither side needs the other's classes. Core's
`DatabaseLoginConfig` registers the database login in `database` mode, and the frontend's
`ApiAuthenticationProvider` the API login in `api` mode.

### One request in `api` mode

1. **Site.** The request host is looked up in `htcms.frontend.domains` (like PHP's
   `hashtagcms.domains`; port and a leading `www.` don't count) to find the site context.
   This needs no call. In `database` mode the sites' own domains in the database are tried
   first, as PHP does. In `api` mode there is no database, so every host the frontend
   serves must be in the map (or `htcms.frontend.site` set); any other host gets the
   "No site matches this domain" page.
2. **Config.** `LoadDataProvider` returns the site config from the frontend's cache, and
   calls `GET /configs/v1/site-configs` only when the cached copy is missing or expired
   (see [Caching in `api` mode](#caching-in-api-mode)). The response carries the site's langs, platforms, categories and defaults.
3. **Language and platform.** The `/{lang}/{platform}` URL prefix and the `x-lang` and
   `x-platform` headers are matched against the lists in that config, not the database.
4. **Page.** `LoadDataProvider` returns cached page data, or calls `GET /sites/v1/load-data` (plus
   `/service/v1/load-module` when needed). The response is the same `ContentResponse`
   that `database` mode builds, so templates don't know which mode produced it.
5. **Forms and views.** Contact, newsletter, comments and analytics go through
   `InteractionGateway` to the matching `/common/v1/*` and `/kpi/v1/publish` endpoints.
6. **Users.** See below.

### Caching in `api` mode

Calling the API for the config and the page on every request would add two HTTP
round trips to each page view. The API caches its own answers, but that doesn't save
the trip. So the frontend keeps its own copy, as PHP does:

| What | Cache key | Default lifetime | Setting |
|---|---|---|---|
| Site config | site + lang + platform | 60 minutes (PHP: `external_config_cache_ttl`) | `htcms.frontend.data.config-cache-ttl=60m` |
| Page data | site + lang + platform + category + query parameters | 30 minutes (PHP: `external_data_cache_ttl`) | `htcms.frontend.data.data-cache-ttl=30m` |

- It uses the app's normal Spring cache, so Redis works when Redis is configured and
  memory (Caffeine, at most `htcms.cache.max-entries` entries per cache) is used otherwise.
- The visitor's query string goes to the API's load-data with the page, so a UrlService module gets it
  (`?limit=10`), as in PHP.
- Only successful answers are cached. Errors and timeouts are never cached.
- Signed-in users and form posts are never served from the page cache.
- The `htcms.cache.enabled=false` switch turns it off too (PHP: `enable_cache=false`).

**Freshness.** An edit in the admin clears the API's cache straight away, but a
frontend running elsewhere doesn't know about the edit until its copy expires. There
are three ways to handle that, and they can be combined:

1. Shorter lifetimes, using the two settings above.
2. `?cacheDown=true` (or PHP's `?clear_cache`) on a page URL fetches that page fresh and
   refreshes the copy, for a signed-in staff user. Anyone else's is ignored, so visitors
   can't make every page skip the cache (PHP does the same with `?clear_cache`).
3. `POST /cms/cache/clear` on the frontend clears its whole copy. The caller sends the
   internal key as `X-Htcms-Internal-Key`; a wrong key gets 403, and without a configured
   key the endpoint answers 404. Meant for the admin or a deploy script. PHP has no
   equivalent.

In `database` mode nothing changes: the API services' existing caches are used
directly, with no HTTP calls.

### Sign-in in `api` mode

- The login form and the sign-in after registering go to `ApiAuthenticationProvider`,
  which calls `UserGateway.login`, that is `POST /public/user/v1/login`. Both APIs answer
  `{user: {id, name, email, userType}, token: {access_token, ...}}`. This is the Java
  version of PHP's `ExternalApiUserProvider`. Core registers its database login only in
  `database` mode, so there is one provider in each mode.
- The result is an `ApiSignInToken` that holds the API token. Spring Security keeps it
  in the HTTP session, so the visitor stays signed in on later requests.
- In a frontend-only deployment the principal is a `VisitorPrincipal` (id, name, email,
  user type). In a bundle running in `api` mode, where a local user store exists, the
  principal is the local user, so the admin's checks keep working.
- `CurrentVisitor` gives the signed-in user's id and API token in either mode.
- Profile reads and updates call `/user/v1/me` and `/user/v1/profile` with the token as
  `Authorization: Bearer ...`. Load-data and comments send it too, so the API knows the
  user on a login-required page. Logout calls `/user/v1/logout`, which ends the token,
  and clears the session.
- **Limit:** "remember me" is off in `api` mode, so sign-in lasts only as long as the
  session. PHP behaves the same way.

In `database` mode, `UserGateway` uses the database user store and remember-me works
as it does today.

### The internal key in `api` mode

`htcms.api.internal-key` (PHP: `HASHTAGCMS_API_INTERNAL_KEY`) is a shared secret between
the frontend and the API. The frontend sends it on every call as `X-Htcms-Internal-Key`.
With it, the API also:

- takes the visitor's IP from `X-Forwarded-For`, so its rate limits count visitors and
  not the frontend server. Without the key that header is ignored;
- returns a password-reset token instead of mailing the link, so the frontend sends the
  mail and the link points at the frontend's own domain;
- accepts `user_id` on a comment from the frontend that signed the visitor in.

The frontend warns at startup when it has no key, and when `api-base-url` is plain
`http://` to a host other than localhost, since the key would travel unencrypted.

## Working with the PHP API

The frontend reads the PHP edition's API as well as the Java one; this was checked with the same browser
flow against both (step 7). The Java API now answers like PHP's, the older of the two, so a client written
for one works with the other:

- **Field names.** load-data says `meta`, `body.content` and `body.footer`, and the site config `langs`,
  `platforms`, `zones` and `currencies` (a list), in PHP's order. The contract DTOs still read the Java
  API's old names (`metaData`, `bodyContent`, `bodyFooter`, `lang`, `platformData`, `zone`, `currency`).
  `ConfigData.getCurrency()` gives the site's own currency: the one matching `defaultData.currencyId`, else
  the first.
- **Fields.** As in PHP: the page's `site` carries its defaults (`categoryId`, `themeId`, `platformId`,
  `langId`, `countryId`, `currencyId`) and `title`, and `langCount` is a number; hooks carry `id` and
  `direction`; modules `id`, `siteId`, `placeholder` (`%{cms.module.<alias>}%`), `description`,
  `linkedModule`, `liveEdit` and `cacheGroup`; the category `activeKey`, `isExternal`, `linkRelation`,
  `position` and `updateBy`; site properties `groupName`; `defaultData` `themeId` and `category`.
- **A module's data source**, as PHP's `ModuleResource`: `dataHandler`, `dataKeyMap`, `methodType` and
  `serviceParams` are sent for a `ServiceLater` module (the client loads it from that URL) and in a local or
  dev environment; `queryStatement` and `queryAs` only in a local or dev environment. PHP's local is
  `APP_ENV=local`; Java's is a `local` or `dev` Spring profile.
- **`storeId` is optional** in load-data, as in PHP.
- **The URLs are the same.** Both APIs live under `/api/hashtagcms` by default (`/public/sites/v1/load-data`,
  `/health-check`...); the Java bundle adds its `/hashtag-cms` context path in front. Put the whole prefix in
  `api-base-url`, for example `https://php-site.example.com/api/hashtagcms`. PHP's `HASHTAGCMS_API_PREFIX` and Java's
  `htcms.api.route-prefix` (env `HTCMS_API_PREFIX`) change it.
- **Empty objects.** PHP sends an empty object as `[]`; the frontend's reader treats an empty array as no
  object.
- **Theme HTML.** Both APIs build `html` as PHP's `DataLoader::getHtmlMetaData` does:
  `html.head.headerContent` is a generator tag, the theme's head HTML, the category's, then the SEO
  module's; `html.body.footer` the theme's footer HTML, the category's, then the SEO module's;
  `html.head.links` the favicon; `html.head.meta` all five keys, nulls included. The asset placeholders
  (`%{css_path}%` and the rest) are filled in there and in `meta.theme`, with the API's own asset folder
  (the Java API uses the frontend's settings: `htcms.frontend.assets-base-url`,
  `server.servlet.context-path`, `htcms.frontend.theme-assets-base` and `htcms.frontend.version`).
  The frontend (`PageHtml`) keeps the theme's HTML once and only the category and SEO extras from `html`,
  and turns the API's asset folder back into placeholders so it serves its own copy of the theme's assets.
  It finds that folder from the default favicon (`<folder>/img/favicon.png`), else
  `htcms.frontend.data.api-asset-path` (default `/assets/hashtagcms/fe`, PHP's), else its own. The answer
  itself is never changed, so a cached one is safe.
- **Module order.** Modules with the same position come in module-id order in both APIs (the Java API
  used to return them in any order).

`PhpApiAnswersTest` reads answers captured from a fresh PHP install (`src/test/resources/php-api`) and
checks the names the Java API writes, so a change on either side that breaks this shows up in the tests.

The two installers seed the same content too: Home is published (a "Home" menu link), the seeded pages
belong to the first admin in Java (PHP's seeder creates user 1), `cms:language-install` adds the bundled
Hindi and Chinese translations (Java reads PHP's translation files, converted to
`db/seed/translations/<iso>/*.json`), and both link the new language to the site.

## API endpoints the frontend uses

| Purpose | Endpoint | Exists |
|---|---|---|
| Site config | `GET /configs/v1/site-configs` | Yes |
| Page data | `GET /sites/v1/load-data` | Yes |
| Module data | `GET /service/v1/load-module` | Yes |
| Blog listing | `GET /sites/v1/blog/latests` | Yes |
| Blog story | `GET /sites/v1/blog/story` (`category`, `link_rewrite`; 404 when there is none) | Yes, since step 4 (Java and PHP) |
| Sitemap (`/sitemap.xml`) | `GET /sites/v1/sitemap` (`site`) | Yes (Java and PHP) |
| Login, logout, register | `POST /user/v1/login`, `/logout`, `/register` | Yes |
| Current user, profile | `GET /user/v1/me`, `POST /user/v1/profile` | Yes |
| Contact, newsletter | `POST /common/v1/contact`, `/common/v1/newsletter` | Yes |
| Analytics | `POST /kpi/v1/publish` | Yes |
| Password reset | `POST /user/v1/password/forgot`, `/user/v1/password/reset` | Yes, since step 4 (Java and PHP) |
| Comments | `GET /common/v1/comments`, `POST /common/v1/comment` | Yes, since step 4 (Java and PHP) |

All of these are under `/public` (for example `/public/sites/v1/load-data`), except
`/user/v1/me`, `/user/v1/profile` and `/user/v1/logout`. An unknown site or category
answers 404 in both APIs, and the frontend then shows the theme's 404 page.

The API server must keep its routes on: `htcms.api.routes.enabled=false` (Java, since 1.0.1) turns every one of
them off, for a website that draws pages from the database and publishes no API. A website in `api` mode can set
`htcms.frontend.public-routes.enabled=false` if it keeps its own sign-up, profile, blog, sitemap and forms; its pages
are not affected.

### One module or hook as HTML

`GET /public/service/v1/load-module?name=<module alias>` and `GET /public/service/v1/load-hook?name=<hook alias>` take
the load-data parameters (`site`, `lang`, `platform`, `category`) and answer `{"module"}` or `{"hook"}`, with no `meta`.
A module has `id`, `name`, `alias`, `viewName`, `dataType`, `data` and `moduleProps` (its query, cache and admin
settings are not in the answer); a hook has `id`, `name`, `alias`, `direction` and its `modules`.
Add `format=html` and the answer is the HTML alone (`text/html`, no JSON): the module, or the hook's modules in their
order, rendered through the theme's templates exactly as the website renders them. Without `format`, or with any other
value, the answer is JSON. Errors are JSON either way. PHP answers the same.

```bash
curl "http://localhost:8080/api/hashtagcms/public/service/v1/load-module?name=MODULE_HEADER&site=<context>&lang=en&platform=web&category=/&format=html"
```

With `format=html`, `withCss=true` puts every `<link rel="stylesheet">` and `<style>` tag of the theme's header and
footer content, then the category's, before the HTML, and `withJs=true` puts their `<script>` tags after it, so the
HTML can be shown on a page that does not load the theme. Other tags (such as `<meta>`) are left out; `false`, `0`,
`no` and `off` turn a flag off.

Without `format=html`, the same flags add `css` and `js` lists to the JSON, beside `module` or `hook`:
`{"css": [{"href": "/hashtag-cms/assets/fe/modern/css/app.css"}], "js": [{"src": "/hashtag-cms/assets/fe/modern/js/app.js"}]}`.
An inline `<style>` or `<script>` is `{"inline": ...}`, and each entry has the tag's other attributes (`media`,
`integrity`, `type`, `defer`, ...; an attribute with no value is `true`). PHP answers the same.

What the HTML holds:
- Only the module's own markup, plus the stylesheets and scripts asked for with `withCss` and `withJs`. The page
  layout is not in it. A module's `data-stack` script or style stays where the module
  printed it.
- A Static module comes back as its stored content. A module whose template fails is left out, as on the website.
- The rendering comes from `hashtagcms-frontend` (`PageRenderer`, through the `ModuleHtmlRenderer` interface in
  `hashtagcms-contract`). A server that runs the API without the frontend answers `501` with
  `"HTML is not available on this server: it runs the API without the frontend"`; the JSON form still works there.

## How it was built

Each step is its own commit, and the bundle keeps working after every step.

| # | Step | Status |
|---|---|---|
| 0 | **One `htcms.` prefix for every setting.** Rename the keys as listed in [Property Names](16-property-names.md), remove the old names and their fallbacks (no aliases, since nothing is released yet), and switch the code, shipped properties files, environment variables, launchers, Docker files, tests and examples to the new names, and update the config reference. No behaviour changes. | Done |
| 1 | **Mode values and the ordering fix.** Accept `database`/`local` and `api`/`remote`, default `database`, and refuse to start in `api` mode without a URL. Fix today's bug where the bundle ignores remote mode, because two `LoadDataProvider` beans compete with no set order. Update `cms:setup-standalone` to write `api`. | Done |
| 2 | **Contract cleanup.** Make `hashtagcms-contract` independent of core (for example, `ConfigData` stops holding the JPA `Lang` entity) and add the three gateway interfaces. | Done |
| 3 | **Database gateways in `hashtagcms-api`.** Move the frontend's repository and JDBC code into API services and switch the controllers to the gateways. The bundle behaves exactly as before, and the existing tests prove it. | Done. Until step 4 the database gateways are registered in both modes, so a bundle in `api` mode keeps working |
| 4 | **API gateways.** Make `htcms.frontend.domains` the only site lookup in `api` mode, add language and platform checks against the site config, and HTTP gateways for content, forms and analytics. Add the frontend's config and page-data cache with its two lifetime settings, `cacheDown`, and the cache-clear endpoint. Pass the visitor's IP to the API (`X-Forwarded-For`, trusted only with the internal key) so the API's rate limits count visitors, not the frontend server. Send analytics asynchronously. Warn at startup when `api-base-url` is plain `http://` and not localhost, since the internal key would travel unencrypted. Add the comment and password-reset endpoints to the Java and PHP APIs. Map an unknown category to the theme's 404 page, as in `database` mode (today the API answers 400 and the frontend shows a 502). Guard the database gateways with `FrontendDataMode.Database`, as the load-data provider already is. | Done. Checked live: in `api` mode pages, forms, comments, blog, analytics and password reset give the same results and rows as `database` mode. Left for step 5: signing in and the profile (no API token yet). Not yet remote: module placeholders that need `load-module` render empty |
| 5 | **Frontend security on `UserGateway`.** The database store in `database` mode; the session-backed user and API token in `api` mode. Send the visitor's API token with load-data, so a signed-in visitor gets the full page of a login-required category (today, in `api` mode, the profile page comes back without its menu). | Done. Checked live in `api` mode: register, login, a wrong password, the profile (read and save), the members-only profile page with its menu, logout (the API token is ended) and admin login in a bundle |
| 6 | **Split out `hashtagcms-support` and drop core from the frontend.** Move the non-database helpers out of core, remove `hashtagcms-core` from the frontend's dependencies, and update the testkit and the consumer-app example. This is the largest step. | Done. The testkit already needed only common and contract; the consumer app is a bundle that uses core's entities, so it keeps core. |
| 7 | **Verify and document.** Start a frontend-only jar with no datasource against the bundle's API and run a browser smoke test of pages, language switching, forms, comments, login, profile and password reset. Update this page, the config reference and both changelogs. | Done. Checked against the Java API and the PHP API; see [Working with the PHP API](#working-with-the-php-api). |

## See also

- [Frontend Rendering](11-frontend-rendering.md): how a URL becomes a page.
- [Extending HashtagCMS](07-extending-hashtagcms.md): replacing the data provider with your own bean.
- [Configuration Reference](04-config-reference.md): every `htcms.frontend.*` key.
- [Property Names](16-property-names.md): the `htcms.` prefix and the old-to-new name table.
- PHP: `config/hashtagcms.php` → `externals`, which is the same feature in the PHP edition.
