# Installation Guide

There are two ways to run HashtagCMS Java:

- **A — Run the bundle** (`hashtagcms-app`): the turnkey application with all modules
  wired together. Best for evaluating, local development, or running the CMS as-is.
- **B — Add modules to your own app**: import the products (`api`, `admin`,
  `frontend`) into your existing Spring Boot application. Best for building a product
  on top of HashtagCMS.

> **Just want to try it, or run tests/CI with no database to set up?** See
> [Running Without a Database](09-running-without-a-database.md) — an in-memory H2 setup
> where the schema is auto-created and nothing needs provisioning (evaluation/dev only).

## Requirements

| Requirement | Version / notes |
|---|---|
| JDK | **21** (the build uses Lombok; run Maven under JDK 21) |
| Maven | 3.9+ |
| MySQL | 8.x (schema uses InnoDB, `utf8mb4`) |
| Redis | Optional; used for caching when `cache.enabled=true` |
| Node.js | Only to rebuild admin/frontend assets (bundled via the Maven build) |

> The bundle can also run against shared infrastructure from
> [Orbit](https://github.com/marghoobsuleman/orbit) (MySQL + `orbit-network`).

---

## A — Run the bundle

### 1. Build

```bash
# full build (assets + all module jars); the bundle is the only fat jar
mvn clean install                       # or: ./cms build
```

The runnable jar is `hashtagcms-app/target/hashtagcms-app-1.0-SNAPSHOT.jar`.

### 2. Configure the database

Set the datasource in `hashtagcms-app/src/main/resources/application.properties`
(or via environment variables), e.g.:

```properties
spring.datasource.url=jdbc:mysql://localhost:3306/mycms
spring.datasource.username=root
spring.datasource.password=secret
```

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

See [`cms:install`](02-console-commands.md#cmsinstall) for options (`--schema-only`,
`--force`, `--langs`). If you already point at a pre-seeded database (e.g. Orbit),
skip this step.

### 4. Run

```bash
./cms run          # start the daemon on port 8082
# or:
java -jar hashtagcms-app/target/hashtagcms-app-1.0-SNAPSHOT.jar
```

Then open:

- **Admin Panel** — `http://localhost:8082/hashtag-cms/admin/dashboard`
- **Frontend** — `http://localhost:8082/hashtag-cms/`
- **REST API** — `http://localhost:8082/hashtag-cms/api/`

Log in with the admin you set in step 3.

### Docker (turnkey)

```bash
docker-compose up -d --build
# http://localhost:8080/hashtag-cms/   (admin /admin, api /api, frontend /)
```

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

Artifacts are published to a private/commercial Maven repository — add it (with your
access token) to your `~/.m2/settings.xml`. Your plain `@SpringBootApplication` needs
no `@ComponentScan` / `@EntityScan`; the modules auto-configure themselves.

Configure the datasource, then provision the schema either with
[`cms:install`](02-console-commands.md#cmsinstall) or by enabling Flyway on startup:

```properties
spring.flyway.enabled=true
spring.flyway.baseline-on-migrate=true
```

---

## Next Steps

- [Console Commands](02-console-commands.md) — the `./htcms` console
- [Configuration](03-configuration.md) — configure your CMS
