# Installation Guide

There are two ways to run HashtagCMS Java:

- **A — Run the bundle** (`hashtagcms-app`): the turnkey application with all modules
  wired together. Best for evaluating, local development, or running the CMS as-is.
- **B — Add modules to your own app**: import the products (`api`, `admin`,
  `frontend`) into your existing Spring Boot application. Best for building a product
  on top of HashtagCMS.

> **Just want to try it with no database server?** Use a SQLite file
> (`SPRING_DATASOURCE_URL=jdbc:sqlite:./hashtagcms.db`): the whole CMS in one file, see
> [Running Without a Database Server](09-running-without-a-database.md). For tests and CI the same
> page covers in-memory H2.

## Requirements

| Requirement | Version / notes |
|---|---|
| JDK | **21** (the build uses Lombok; run Maven under JDK 21) |
| Maven | 3.9+ |
| Database | MySQL 8.x, MariaDB 10.6+ or PostgreSQL 13+ (the JDBC URL picks it). SQLite works too, for a demo or a small site, see [09](09-running-without-a-database.md#sqlite--a-single-file-database) |
| Redis | Optional, off by default (in-memory cache). Set `REDIS_ENABLED=true` to use it |
| Node.js | Only to rebuild admin/frontend assets (bundled via the Maven build) |

> Docker instead? `docker compose up -d --build` starts the bundle with its own MySQL; see [Docker](#docker).

---

## A — Run the bundle

### 1. Build

```bash
# builds the runnable bundle (and the modules it needs)
mvn -DskipTests -pl hashtagcms-app -am package     # or: ./cms build (also rebuilds the assets)
```

The runnable jar is `hashtagcms-app/target/hashtagcms-app-1.0.0.jar`.

Use `mvn install` only for way B, when your own app depends on these modules from your local Maven repository
(`~/.m2`). It copies the jars there, and your app keeps using those copies until you run `mvn install` again after
each change here.

### 2. Configure the database

With nothing set, the bundle connects to `jdbc:mysql://localhost:3306/hashtagcms` as `root` with no
password. Change it with environment variables, or copy [`.env.example`](../.env.example) to `.env` next to
the scripts: `./cms` and `./htcms` both load it, so the server and the CLI use the same database (git
ignores `.env`).

```bash
SPRING_DATASOURCE_URL=jdbc:mysql://localhost:3306/mycms
# PostgreSQL: SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5432/mycms
# SQLite:     SPRING_DATASOURCE_URL=jdbc:sqlite:./hashtagcms.db
SPRING_DATASOURCE_USERNAME=root
SPRING_DATASOURCE_PASSWORD=secret
```

`DB_URL`, `DB_USERNAME` and `DB_PASSWORD` work too, as shorter names for the same three settings. The
driver and the Hibernate dialect follow from the URL. You can also set `spring.datasource.*` in
`config/application.properties` next to the jar.

Domain configuration lives in `config/hashtagcms.properties`,
`config/hashtagcmsadmin.properties`, and `config/hashtagcmsapi.properties` — see
[Configuration](03-configuration.md).

### 3. Create the schema and seed data

Provision a fresh database with the console (creates schema + seeds, and sets a
known admin login):

```bash
mysql -uroot -p -e "CREATE DATABASE mycms CHARACTER SET utf8mb4;"

SPRING_DATASOURCE_URL="jdbc:mysql://localhost:3306/mycms" \
  ./htcms cms:install --admin-email you@co.com --admin-password 'Secret1!'
```

**Or use the web installer** (as in the PHP edition): skip the command, start the app
(step 4) against the empty database and open `http://localhost:8082/hashtag-cms/install`.
The browser that opens it first owns the install; anyone who opens it later sees
"installation in progress" (free it with `./htcms cms:install-unlock`, or wait 30 idle
minutes). It creates the tables, loads the CMS data, and asks for the site title, name, domain and
context and for the admin's name, email and password. It turns itself off once an admin
exists; `HTCMS_INSTALLER_ENABLED=false` removes it entirely. If you change the site context there, set `htcms.frontend.site` in
`config/hashtagcms.properties` (or `HTCMS_FRONTEND_SITE`) to the same value and restart.

See [`cms:install`](02-console-commands.md#cmsinstall) for options (`--schema-only`,
`--force`, `--langs`). If you already point at a database that has the CMS data,
skip this step.

### 4. Run

```bash
./cms run          # start the daemon on port 8082
# or:
java -jar hashtagcms-app/target/hashtagcms-app-1.0.0.jar
```

Then open:

- **Admin Panel** — `http://localhost:8082/hashtag-cms/admin/dashboard`
- **Frontend** — `http://localhost:8082/hashtag-cms/`
- **REST API** — `http://localhost:8082/hashtag-cms/api/hashtagcms/` (for example `…/api/hashtagcms/health-check`)
- **Health** — `http://localhost:8082/hashtag-cms/health` answers `Health check OK`, also before the CMS is installed, so load balancers and container probes can use it.

Log in with the admin you set in step 3.

Until the CMS is installed, every page answers **503 "Site is not installed"** with a link to
`/install` (as the PHP edition does), or a JSON body when the client asks for JSON. The installer,
the API, `/health`, static files and uploads are not blocked. Once an admin exists the check is
never made again.

### Docker

```bash
export DB_PASSWORD='choose-one' DB_ROOT_PASSWORD='choose-another'   # or put them in .env
docker compose up -d --build   # the bundle and its own MySQL 8.4
# http://localhost:8082/hashtag-cms/install   (then admin /admin, API /api/hashtagcms, site /)
```

- The MySQL database is `hashtagcms`, used by the account `hashtagcms` with `DB_PASSWORD`. Set
  `DB_PASSWORD` and `DB_ROOT_PASSWORD` before the first start; the defaults (`change-me`) are only for a
  local try-out.
- The app runs as an ordinary user (`hashtagcms`), not root.
- Uploaded media goes to the `hashtagcms-uploads` volume (`/app/uploads`), so it survives a rebuild. The
  database is in the `hashtagcms-db` volume.
- The container health check calls `/hashtag-cms/health`.
- `.dockerignore` keeps `.env`, `target/`, `node_modules/`, uploads and SQLite files out of the image.

See [Run the bundle with Docker](../README.md#run-the-bundle-with-docker) for `cms:install` inside the container.

---

## B — Add modules to your own app

Import the BOM, then add the modules you need — no per-dependency versions:

```xml
<dependencyManagement>
  <dependencies>
    <dependency>
      <groupId>org.hashtagcms</groupId>
      <artifactId>hashtagcms-bom</artifactId>
      <version>${hashtagcms.version}</version>
      <type>pom</type>
      <scope>import</scope>
    </dependency>
  </dependencies>
</dependencyManagement>

<dependencies>
  <dependency><groupId>org.hashtagcms</groupId><artifactId>hashtagcms-admin</artifactId></dependency>
  <dependency><groupId>org.hashtagcms</groupId><artifactId>hashtagcms-api</artifactId></dependency>
</dependencies>
```

Or add `hashtagcms-starter` alone to get the API, admin and frontend in one dependency.
Artifacts are published to Maven Central, so no extra repository is needed. Your plain `@SpringBootApplication` needs
no `@ComponentScan` / `@EntityScan`; the modules auto-configure themselves.

Configure the datasource, then provision the schema either with
[`cms:install`](02-console-commands.md#cmsinstall) or by enabling Flyway on startup:

```properties
spring.flyway.enabled=true
spring.flyway.baseline-on-migrate=true
```

The web installer (`/install`) and the "Site is not installed" page belong to the bundle
(`hashtagcms-app`), not to the modules: in your own app, install with `cms:install` (run with the bundle
jar, see [Consumer Setup Guide](10-consumer-setup-guide.md#4-set-up-the-database)) or Flyway.

---

## Next Steps

- [Console Commands](02-console-commands.md) — the `./htcms` console
- [Configuration](03-configuration.md) — configure your CMS
