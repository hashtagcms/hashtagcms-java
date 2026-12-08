# Consumer Setup Guide — from Maven dependency to a running CMS

This is a **single, self-contained** walkthrough for building your own Spring Boot
application on top of HashtagCMS: add the artifacts from Maven Central, provision a
database, and run.

Everything you need is here; deeper topics link out at the end.

**What you'll do**
1. [Prerequisites](#1-prerequisites)
2. [Add the dependencies](#2-add-the-dependencies)
3. [Create the application](#3-create-the-application)
4. [Set up the database](#4-set-up-the-database)
5. [Run & verify](#5-run--verify)
6. [Production checklist](#6-production-checklist)
7. [Troubleshooting](#7-troubleshooting)

---

## 1. Prerequisites

| Requirement | Version / notes |
|---|---|
| JDK | **21** |
| Maven | 3.9+ |
| Database | MySQL 8.x (InnoDB, `utf8mb4`), MariaDB 10.6+ or PostgreSQL 13+; or a SQLite file for a demo or small site |

> Just evaluating and don't want to set up a database server? Use a SQLite file, or in-memory H2 for
> tests: see [Running Without a Database Server](09-running-without-a-database.md), then come back here for
> the real install.

---

## 2. Add the dependencies

HashtagCMS is published to Maven Central under the **`org.hashtagcms`** group, so no extra
repository is needed. You can declare the standalone dependencies directly, or import the **BOM** to omit versions across modules:

### Everything in one dependency: the starter

```xml
<dependency>
    <groupId>org.hashtagcms</groupId>
    <artifactId>hashtagcms-starter</artifactId>   <!-- api + admin + frontend -->
    <version>1.0.0</version>
</dependency>
```

### Option A: Direct Dependencies (Standalone)

```xml
<dependencies>
    <!-- Pick the modules you need. -->
    <dependency>
        <groupId>org.hashtagcms</groupId>
        <artifactId>hashtagcms-frontend</artifactId>   <!-- server-rendered site -->
        <version>1.0.0</version>
    </dependency>
    <dependency>
        <groupId>org.hashtagcms</groupId>
        <artifactId>hashtagcms-admin</artifactId>      <!-- backend admin panel -->
        <version>1.0.0</version>
    </dependency>
    <dependency>
        <groupId>org.hashtagcms</groupId>
        <artifactId>hashtagcms-api</artifactId>        <!-- content/module REST API -->
        <version>1.0.0</version>
    </dependency>

    <!-- Standard Spring Boot app deps -->
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-web</artifactId>
    </dependency>
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-data-jpa</artifactId>
    </dependency>

    <!-- No JDBC driver needed: hashtagcms-core ships the MySQL, MariaDB, PostgreSQL and SQLite drivers. -->
</dependencies>
```

### Option B: Using the BOM

```xml
<dependencyManagement>
    <dependencies>
        <dependency>
            <groupId>org.hashtagcms</groupId>
            <artifactId>hashtagcms-bom</artifactId>
            <version>1.0.0</version>
            <type>pom</type>
            <scope>import</scope>
        </dependency>
    </dependencies>
</dependencyManagement>
```

`hashtagcms-core`, `hashtagcms-common`, `hashtagcms-support` and `hashtagcms-contract` come in transitively
(a frontend-only app gets `common`, `support` and `contract`, but no `core` and no database). Add `hashtagcms-testkit` at `test` scope if you want the CMS test helpers (fake data for your tests).

---

## 3. Create the application

A standard Spring Boot app. Thanks to additive Spring Boot auto-configuration, HashtagCMS entities and repositories are discovered automatically alongside your own application entities:

```java
@SpringBootApplication
public class MyApp {
    public static void main(String[] args) {
        SpringApplication.run(MyApp.class, args);
    }
}
```

- HashtagCMS entities (`org.hashtagcms.core.model.*`) and repositories (`org.hashtagcms.core.repo.*`) are registered additively into `AutoConfigurationPackages` — no manual `@EntityScan` or `@EnableJpaRepositories` required!
- HashtagCMS controllers, services, and security filters are contributed by **auto-configuration**. Every bean is `@ConditionalOnMissingBean`, so you can override any controller or service by declaring your own bean.

`src/main/resources/application.properties` — datasource, route prefixes, pagination:

```properties
spring.application.name=my-cms

# Database (see step 4 to create it)
spring.datasource.url=jdbc:mysql://localhost:3306/mycms
# PostgreSQL: spring.datasource.url=jdbc:postgresql://localhost:5432/mycms
spring.datasource.username=mycms
spring.datasource.password=change-me

# Keep each request's database connection only while the controller runs (the bundle's default)
spring.jpa.open-in-view=false

# CMS route prefixes
server.servlet.context-path=/
htcms.admin.prefix=/admin
htcms.api.route-prefix=api/hashtagcms

# Pagination
htcms.admin.pagination.items-per-page=20
htcms.admin.pagination.prev-sign=<<
htcms.admin.pagination.next-sign=>>
```

To customize the admin theme, labels, per-environment URLs, async logging, etc., see
[Configuration](03-configuration.md) and the [Configuration Reference](04-config-reference.md).
To add your own admin modules or override a shipped controller, see
[Extending HashtagCMS](07-extending-hashtagcms.md).

---

## 4. Set up the database

Create an empty database, then provision the schema (and reference/seed data). Two
supported routes:

### Route A — Provision with the HashtagCMS installer *(recommended: schema + seed + admin)*

The HashtagCMS bundle (`hashtagcms-app-<version>.jar`, attached to each
[GitHub release](https://github.com/hashtagcms/hashtagcms-java/releases); it is not on Maven Central)
includes the `cms:*` console. Use it **once** to provision your database, then run your own app against it.

```bash
# 1) create an empty database
mysql -uroot -p -e "CREATE DATABASE mycms CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;"

# 2) create schema + seed reference data + a known admin login
SPRING_DATASOURCE_URL="jdbc:mysql://localhost:3306/mycms" \
SPRING_DATASOURCE_USERNAME=mycms SPRING_DATASOURCE_PASSWORD=change-me \
  java -jar hashtagcms-app-<version>.jar cms:install \
    --admin-email you@co.com --admin-password 'Secret1!' \
    --site-domain http://localhost:8080
```

`--site-domain` is the scheme, host and port your app answers on: the frontend finds the site by it.
The same command works for PostgreSQL (`jdbc:postgresql://…`) and SQLite (`jdbc:sqlite:./mycms.db`); the
URL picks the migrations.

The bundle's web installer (`/install`) and its "Site is not installed" page are not part of the modules,
so in your own app this command (or Route B) is how the database gets its schema and admin.

`cms:install` creates the schema (bundled Flyway baseline), seeds the reference dataset
(sites, categories, modules, roles, `cms_modules`, …), and sets your admin. It is
idempotent. Options (`--schema-only`, `--force`, `--langs`) are documented in
[Console Commands](02-console-commands.md#cmsinstall).

### Route B — Let your app create the schema on startup (Flyway)

The migrations ship inside `hashtagcms-core`. Enable Flyway in your app to build the
schema at boot (no installer needed):

```properties
spring.flyway.enabled=true
# For an existing/non-empty database, baseline first so V1 isn't re-applied:
spring.flyway.baseline-on-migrate=true
```

This gives you the **schema**. It does **not** load the reference seed or create an
admin user — use Route A (or `cms:user-password`) for those. Route A is the smoother
path to a browsable, content-filled CMS.

---

## 5. Run & verify

```bash
./mvnw spring-boot:run
# or run your packaged jar
```

Then open your app (Spring Boot's default port is 8080 with no context path; the bundle in this repository uses 8082 and `/hashtag-cms` instead). Adjust for your `server.port`, `context-path` and prefixes:

- **Admin panel** — `http://localhost:8080/admin/dashboard`
- **Frontend** — `http://localhost:8080/`
- **REST API** — `http://localhost:8080/api/hashtagcms/` (for example `/api/hashtagcms/health-check`)

Log in with the admin you set in `cms:install`.

---

## 6. Production checklist

- [ ] A managed MySQL, MariaDB or PostgreSQL (not in-memory; SQLite only for one server); connection pool sized for your load.
- [ ] Schema provisioned by `cms:install` (or Flyway with `baseline-on-migrate`), and a
      migration strategy for upgrades.
- [ ] Redis only if you want a shared cache: set `htcms.redis.enabled=true` plus `spring.data.redis.*` (default is an in-memory cache).
- [ ] Secrets (DB password, mail and storage credentials) supplied via environment, not properties files.
- [ ] Your admin user's password set to a strong value (`cms:user-password`).
- [ ] `htcms.security.remember-me-key` (env `REMEMBER_ME_KEY`) set, so remember-me cookies survive a restart.
- [ ] `htcms.security.password-reset.base-url` set to your public URL, and `spring.mail.*` for SMTP.
- [ ] `htcms.security.registration-enabled=false` if only staff create accounts.
- [ ] Background jobs: the default `htcms.jobs.driver=database` needs nothing more; see
      [Background jobs](03-configuration.md#background-jobs) for Redis or SQS.
- [ ] Uploaded files on lasting storage: a persistent `uploads/` folder, or `htcms.storage.driver=s3`, `minio` or `gcs`.

---

## 7. Troubleshooting

| Symptom | Likely cause | Fix |
|---|---|---|
| `Table 'x' doesn't exist` at runtime | Schema not provisioned | Run `cms:install` (Route A) or enable Flyway (Route B) |
| Admin loads but has no sites/modules | Schema created but not seeded | Use `cms:install` (Route A) to load the reference dataset |
| Can't resolve `org.hashtagcms:*` artifacts | Version not yet on Maven Central, or a mirror blocks it | Check the version in step 2 and your `settings.xml` mirrors |
| Can't log in | No admin user created | `cms:install --admin-email … --admin-password …`, or `cms:user-password <email> <pwd>` |

---

## See also
- [Installation](01-installation.md) — running the turnkey bundle, and requirements.
- [Configuration](03-configuration.md) / [Configuration Reference](04-config-reference.md).
- [Extending HashtagCMS](07-extending-hashtagcms.md) — add modules, override controllers, swap the data provider.
- [Console Commands](02-console-commands.md) — `cms:install` and the other `cms:*` tools.
- [Running Without a Database](09-running-without-a-database.md) — in-memory H2 for evaluation/CI.
