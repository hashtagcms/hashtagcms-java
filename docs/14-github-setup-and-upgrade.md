# GitHub Setup, Upgrade Workflow (`cms:upgrade`), and Release Checklist

This document covers the end-to-end journey for someone downloading **HashtagCMS Java** from GitHub, how to upgrade with **`cms:upgrade`** (a new release from GitHub plus its Flyway migrations), and the **security hardening** status.

---

## 1. Fresh Download from GitHub — What a User Does

When someone clones or downloads HashtagCMS Java from GitHub:

```bash
git clone https://github.com/hashtagcms/hashtagcms-java.git
cd hashtagcms-java
```

### Step 1: Prerequisites
- **JDK 21** (`java -version`)
- **Maven 3.9+** (`mvn -version`)
- **MySQL 8.x, MariaDB 10.6+ or PostgreSQL 13+** (or a SQLite file, or H2 in-memory, for evaluation — see [09-running-without-a-database.md](09-running-without-a-database.md))
- **Redis** *(optional, only if `REDIS_ENABLED=true`; the default cache is in memory)*

### Step 2: Configure Environment & Database
Create an empty database (MySQL shown; for PostgreSQL use `createdb mycms` and a `jdbc:postgresql://` URL) and put
its credentials in `config/application.properties`:

```bash
mysql -uroot -p -e "CREATE DATABASE mycms CHARACTER SET utf8mb4;"
cp config/application.properties.example config/application.properties
```

Set at minimum:
- `spring.datasource.url=jdbc:mysql://localhost:3306/mycms`
- `spring.datasource.username=<user>`
- `spring.datasource.password=<strong-password>`

`./htcms` uses `config/application.properties` for both the server and the CLI, so they use the same database.
With nothing set, the bundle uses `jdbc:mysql://localhost:3306/hashtagcms` as `root` with no password.
Environment variables (`SPRING_DATASOURCE_URL` and so on) override the file.

### Step 3: Build
```bash
mvn clean install        # or: ./htcms build
```

### Step 4: Provision Schema & Seed Data (Flyway + Seeder)
```bash
SPRING_DATASOURCE_URL="jdbc:mysql://localhost:3306/mycms" \
  ./htcms cms:install --admin-email admin@yourdomain.com --admin-password 'StrongPassword!'
```
This runs the Flyway migrations for the connected database (`db/hashtagcms/mysql`, `postgresql` or `sqlite`),
seeds `classpath:db/seed/*.json`, and creates the `Staff` admin account. Or skip it, start the server and
use the web installer at `/install`.

### Step 5: Run
```bash
./htcms serve
# or: java -jar hashtagcms-app/target/hashtagcms-app-<version>.jar
```
- Frontend: `http://localhost:8082/hashtag-cms/`
- Admin: `http://localhost:8082/hashtag-cms/admin/dashboard`
- API: `http://localhost:8082/hashtag-cms/api/hashtagcms/`
- Health: `http://localhost:8082/hashtag-cms/health` (probes: `/hashtag-cms/actuator/health/liveness` and `/readiness`)

Before the install, pages answer 503 "Site is not installed" with a link to `/install`.

**Or with Docker:** `docker compose up -d --build` builds the bundle and starts it with its own MySQL
(set `DB_PASSWORD` and `DB_ROOT_PASSWORD` first); see [Installation → Docker](01-installation.md#docker).

---

## 2. Upgrading (`cms:upgrade`)

A running JVM cannot load a newer jar's migrations, so an upgrade of a jar-based install is two steps:

```bash
./htcms cms:upgrade --dry-run          # show the target version and the pending Flyway migrations only
./htcms cms:upgrade                    # latest GitHub release (or --version v1.2.0)
./htcms cms:upgrade --migrate          # run again: the new jar applies its migrations and clears the caches
./htcms restart
```

The first run checks the release on GitHub (`htcms.upgrade.repository`, default `hashtagcms/hashtagcms-java`), backs
up the current jar and `config/` to `.backups/<timestamp>/`, downloads the release jar with its `.sha256` file,
verifies the checksum and puts the jar next to the current one. `./htcms` always uses the newest jar, so
the `--migrate` run already uses the new version. Your `config/application.properties` and `uploads/` are not touched.
Take a database backup before upgrading.

A git clone is upgraded with `git pull`, `./htcms build`, then `./htcms cms:upgrade --migrate`.

Applications that embed the modules bump `hashtagcms.version` (or the BOM) in their `pom.xml` and apply the new CMS
migrations on startup (`htcms.db.migrate=true`) or by running `java -jar my-app.jar cms:install` again in their
deployment step. Released migrations
(`V1__baseline.sql` and later) are never edited: every schema change is a new `V<n>__*.sql`.

### Upgrading from 1.0.0 to 1.0.1

Bump `hashtagcms.version` (or the BOM) to `1.0.1`. There are no new migrations and nothing to set: every new key
defaults to 1.0.0's behaviour.

| What | Before | 1.0.1 | Action |
|---|---|---|---|
| Festival flags on a PostgreSQL database made by HashtagCMS PHP (`boolean` columns) | saving a festival failed ("column autoplay is of type boolean") | reads and writes `boolean` and `smallint` columns | none |
| Sessions table | always `sessions`, through the main DataSource | `htcms.session.table` (default `sessions`); a DataSource bean named `htcmsSessionDataSource` is used when the app declares one | optional ([Sessions on several servers](03-configuration.md#sessions-on-several-servers)) |
| An app with a `UserDetailsService` of its own next to the library's | startup stopped ("expected single matching bean but found 2") | starts; remember-me, "Log out other devices" and the `api`-mode sign-in use the library's own user store | none |
| Rate limiter | any POST whose path *ended* in `/login`, `/contact`, `/profile`, `/publish`... was counted, an app's own `/my/login` included | only the library's own routes, by exact path, under the configured API and admin prefixes; `POST /comment/saveComment` is now counted as `comment` | none; drop a workaround such as `htcms.security.rate-limit.enabled=false` |
| Library routes around the pages | always on | `htcms.api.routes.enabled` and `htcms.frontend.public-routes.enabled` (default `true`) turn them off | optional ([Installation → Pages only](01-installation.md#a2-things-to-check-in-an-existing-app)) |
| `GET /health` | in `HomeController` | in its own `HealthController`, same address and answer | none, unless you referred to `HomeController.health()` |

---

## 3. Security hardening

Every item from the 2026-12-04 security audit was fixed before 1.0.0: the installer closes once an administrator
exists, CSRF protects the admin and web forms, the remember-me key comes from configuration, query modules bind
parameters, the Redis cache only deserialises `org.hashtagcms.`, `java.util.` and `java.time.` types, cache
management needs a Staff account, and rate limits apply to login, register, password reset, contact, newsletter,
comments and KPI routes (since 1.0.1 the library's own routes only, by exact path). Later hardening: only the first browser to open `/install` can finish it, the
password reset answers the same whether or not an email is registered, and the Docker image runs as an
ordinary user. See [SECURITY.md](../SECURITY.md) for how to report a problem.
