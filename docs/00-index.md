# HashtagCMS Java — Developer Documentation

Documentation for **HashtagCMS Java** — the Spring Boot 4 /
Java 21 port of HashtagCMS. It follows the same structure as the
[PHP HashtagCMS docs](https://github.com/hashtagcms/hashtagcms/tree/master/docs);
pages are added here as topics are ported.

## 📚 Documentation

### Getting Started
- [Overview & modules](../README.md) — what HashtagCMS Java is, the module layout, and the `./cms` / `./htcms` workflows.
- ⭐ [Consumer Setup Guide](10-consumer-setup-guide.md) — **start here to build your own app**: Maven dependency → database → run, end to end.
1. [Installation Guide](01-installation.md) — run the bundle or add modules to your app; schema + seed.
   - [Running Without a Database](09-running-without-a-database.md) — in-memory H2 for evaluation, dev, and CI (no DB to create or seed).
   - [Headless Frontend](15-headless-frontend.md) — run the frontend with no database, on the API alone (`htcms.frontend.data.mode=api`). Design and plan.

### Development
2. [Console Commands](02-console-commands.md) — the `./htcms` console (`cms:*` commands): install/seed, code generators, the module wizard, and data ops.
6. [Creating an Admin Module](06-creating-admin-modules.md) — add a new admin CRUD module (like Country): entity, wrapper, controller, view, and the `cms:*` generators that scaffold them.
7. [Extending HashtagCMS](07-extending-hashtagcms.md) — how the example consumer app works and how to add modules, override controllers, and swap the data provider **without modifying core**.
8. [Overriding a Shipped Admin Controller](08-overriding-admin-controllers.md) — the bean-name rule, precedence/back-off mechanism, class-naming, pitfalls, and how it's verified.
17. [Admin Permissions and Adding Your Own](17-admin-permissions.md) — how admin checks work, and adding a permission such as `export`: `@AdminAction`, `can()` / `authorize()`, `@cms.can()` in templates, read-only grants, `ModulePolicy`.
18. [Query Modules on Another Database](18-multiple-databases.md) — declare extra databases under `htcms.datasources.<name>` and name one in a Query module's Description.
11. [Frontend Rendering](11-frontend-rendering.md) — step by step how a URL becomes a page: site/category resolution → load-data → theme skeleton + hooks + module views → HTML (with status codes, module types, events, and forms).

### Deployment & Maintenance
3. [Configuration](03-configuration.md) — configuration files, environment overrides, persistent login, schema/seed.
14. [GitHub Setup, Upgrade Workflow (`cms:upgrade`), and Release Checklist](14-github-setup-and-upgrade.md) — fresh GitHub download steps, `cms:upgrade` design, and security hardening items.

### Reference
4. [Configuration Reference](04-config-reference.md) — every configuration key with type and default.
   - [Property Names](16-property-names.md) — the single `htcms.` prefix and the old-to-new name table.

## 🔗 Related

- **Concepts** (sites, platforms, zones, modules, hooks, multi-site/-platform/-language):
  the [PHP developer docs](https://github.com/hashtagcms/hashtagcms/tree/master/docs)
  apply — the Java edition mirrors the same data model and conventions.
- **Schema migrations**: [`hashtagcms-core/src/main/resources/db/migration/README.md`](../hashtagcms-core/src/main/resources/db/migration/README.md).
