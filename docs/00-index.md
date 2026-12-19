# HashtagCMS Java — Developer Documentation

Documentation for **HashtagCMS Java** — the Spring Boot 4 /
Java 21 port of HashtagCMS. It follows the same structure as the
[PHP HashtagCMS docs](https://github.com/hashtagcms/hashtagcms/tree/master/docs);
pages are added here as topics are ported, so the numbers have gaps (05, 12 and 13 do not exist).

## 📚 Documentation

### Getting Started

Start with the [Installation Guide](01-installation.md). It opens with a table of the six ways to run HashtagCMS
(inside your existing Spring Boot app, a new project, the bundle from GitHub or Docker, API only, website only with no
database, admin only) and a split setup across servers, each with Maven and Gradle steps.

Words like site, context, platform, hook, module and zone: see
[Key terms](https://github.com/hashtagcms/hashtagcms/blob/master/docs/00-index.md#key-terms) in the PHP docs. The Java
edition uses the same data model, so the PHP concept pages apply.

1. [Installation Guide](01-installation.md) - Every way to install and run it, the first admin, split deployment, troubleshooting; "Pages only" for an app that wants HashtagCMS to draw pages and nothing else (`htcms.api.routes.enabled`, `htcms.frontend.public-routes.enabled`).
10. [Consumer Setup Guide](10-consumer-setup-guide.md) - Notes for apps built on HashtagCMS: production checklist and troubleshooting.
9. [Running Without a Database Server](09-running-without-a-database.md) - The whole CMS on SQLite (one file) or in-memory H2 (tests and CI).
15. [Headless Frontend](15-headless-frontend.md) - A website with no database of its own that reads another install's API (`htcms.frontend.data.mode=api`).

### Development
22. [Building on HashtagCMS](22-building-on-hashtagcms.md) — start here to build a product or an in-house feature: every extension point, one add-on jar from start to Maven Central, selling and licences.
2. [Console Commands](02-console-commands.md) — the `./htcms` console (`cms:*` commands): install/seed, code generators, the module wizard, and data ops.
6. [Creating an Admin Module](06-creating-admin-modules.md) — add a new admin CRUD module (like Country): entity, wrapper, controller, view, and the `cms:*` generators that scaffold them.
7. [Extending HashtagCMS](07-extending-hashtagcms.md) — how the example consumer app works and how to add modules, override controllers, and swap the data provider **without modifying core**.
8. [Overriding a Shipped Admin Controller](08-overriding-admin-controllers.md) — the bean-name rule, precedence/back-off mechanism, class-naming, pitfalls, and how it's verified.
17. [Admin Permissions and Adding Your Own](17-admin-permissions.md) — how admin checks work, and adding a permission such as `export`: `@AdminAction`, `can()` / `authorize()`, `@cms.can()` in templates, read-only grants, `ModulePolicy`.
18. [Query Modules on Another Database](18-multiple-databases.md) — declare extra databases under `htcms.datasources.<name>` and name one in a Query module's Description.
19. [Events and Webhooks](19-events-and-webhooks.md) — `CmsDataChanged` after every admin save, delete, publish and sort; listen in your code or send signed webhooks (`htcms.events.webhooks`).
20. [SEO: Canonical URLs, hreflang and the Sitemap](20-seo-canonical-urls-and-sitemap.md) — one address per page (default language and platform left out), 301s, canonical and hreflang tags, load-data `meta.canonicalUrl`/`alternates`, `/sitemap.xml`.
21. [Licensing for add-on modules](21-licensing-add-ons.md) — the licence check that add-on modules can use; asleep unless an add-on brings `license-client-jvm`, no key needed for HashtagCMS itself.
11. [Frontend Rendering](11-frontend-rendering.md) — step by step how a URL becomes a page: site/category resolution → load-data → theme skeleton + hooks + module views → HTML (with status codes, module types and where their parameters come from, caching, events, and forms).

### Deployment & Maintenance
3. [Configuration](03-configuration.md) — configuration files, your `config/application.properties` and environment overrides, databases, storage, background jobs (database, Redis, SQS), log shipping, persistent login, password reset mail, schema/seed.
14. [GitHub Setup, Upgrade Workflow (`cms:upgrade`), and Release Checklist](14-github-setup-and-upgrade.md) — fresh GitHub download steps, upgrading with `cms:upgrade`, upgrading from 1.0.0 to 1.0.1, and the security hardening status.

### Reference
4. [Configuration Reference](04-config-reference.md) — every configuration key with type and default.
   - [Property Names](16-property-names.md) — the single `htcms.` prefix and the old-to-new name table.

## 🔗 Related

- **Concepts** (sites, platforms, hooks, modules, multi-site, -platform and -language): the
  [PHP developer docs](https://github.com/hashtagcms/hashtagcms/tree/master/docs) apply, starting with its
  [Key terms](https://github.com/hashtagcms/hashtagcms/blob/master/docs/00-index.md#key-terms). The Java edition
  uses the same data model and conventions.
- **Schema migrations**: [`hashtagcms-core/src/main/resources/db/hashtagcms/README.md`](../hashtagcms-core/src/main/resources/db/hashtagcms/README.md).
