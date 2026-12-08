# HashtagCMS schema migrations (Flyway)

These scripts create and upgrade the HashtagCMS tables. They are kept apart from the
host application's own Flyway:

- **Location:** `classpath:db/hashtagcms/<database>`, so Spring Boot's Flyway, which reads
  `classpath:db/migration`, never sees them, and the host's scripts keep running as before.
- **History table:** `htcms_schema_history`, never the host's `flyway_schema_history`.
- **Existing databases:** on a database that already has the host's tables, the baseline
  is version 0, so `V1__baseline.sql` still runs and creates the CMS tables beside them.
- **Older installs:** a database installed before the CMS had its own history table
  (CMS history in `flyway_schema_history`) is picked up at the last CMS version recorded
  there, so nothing runs twice.

They run from `cms:install` (bundle, or `java -jar my-app.jar cms:install` in an app built
on the modules), the web installer, `cms:upgrade --migrate`, and at startup when
`htcms.db.migrate=true` (env `HTCMS_DB_MIGRATE`). All of these go through
`org.hashtagcms.core.db.CmsMigrations`.

## One folder per database

MySQL/MariaDB, PostgreSQL and SQLite each have their own scripts:

    db/hashtagcms/mysql/V1__baseline.sql        (MySQL 8, MariaDB)
    db/hashtagcms/postgresql/V1__baseline.sql   (PostgreSQL 13+)
    db/hashtagcms/sqlite/V1__baseline.sql       (SQLite)

The folder for the connected database is picked from the JDBC URL
(`SqlDialect.migrationLocation()`). Every new migration ships in **every** folder with the
same version number (`cms:module` writes all three). Versions may arrive out of order, so a
module app's own CMS scripts and newer core scripts can both apply.

The PostgreSQL baseline is a translation of the MySQL one: unsigned integers become
`bigint`, `tinyint` becomes `smallint`, enums become `varchar` with a CHECK constraint, and
every foreign key is `DEFERRABLE` so seeding can load tables in any order inside one
transaction. The SQLite baseline is a translation of the PostgreSQL one: generated ids are
`INTEGER PRIMARY KEY AUTOINCREMENT` (their start values go into `sqlite_sequence`), and the
foreign keys and CHECK constraints sit inside `CREATE TABLE`, since SQLite cannot add them
later.

`V1__baseline.sql` is the full structure of the reference schema (all tables and foreign
keys; the MySQL one is wrapped in `SET FOREIGN_KEY_CHECKS=0/1` so create order is
irrelevant), kept in sync with the JPA entities.

**Policy: released migrations are frozen.** Every schema change, including to tables the
baseline already created, ships as a new `V2__`, `V3__`, ... migration, never as an edit
to an earlier one. Flyway checksums applied migrations; editing a shipped one breaks
`cms:install` and `cms:upgrade` for anyone who already ran it.

## Data

`cms:install` also seeds the CMS data from `classpath:db/seed/*.json` and creates the first
admin. See `docs/02-console-commands.md` (the `cms:install` section) and
`docs/01-installation.md` at the repository root.
