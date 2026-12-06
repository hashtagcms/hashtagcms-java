# HashtagCMS — Java Edition

A headless, multi-site CMS for **Spring Boot 4 / Java 21**, shipped as **three
independently consumable libraries** plus a runnable **bundle** —
the same ergonomics as the PHP/Laravel HashtagCMS:

- **Drop-in modules** — add `api`, `admin`, and/or `frontend` to your own Spring
  Boot app; each self-wires via Spring Boot auto-configuration ("just add the
  dependency").
- **Publish & override** — define your own bean (e.g. a `CountryController`) and it
  replaces the shipped default; no forking.
- **Extendable base controllers & models** — subclass `BaseController` and
  `EloquentWrapper<T>` and get all the base behaviour.
- **Pluggable frontend data** — the frontend renders against any `LoadDataProvider`
  (in-process or remote).
- **Open source** — free to use, modify and ship (see [LICENSE](LICENSE)).

---

## Modules

| Artifact | Role |
|---|---|
| `hashtagcms-common` | Shared SPI/contracts |
| `hashtagcms-support` | Database-free helpers: web security, rate limits, HTTP client, resilience, mail, exceptions |
| `hashtagcms-core` | Entities, repositories, the Eloquent query layer, the database login |
| `hashtagcms-contract` | DTOs and contracts decoupled from JPA |
| `hashtagcms-api` | Headless load-data REST API |
| `hashtagcms-admin` | Backend admin panel (generic CRUD controllers) |
| `hashtagcms-frontend` | View rendering (Thymeleaf) |
| `hashtagcms-testkit` | Test doubles and fake providers for consumer tests |
| `hashtagcms-starter` | One dependency that brings in `api`, `admin` and `frontend` |
| `hashtagcms-bom` | Bill of Materials aligning all module versions |
| `hashtagcms-app` | Runnable **bundle** (all modules together) |
| `examples/consumer-app` | Reference consumer application demonstrating extensions |

`core`/`common` are shared libraries pulled transitively; the three **products**
are `api`, `admin`, `frontend`.

---

## Installation

This section installs the runnable bundle (`hashtagcms-app`), which has the API, the
admin panel and the site together. To add HashtagCMS to your own Spring Boot app
instead, see [Install (consumer app)](#install-consumer-app) below. The longer guide is
[docs/01-installation.md](docs/01-installation.md).

### 1. Requirements

| Requirement | Notes |
|---|---|
| JDK 21 | Run Maven under JDK 21 too (the build uses Lombok) |
| Maven 3.9+ | Builds the modules and the bundle jar |
| A database | MySQL 8, MariaDB 10.6+ or PostgreSQL 13+, or a SQLite file for a demo or small site (no server) |
| Redis | Optional and off by default. Turn it on for a shared cache (step 5) |
| Node.js | Only if you change the admin or site assets |

### 2. Get the code and build

```bash
git clone https://github.com/hashtagcms/hashtagcms-java.git
cd hashtagcms-java
mvn -DskipTests -pl hashtagcms-app -am package
```

The jar is written to `hashtagcms-app/target/hashtagcms-app-1.0.0.jar`.

### 3. Create an empty database

MySQL or MariaDB:

```bash
mysql -uroot -p -e "CREATE DATABASE hashtagcms CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;"
```

PostgreSQL:

```bash
createdb -U postgres hashtagcms
```

SQLite needs no server and nothing to create: the file is made on first use (step 4).

### 4. Point HashtagCMS at the database

Set the connection with environment variables (or copy [.env.example](.env.example) to
`.env` and edit it). The JDBC URL decides which database is used; the driver and the
migrations follow from it.

```bash
# MySQL / MariaDB
export SPRING_DATASOURCE_URL="jdbc:mysql://localhost:3306/hashtagcms"
# PostgreSQL
# export SPRING_DATASOURCE_URL="jdbc:postgresql://localhost:5432/hashtagcms"
# SQLite: one file, no server, no user name or password
# export SPRING_DATASOURCE_URL="jdbc:sqlite:./hashtagcms.db"

export SPRING_DATASOURCE_USERNAME=root
export SPRING_DATASOURCE_PASSWORD='your-db-password'
```

### 5. Choose a cache (optional)

Nothing to do by default: Redis is off and HashtagCMS caches in memory. To use Redis
instead (for example when several instances should share one cache), turn it on and
point to it:

```bash
export REDIS_ENABLED=true
export SPRING_DATA_REDIS_HOST=localhost
export SPRING_DATA_REDIS_PORT=6379
export SPRING_DATA_REDIS_PASSWORD='your-redis-password'
```

To turn caching off altogether, set `HTCMS_CACHE_ENABLED=false`.

### 6. Create the tables, the CMS data and your admin

```bash
./htcms cms:install --admin-email you@example.com --admin-password 'Choose-a-strong-one1!'
```

This creates the schema, loads the default site, languages, pages and modules, and
creates the admin account. Useful options: `--langs en,fr` to install more languages,
`--schema-only` to skip the data, and `--force` to load data into tables that already
have rows. See [`cms:install`](docs/02-console-commands.md#cmsinstall).

Or use the web installer, as in the PHP edition: start the app (step 7) on the empty
database and open `http://localhost:8082/hashtag-cms/install`.

1. Enter the **install code**. While the site is not installed, the app writes it to the
   server log at startup, in a line like
   `HashtagCMS is not installed yet. Open /install in your browser and enter this install code: ABCD-EFGH-JKLM`.
   This stops anyone else who can reach the server from finishing the install and taking
   the admin account. Each start makes a new code; set `HTCMS_INSTALLER_CODE` to choose
   it yourself (for example when several instances share one database).
2. The wizard creates the tables and loads the CMS data.
3. Enter the site title, name, domain and context, then your admin name, email and password.

Once an admin exists the installer turns itself off: `/install` redirects to the site and
its actions return 403. To remove the web installer altogether (for example on production
servers that are installed with `cms:install`), set `HTCMS_INSTALLER_ENABLED=false`.

### 7. Start the server

```bash
java -jar hashtagcms-app/target/hashtagcms-app-1.0.0.jar
# or, as a background process:  ./cms run
```

The default port is 8082 (change it with `SERVER_PORT`). Then open:

| What | URL |
|---|---|
| Website | `http://localhost:8082/hashtag-cms/` |
| Admin panel | `http://localhost:8082/hashtag-cms/admin` (sign in with the admin from step 6) |
| REST API | `http://localhost:8082/hashtag-cms/api/` |
| Health check | `http://localhost:8082/hashtag-cms/api/health-check` |

### 8. Before going to production

- Set `REMEMBER_ME_KEY` (for example `openssl rand -base64 32`), or remember-me logins
  will not survive a restart.
- Set `HTCMS_SECURITY_PASSWORD_RESET_BASE_URL` to your public site URL and configure
  `SPRING_MAIL_*` so password reset emails can be sent.
- Set `HTCMS_SECURITY_REGISTRATION_ENABLED=false` if only staff should create accounts.
- Set `HTCMS_INSTALLER_ENABLED=false` if you install with `cms:install`, so `/install`
  does not exist at all.
- To send errors to Graylog or Last9, set `HTCMS_LOG_EXPORT_ENABLED=true` and the
  `HTCMS_LOG_EXPORT_*`, `GRAYLOG_*` or `LAST9_*` variables (see `.env.example`).

### Upgrading

```bash
./htcms cms:upgrade               # download and verify the newer release jar
./htcms cms:upgrade --migrate     # then, with the new jar, apply its database changes
```

See [docs/14-github-setup-and-upgrade.md](docs/14-github-setup-and-upgrade.md).

### Troubleshooting

- **`Application jar not found`** from `./htcms`: build first (step 2).
- **Cannot connect to Redis**: you set `REDIS_ENABLED=true`; start Redis, check the `SPRING_DATA_REDIS_*` settings, or remove `REDIS_ENABLED` to cache in memory (step 5).
- **Admin login fails after install**: reset the password with
  `./htcms cms:user-password you@example.com 'New-password1!'`.
- **Trying it without a database**: see
  [docs/09-running-without-a-database.md](docs/09-running-without-a-database.md) for an
  in-memory H2 setup (evaluation only).

---

## Install (consumer app)

> Full step-by-step (bundle **and** consumer app, schema + seed):
> [docs/01-installation.md](docs/01-installation.md).

The quickest way is the starter, which brings in the API, the admin panel and the site
renderer in one dependency:

```xml
<dependency>
  <groupId>org.hashtagcms</groupId>
  <artifactId>hashtagcms-starter</artifactId>
  <version>${hashtagcms.version}</version>
</dependency>
```

To pick modules one by one, import the BOM, then add the modules you need — no per-dependency versions:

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

Artifacts are published to Maven Central under the `org.hashtagcms` group, so no extra
repository is needed. MySQL, MariaDB, PostgreSQL and SQLite are supported: the JDBC URL picks the
database. Your plain `@SpringBootApplication`
needs no `@ComponentScan`/`@EntityScan`; the modules auto-configure themselves.

---

## Overriding shipped components (publish & override)

Shipped default beans are registered `@ConditionalOnMissingBean(name = "…")`, so a
consumer bean of the same documented name wins — no duplicate mappings.

```java
// Your app: replaces the shipped /country controller entirely.
@HashtagAdminController("countryController")   // stereotype + /admin prefix, any package
@RequestMapping("/country")
public class MyCountryController extends BaseController<Country, Long> {
    public MyCountryController(CountryWrapper w) { super(w); }
    @Override protected void configure() { /* your fields/actions */ }
}
```

`@HashtagAdminController` / `@HashtagApiController` also ensure your controller keeps
the `/admin` / `/api` prefix even when it lives in your own package. Shipped
security beans (`SecurityFilterChain`, `PasswordEncoder`, …) are likewise
`@ConditionalOnMissingBean` — define your own and it takes over.

---

## Extending the base model (Eloquent)

Subclass `EloquentWrapper<T>` (in `org.hashtagcms.core.eloquent`) and declare relations;
query with the fluent `read()` builder. All base methods are exposed.

```java
@EloquentModel
public class ProductWrapper extends EloquentWrapper<Product> {
    public ProductWrapper(CategoryWrapper category) {
        super(Product.class);
        belongsTo("category", category);
        enableSoftDelete();
    }
}
// read().with(List.of("category")).where("price", Operator.GT, 100).orderByDesc("id").get();
```

Every entity extends `CrudTimeProp` (a `@MappedSuperclass` implementing
`BaseEntity`), so audit timestamps, reflective primary-key access and soft-delete
work for consumer entities automatically.

---

## Pluggable frontend data provider

The frontend depends on the `LoadDataProvider` SPI, not a concrete service:

- **Local** (default): `LocalLoadDataProvider` reads in-process from the DB.
- **Remote**: an HTTP provider that calls `/api/sites/load-data` (decoupled deploy).
- **Custom**: declare your own `LoadDataProvider` bean and it wins.

```properties
htcms.frontend.data.mode=database        # default; or api (local and remote also work)
htcms.frontend.data.api-base-url=http://localhost:8082/hashtag-cms/api   # api mode only
```

---

## Testing consumer applications (`hashtagcms-testkit`)

For testing apps that consume HashtagCMS modules, `hashtagcms-testkit` provides pre-configured test doubles so consumer integration tests run offline without external services:

- **SPI doubles**: `FakeLoadDataProvider` provides recorded call verification (`getRecordedLoadDataCalls()`) and customizable responses.

Add to test scope:
```xml
<dependency>
  <groupId>org.hashtagcms</groupId>
  <artifactId>hashtagcms-testkit</artifactId>
  <scope>test</scope>
</dependency>
```

See [`examples/consumer-app`](examples/consumer-app) for a working reference application demonstrating:
1. Overriding shipped controllers with `@HashtagAdminController`.
2. Extending Eloquent models with `CrudTimeProp` and `EloquentWrapper<T>`.
3. Swapping `LoadDataProvider` SPI implementations.
4. Integration tests running on an in-memory H2 database.

---

## Self-provisioning schema (optional)

Flyway ships in `core`, disabled by default. Enable it to let the product create/
upgrade its own tables (see `hashtagcms-core/src/main/resources/db/migration/README.md`):

```properties
spring.flyway.enabled=true
spring.flyway.baseline-on-migrate=true
```

Or provision a database on demand with the console: **`./htcms cms:install`** creates
the schema and seeds the CMS data (see [docs/02-console-commands.md](docs/02-console-commands.md#cmsinstall)).

---

## Quick start & developer workflow (`./cms` CLI)

HashtagCMS Java provides an ergonomic `./cms` CLI helper script mirroring the PHP HashtagCMS starter kit workflow:

```bash
# 1. Full production build (assets + Maven jar)
./cms build

# 2. Start the application daemon on port 8082
./cms run

# 3. Check application, port, and MySQL database status
./cms status

# 4. Rebuild modern assets (admin or frontend)
./cms assets be      # rebuild modern admin assets
./cms assets fe      # rebuild modern frontend assets
./cms assets watch   # watch mode for admin development

# 5. Run test suite
./cms test

# 6. Stop or restart the server
./cms restart
./cms stop
```

Once running, access the local endpoints:
- **Admin Panel**: [`http://localhost:8082/hashtag-cms/admin/dashboard`](http://localhost:8082/hashtag-cms/admin/dashboard)
- **Frontend**: [`http://localhost:8082/hashtag-cms/`](http://localhost:8082/hashtag-cms/)
- **REST API**: [`http://localhost:8082/hashtag-cms/api/`](http://localhost:8082/hashtag-cms/api/)

---

## Console commands (`./htcms`)

`./htcms` is the application console — the equivalent of Laravel's `php artisan`
(distinct from the `./cms` dev-workflow script above). It runs `cms:*` commands with
the web server disabled, then exits.

```bash
./htcms help                                     # list all commands
./htcms cms:install --admin-email you@co.com --admin-password 'Secret1!'
./htcms cms:user-password admin@admin.com 'S3cret!'
./htcms cms:module --name Products --controller product
./htcms cms:language-install fr,de,ar
```

Covers install/seed (`cms:install`), code generators (`cms:controller`, `cms:model`,
`cms:validator`, `cms:auth`), the module wizard (`cms:module`), and data ops
(`cms:validation`, `cms:exportdata`, `cms:importdata`,
`cms:register-modules-from-view-folder`, `cms:language-install`).

**Full reference: [docs/02-console-commands.md](docs/02-console-commands.md).**
Configuration: [docs/03-configuration.md](docs/03-configuration.md) ·
[docs/04-config-reference.md](docs/04-config-reference.md) · index:
[docs/00-index.md](docs/00-index.md).

---

## Build, run & publish

Requires JDK 21. (The build uses Lombok, so run Maven under JDK 21.)

```bash
# Using root npm commands
npm run build        # compile both be/modern and fe/modern assets
npm run build:be     # compile admin modern assets
npm run build:fe     # compile frontend modern assets
npm run dev:be       # watch admin modern assets

# Using Maven directly
mvn clean install                 # build all modules (bundle is the only fat jar)
mvn -Prelease deploy              # publish sources+javadoc, GPG-signed, to the repo
```

### Run the bundle (turnkey via Docker)

The bundle can also run against shared infrastructure from **Orbit** (MySQL + `orbit-network`).
Set up [Orbit](https://github.com/marghoobsuleman/orbit) first, then:

```bash
docker-compose up -d --build
# http://localhost:8080/hashtag-cms/   (admin /admin, api /api, frontend /)
```

