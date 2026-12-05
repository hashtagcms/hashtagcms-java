# Changelog

All notable changes to HashtagCMS Java are recorded here, newest first. Each release lists what changed, what to do
when upgrading, and the PHP release it keeps in step with, where there is one.

When you change behaviour, add a line under **Unreleased** in the same change. At release time, rename **Unreleased**
to the version and date and start a new empty **Unreleased** section.

## Unreleased

Everything since the code first published on GitHub (commit `18a07e8e`, 2026-12-04). 1.0.0 is not on Maven Central
yet, so these changes will ship in the first Maven Central release.

### Upgrade notes
- **Themes come from the themes table only.** `htcms.fe.theme` and `htcms.fe.theme_assets` are removed. Each page uses
  its category's theme, and templates and assets are read from `views/fe/<directory>/` and `assets/fe/<directory>/`.
  A theme with no directory set is reported on the page instead of falling back to `modern`. The only setting left is
  `htcms.fe.theme-assets-base` (default `assets/fe`).
- **Redis is optional and off by default.** The cache is in memory unless `REDIS_ENABLED=true`
  (`htcms.redis.enabled`). Set it if you used Redis before.
- **Rate limits** are set only through `cms.security.rate-limit.*`. The unused `cms.api.throttle.*` settings are removed.
- **Logging** defaults to INFO instead of DEBUG. Set `LOG_LEVEL_HASHTAG_CMS=DEBUG` for more detail.
- **New `V2` migration** (`V2__background_jobs.sql`, MySQL and PostgreSQL) adds the `scheduled_tasks` and
  `background_jobs` tables. Existing installs get them on startup.
- **Existing sites** keep their theme head and footer content. To use the new asset version, edit the theme in the
  admin and add `?v=%{version}%` to the CSS and JS links (new installs get it from the seed).

### Security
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
  5 per minute, as in PHP), and cache actions on POST and on the `/v1` routes.
- **Bearer tokens** use the configured API prefix instead of assuming `/api`.
- **Installer code** is written through a logger that log shipping always skips.
- **CSV download** leaves out hidden fields such as password hashes, and makes cells that a spreadsheet would read as
  formulas safe.
- **`sanitize()`** matches PHP: it removes script blocks and keeps normal text.

### Frontend
- **Members-only pages** are decided only by the page's main (SEO) module. A members-only post in a list module no
  longer locks a public page. The login page no longer sends a guest to itself. Ported from PHP 3.1.2.
- **Asset versions:** new `htcms.fe.version` (`FE_RESOURCE_VERSION`). Theme content can use `%{version}%`,
  `%{resource_path}%` and `%{image_path}%` (`%{img_path}%` still works). With no version, `?v=%{version}%` is dropped.
  `h.css()`, `h.js()`, `h.image()`, `h.asset()` and `h.img()` add `?v=<version>`.
- **Theme CSS and JS** from the theme's head and footer content are now added to every page (pages were unstyled).
- **Blog:** every post showed the first post opened (cache key now includes the post address). `/blog` lists the latest
  posts instead of "Content not found". A post's heading shows its own title.
- **Maintenance mode:** a site flagged in the admin returns 503 with `Retry-After: 3600`, and the admin stays reachable.
  The message is `htcms.fe.maintenance-html`.
- **404 page** is styled and uses the site's theme.
- Footer social icons display again.

### Admin
- **Admin UI kit 2.0.5:** the admin is built with `@hashtagcms/admin-ui-kit` 2.0.5 (was 2.0.1). Publish and approve
  toggles send POST with the CSRF token, and "Don't ask again" on the delete confirm is remembered for the rest of the
  browser session. As in PHP 3.1.2.
- **Delete confirm on by default:** `htcms.admin.show_delete_popup` now defaults to `true`, as in PHP. Admin deletes
  happened with no confirm at all before.
- **Asset versions:** admin assets get `?v=<htcms.admin.version>` (`BE_RESOURCE_VERSION`) through
  `${#adminAssets.asset(...)}`, and the folder comes from `htcms.admin.theme-folder` instead of a hardcoded `be/modern`.
- **Background jobs:** site cloning and language copy run on db-scheduler and are stored in the database. They survive
  restarts, resume from the last step, retry 3 times, and report status from any server
  (`/admin/site/clone/status/{id}`, new `/admin/language/copy/status/{id}`). Settings: `cms.jobs.*`.
- **Site config cache** is cleared after site saves, site settings changes, re-ordering, theme changes and site clones.
- **Fixed:** creating a site failed but said "saved successfully"; the roles and rights edit page crashed; the content
  copier's "Start Migration" never worked; saving a festival failed on PostgreSQL; publish returned an error for pages,
  festivals, module types and microsites; the site switcher jumped back to the first site; saving a blog stored it as
  a plain page.
- The listing's CSV Download button works.
- Entities: `Category` has `publishAt` and `expireAt`, `CMSModules` has `package`, and the `metaRobots` typo is fixed.

### API
- Logout without a token returns 401.
- Cache clear without a site returns 400. With a site, the in-memory cache drops only that site's entries.

### Console
- New `cms:version-bump [--fe] [--be] [--set=] [--show] [--env-file=]` writes a new `FE_RESOURCE_VERSION` and/or
  `BE_RESOURCE_VERSION` to `.env` (the current date and time by default). Run `./cms restart` afterwards.
- `./htcms` commands exit when done (the job scheduler no longer starts in command-line runs).

## 1.0.0 (on GitHub 2026-12-04, not yet on Maven Central)

First public release under Apache 2.0: a Spring Boot 4.2 / Java 21 port of HashtagCMS with packages `org.hashtagcms.*`,
log shipping (Graylog, Last9) and the admin audit log, MySQL, MariaDB and PostgreSQL support, the
`hashtagcms-starter` module, and the web installer protected by a one-time install code.
