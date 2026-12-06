# HashtagCMS schema migrations (Flyway)

The product can provision and upgrade its own schema so a consumer app does not
need Orbit's pre-seeded MySQL.

- **Disabled by default** (`spring.flyway.enabled=false`) so it never touches an
  existing Orbit database unexpectedly.
- **To enable self-provisioning** in a consumer app or the bundle:

  ```properties
  spring.flyway.enabled=true
  # For an existing (non-empty) database, baseline it first so V1 is not re-applied:
  spring.flyway.baseline-on-migrate=true
  ```

## One folder per database

MySQL/MariaDB, PostgreSQL and SQLite each have their own scripts:

    db/migration/mysql/V1__baseline.sql        (MySQL 8, MariaDB)
    db/migration/postgresql/V1__baseline.sql   (PostgreSQL 13+)
    db/migration/sqlite/V1__baseline.sql       (SQLite)

The installer, `cms:upgrade` and Spring Boot's own Flyway run pick the folder for the
connected database (`SqlDialect.migrationLocation()`); an app that sets
`spring.flyway.locations` itself keeps its own value. Every new migration ships in
**every** folder with the same version number (`cms:module` writes all three).

The PostgreSQL baseline is a translation of the MySQL one: unsigned integers become
`bigint`, `tinyint` becomes `smallint`, enums become `varchar` with a CHECK constraint, and
every foreign key is `DEFERRABLE` so seeding can load tables in any order inside one
transaction. The SQLite baseline is a translation of the PostgreSQL one: generated ids are
`INTEGER PRIMARY KEY AUTOINCREMENT` (their start values go into `sqlite_sequence`), and the
foreign keys and CHECK constraints sit inside `CREATE TABLE`, since SQLite cannot add them
later. Moving the MySQL baseline into `mysql/` keeps its name and checksum, so an
existing install's Flyway history still matches.

## Adding the baseline

Generate the baseline from the current Orbit schema and drop it here as:

    mysql/V1__baseline.sql

Then add incremental changes as `V2__*.sql`, `V3__*.sql`, … (Flyway naming).
Migrations on this classpath location (`db/migration`) are picked up automatically
when Flyway is enabled.

`V1__baseline.sql` is the full structure dump of the reference schema (all tables +
foreign keys, wrapped in `SET FOREIGN_KEY_CHECKS=0/1` so create order is irrelevant; the
PostgreSQL twin adds its foreign keys after all tables),
kept in sync with the JPA entities.

**Policy: `V1__baseline.sql` is frozen once released.** Every schema change from
here on — including to tables the baseline already created — ships as a new
`V2__`, `V3__`, ... migration, never as an edit to the baseline. Flyway checksums
already-applied migrations; editing one that's shipped breaks `mvn`/`cms:install`
for anyone who already ran it. This is also a precondition for the proposed
`cms:upgrade` command (see `docs/14-github-setup-and-upgrade.md`), which will
apply only the migrations a given install hasn't seen yet — it can't do that if
earlier migrations get rewritten in place.

## Install without enabling web-startup Flyway

`./htcms cms:install` runs this baseline programmatically **and** seeds the CMS data
(from `classpath:db/seed/*.json`) — the recommended way to provision a fresh database.
See `docs/02-console-commands.md` (the `cms:install` section) at the repository root.
