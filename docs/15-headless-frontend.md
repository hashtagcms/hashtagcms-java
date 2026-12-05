# Headless Frontend: Running the Frontend on the API Alone

> **Status: design, not implemented yet.** This page is the agreed plan for running the
> HashtagCMS Java frontend with no database. It explains how the pieces fit together so
> that anyone working on it, or extending it later, knows where things belong. The
> [Plan](#plan) section lists what is done and what is not.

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
htcms.frontend.data.api-base-url=https://admin.example.com/hashtag-cms/api   # includes the API prefix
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
hashtagcms-support    non-database helpers moved out of core: HTTP client,
                      cache, language/platform URL helpers, form rules, constants
hashtagcms-core       JPA models, repositories, Flyway, database security
                      (depends on hashtagcms-support)
```

A frontend-only deployment ships `hashtagcms-frontend`, `hashtagcms-contract` and
`hashtagcms-support`. No JPA, JDBC driver or Flyway is on the classpath. Because it is
enforced by the build, the frontend can't reach a database by accident.

### One request in `api` mode

1. **Site.** The request host is looked up in `htcms.frontend.domains` (like PHP's
   `hashtagcms.domains`) to find the site context. This
   needs no call. In `database` mode, a host that isn't in the map falls back to the
   sites' own domains in the database. In `api` mode there is no such fallback, so every
   host the frontend serves must be in the map.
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
  memory is used otherwise.
- Only successful answers are cached. Errors and timeouts are never cached.
- Signed-in users and form posts are never served from the page cache.
- The `htcms.cache.enabled=false` switch turns it off too (PHP: `enable_cache=false`).

**Freshness.** An edit in the admin clears the API's cache straight away, but a
frontend running elsewhere doesn't know about the edit until its copy expires. There
are three ways to handle that, and they can be combined:

1. Shorter lifetimes, using the two settings above.
2. `?cacheDown=true` on a page URL fetches that page fresh and refreshes the copy
   (same as PHP).
3. A protected endpoint on the frontend, `POST /cms/cache/clear`, checked with the
   internal key, that the admin or a deploy script can call to clear the frontend's
   copy. *To build; PHP has no equivalent.*

In `database` mode nothing changes: the API services' existing caches are used
directly, with no HTTP calls.

### Sign-in in `api` mode

- On login, `UserGateway` calls `POST /user/v1/login`. The frontend keeps the returned
  token (`data.token.access_token`) and user (`data.user`) in the HTTP session.
- A session-backed authentication provider rebuilds the signed-in user from the
  session on each request, so Spring Security and the templates work as they do in
  `database` mode. This is the Java version of PHP's `ExternalApiUserProvider`.
- Profile reads and updates call `/user/v1/me` and `/user/v1/profile` with the token as
  `Authorization: Bearer ...`. Logout calls `/user/v1/logout` and clears the session.
- **Limit:** "remember me" can't use the database token table in `api` mode, so sign-in
  lasts only as long as the session. PHP behaves the same way.

In `database` mode, `UserGateway` uses the database user store and remember-me works
as it does today.

## API endpoints the frontend uses

| Purpose | Endpoint | Exists |
|---|---|---|
| Site config | `GET /configs/v1/site-configs` | Yes |
| Page data | `GET /sites/v1/load-data` | Yes |
| Module data | `GET /service/v1/load-module` | Yes |
| Blog listing | `GET /sites/v1/blog/latests` | Yes |
| Login, logout, register | `POST /user/v1/login`, `/logout`, `/register` | Yes |
| Current user, profile | `GET /user/v1/me`, `POST /user/v1/profile` | Yes |
| Contact, newsletter | `POST /common/v1/contact`, `/common/v1/newsletter` | Yes |
| Analytics | `POST /kpi/v1/publish` | Yes |
| Password reset | `POST /user/v1/password/forgot`, `/user/v1/password/reset` | **No.** To add in Java and PHP |
| Comments | `POST /common/v1/comment` (and a list endpoint) | **No.** To add in Java and PHP |

## Plan

Each step is its own commit, and the bundle keeps working after every step.

| # | Step | Status |
|---|---|---|
| 0 | **One `htcms.` prefix for every setting.** Rename the keys as listed in [Property Names](16-property-names.md), remove the old names and their fallbacks (no aliases, since nothing is released yet), and switch the code, shipped properties files, environment variables, launchers, Docker files, tests and examples to the new names, and update the config reference. No behaviour changes. | Done |
| 1 | **Mode values and the ordering fix.** Accept `database`/`local` and `api`/`remote`, default `database`, and refuse to start in `api` mode without a URL. Fix today's bug where the bundle ignores remote mode, because two `LoadDataProvider` beans compete with no set order. Update `cms:setup-standalone` to write `api`. | Done |
| 2 | **Contract cleanup.** Make `hashtagcms-contract` independent of core (for example, `ConfigData` stops holding the JPA `Lang` entity) and add the three gateway interfaces. | Done |
| 3 | **Database gateways in `hashtagcms-api`.** Move the frontend's repository and JDBC code into API services and switch the controllers to the gateways. The bundle behaves exactly as before, and the existing tests prove it. | Done. Until step 4 the database gateways are registered in both modes, so a bundle in `api` mode keeps working |
| 4 | **API gateways.** Make `htcms.frontend.domains` the only site lookup in `api` mode, add language and platform checks against the site config, and HTTP gateways for content, forms and analytics. Add the frontend's config and page-data cache with its two lifetime settings, `cacheDown`, and the cache-clear endpoint. Pass the visitor's IP to the API (`X-Forwarded-For`, trusted only with the internal key) so the API's rate limits count visitors, not the frontend server. Send analytics asynchronously. Warn at startup when `api-base-url` is plain `http://` and not localhost, since the internal key would travel unencrypted. Add the comment and password-reset endpoints to the Java and PHP APIs. Map an unknown category to the theme's 404 page, as in `database` mode (today the API answers 400 and the frontend shows a 502). Guard the database gateways with `FrontendDataMode.Database`, as the load-data provider already is. | Not started |
| 5 | **Frontend security on `UserGateway`.** The database store in `database` mode; the session-backed user and API token in `api` mode. Send the visitor's API token with load-data, so a signed-in visitor gets the full page of a login-required category (today, in `api` mode, the profile page comes back without its menu). | Not started |
| 6 | **Split out `hashtagcms-support` and drop core from the frontend.** Move the non-database helpers out of core, remove `hashtagcms-core` from the frontend's dependencies, and update the testkit and the consumer-app example. This is the largest step. | Not started |
| 7 | **Verify and document.** Start a frontend-only jar with no datasource against the bundle's API and run a browser smoke test of pages, language switching, forms, comments, login, profile and password reset. Update this page, the config reference and both changelogs. | Not started |

## See also

- [Frontend Rendering](11-frontend-rendering.md): how a URL becomes a page.
- [Extending HashtagCMS](07-extending-hashtagcms.md): replacing the data provider with your own bean.
- [Configuration Reference](04-config-reference.md): every `htcms.frontend.*` key.
- [Property Names](16-property-names.md): the `htcms.` prefix and the old-to-new name table.
- PHP: `config/hashtagcms.php` → `externals`, which is the same feature in the PHP edition.
