# Installation Guide

HashtagCMS Java has three parts: the **API**, the **admin panel** and the **website** (frontend). You can run them
together as one app, or add only the parts you need to a Spring Boot app of your own. Pick the path that fits, then
follow only that section.

| | You want to | Add | Needs a database? |
|---|---|---|---|
| [A](#a-add-hashtagcms-to-your-existing-spring-boot-project) | Add the CMS to a Spring Boot app you already have | `hashtagcms-starter` (or single modules) | Yes, your app's own |
| [B](#b-start-a-new-project-that-uses-hashtagcms-as-a-dependency) | Start a new project with HashtagCMS as a dependency | `hashtagcms-starter` | Yes |
| [C](#c-clone-from-github-and-run) | Run the CMS as it is, from GitHub or Docker | Nothing: build the bundle | Yes (a SQLite file is enough to try it) |
| [D](#d-api-only) | Serve only the REST API (for a mobile app or a JavaScript site) | `hashtagcms-api` | Yes |
| [E](#e-website-only-no-database) | Serve only the website, reading content from an API | `hashtagcms-frontend` | **No** |
| [F](#f-admin-panel-only) | Serve only the admin panel | `hashtagcms-admin` | Yes |

Paths D, E and F can run on separate servers that share one database: see
[Split deployment](#split-deployment-api-admin-and-website-on-separate-servers).

The `org.hashtagcms` artifacts are on Maven Central, so paths A, B, D, E and F need no extra repository.

---

## Requirements (all paths)

| | Version / notes |
|---|---|
| JDK | **21** |
| Spring Boot | **4.2.x** (for paths A, B, D, E and F, your app's own Spring Boot version) |
| Build tool | Maven 3.9+ or Gradle 9 |
| Database | MySQL 8, MariaDB 10.6+, PostgreSQL 13+, or SQLite (one file, no server; for a demo or a small site). Not needed for path E |
| Redis | Optional and off by default: the cache is in memory |
| Node.js | Only to change the admin or site assets |

You never add a JDBC driver: `hashtagcms-core` brings the MySQL, MariaDB, PostgreSQL and SQLite drivers, and the JDBC
URL picks the database. You also don't add `hashtagcms-common`, `-support`, `-contract` or `-core` yourself: each
module brings what it needs.

### What each module brings

| Module | Brings | URLs it serves (defaults) |
|---|---|---|
| `hashtagcms-starter` | `api` + `admin` + `frontend` | all of the below |
| `hashtagcms-api` | `core` (database) | `/api/hashtagcms/...` |
| `hashtagcms-admin` | `core` (database) | `/admin/...` |
| `hashtagcms-frontend` | `contract`, `support` (no database) | `/`, `/login`, every CMS page; `/register`, `/profile`, `/password/*`, forms, blog, `/sitemap.xml`, `/health` unless `htcms.frontend.public-routes.enabled=false` |
| `hashtagcms-bom` | version alignment only | |

The website reads the database only through the API module, in the same process. So "website + database" is
`hashtagcms-frontend` + `hashtagcms-api` (the starter has both), and "website, no database" is `hashtagcms-frontend`
alone in `api` mode (path E).

### Creating the tables and the first admin

The `cms:install` command creates the CMS tables, loads the CMS data (site, languages, pages, modules, roles) and
creates your admin. Every app built on the HashtagCMS modules has it (paths A, B, D and F): build your app, then run
its own jar once with `cms:install`. It uses your app's database settings, starts without the web server, and exits
when it is done (exit code 0 on success).

```bash
./mvnw package -DskipTests                     # or: ./gradlew bootJar
java -jar target/my-site-0.0.1-SNAPSHOT.jar cms:install \
    --admin-email you@example.com --admin-password 'Choose-a-strong-one1!' \
    --site-domain http://localhost:8080
# Gradle: java -jar build/libs/my-site-0.0.1-SNAPSHOT.jar cms:install ...
```

- `--site-domain` is the scheme, host and port your app answers on. The website finds the site by it, so set it to
  your app's real address (or set `htcms.frontend.site` to the site context afterwards).
- `--site-context` names the site (for example `--site-context my-site`). Without it the context is a random UUID.
  Pass it whenever a website elsewhere will read this database through the API (path E): that website's
  `htcms.frontend.domains` maps each host to this context.
- It works on an empty database and on one that already has your own tables: the CMS tables are added beside yours.
- Run it once per database. Running it again skips tables that already have rows.
- With the bundle (path C) the same command is `./htcms cms:install`.
- Every option is in [Console Commands → cms:install](02-console-commands.md#cmsinstall).

**How the CMS keeps its tables apart from yours.** The CMS's migration scripts are in `classpath:db/hashtagcms/`
(one folder per database type) and it records them in its own table, `htcms_schema_history`. Your app's Flyway
(`db/migration`, `flyway_schema_history`) is never touched, so the two run side by side. When your app has no Flyway
scripts of its own, HashtagCMS sets `spring.flyway.enabled=false` for it; your own setting always wins.

**Keeping the tables up to date.** After you upgrade HashtagCMS, run `cms:install` again, or set
`htcms.db.migrate=true` (env `HTCMS_DB_MIGRATE=true`) to apply new CMS migrations each time the app starts. It
creates and updates tables only; the CMS data and the admin still come from `cms:install`.

---

## A. Add HashtagCMS to your existing Spring Boot project

### A1. Dependencies

Import the BOM, then add the starter (or only the modules you want, see [What each module brings](#what-each-module-brings)).

**Maven** (`pom.xml`):

```xml
<properties>
  <hashtagcms.version>1.0.1</hashtagcms.version>
</properties>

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
  <dependency>
    <groupId>org.hashtagcms</groupId>
    <artifactId>hashtagcms-starter</artifactId>
  </dependency>
</dependencies>
```

**Gradle** (`build.gradle`):

```groovy
dependencies {
    implementation platform('org.hashtagcms:hashtagcms-bom:1.0.1')
    implementation 'org.hashtagcms:hashtagcms-starter'
}
```

Your `@SpringBootApplication` class needs nothing extra: no `@ComponentScan`, `@EntityScan` or
`@EnableJpaRepositories`. HashtagCMS adds its own entities and repositories next to yours, and your own entities keep
working.

### A2. Things to check in an existing app

**Where the CMS lives (context path and prefixes).** `server.servlet.context-path` applies to your whole app, so it
moves your own URLs too. To move only the CMS, change its prefixes:

```properties
htcms.admin.prefix=/admin              # the admin panel
htcms.api.route-prefix=api/hashtagcms  # the REST API
```

**Who owns `/`.** The website serves `/` (the CMS home page) and every path your app doesn't map. Your own mappings,
such as `/shop` or `/account/orders`, still win, because a fixed path beats the website's catch-all. Only `/` itself
can't be shared: if your app also maps `/`, requests to it fail with "Ambiguous handler methods mapped for '/'". Remove
one of the two, or leave out the website (add `hashtagcms-api` and `hashtagcms-admin` instead of the starter).

**Pages only.** An app that wants HashtagCMS to draw its pages and nothing else (it has its own sign-up, profile,
blog, sitemap or health address, and publishes no headless API) can turn the rest off:

```properties
htcms.api.routes.enabled=false               # no /api/hashtagcms/** route (the cache API included)
htcms.frontend.public-routes.enabled=false   # no /register, /profile, /password/*, forms, analytics, blog list
                                             # and story, /sitemap.xml, /health
```

Their controllers are not made, so their addresses are free for your own; the services behind them (the
load-data provider, the gateways, `PasswordResetService`) stay available to call. The pages, `/login` and the admin
panel are not affected. Keep `htcms.api.routes.enabled=true` on a server that a website in `api` mode (path E) or a
mobile app calls. The rate limiter counts only these library routes, by exact path, so your own `/account/login` or
`/my/contact` is never limited by it.

**Security.** The admin panel secures itself: every page under `/admin` needs a signed-in staff user, and guests are
sent to its sign-in page at `/admin/login`, which also has forgot and reset password, remember-me and logout
(`/admin/logout`). Visitor accounts can't sign in there. This stays in force when your app defines its own
`SecurityFilterChain`, so your rules can't leave the admin open by accident. To replace the admin's security with your
own, declare a `SecurityFilterChain` bean named `htcmsAdminSecurityFilterChain`.

The website's sign-in (`/login`, `/logout`) is HashtagCMS's default security for the rest of the app. It steps aside
as soon as your app defines its own `SecurityFilterChain`; your chain then decides about every path outside `/admin`.
HashtagCMS signs people in against its own `users` table.

**Database tables and Flyway.** The CMS tables go into your app's database (its `spring.datasource`). Run
`cms:install` once ([above](#creating-the-tables-and-the-first-admin)). It doesn't matter whether the database already
has your tables or whether your app uses Flyway: the CMS has its own scripts and history table, and leaves yours alone.

### A3. Configure

Add to your `application.properties` only what differs from the defaults:

```properties
# Recommended: no database session held open while a page is drawn (the bundle's default)
spring.jpa.open-in-view=false

# The website finds the site by the request's host. When the host isn't the site's domain
# from cms:install, map it, or set a default site context:
htcms.frontend.domains=www.example.com=my-site
# htcms.frontend.site=my-site
```

Every key is in the [Configuration Reference](04-config-reference.md).

### A4. Install, run, check

1. Build your app and run `cms:install` with its jar ([Creating the tables and the first admin](#creating-the-tables-and-the-first-admin)).
2. Start your app as usual (`./mvnw spring-boot:run` or `./gradlew bootRun`).
3. Open (Spring Boot's default port 8080, no context path):

| What | URL |
|---|---|
| Website | `http://localhost:8080/` |
| Admin | `http://localhost:8080/admin` (sends you to `/admin/login`; sign in with the admin from `cms:install`) |
| API | `http://localhost:8080/api/hashtagcms/health-check` answers `{"result":"okay"}` |
| Health | `http://localhost:8080/health` answers `Health check OK`; for Docker or Kubernetes, `/actuator/health/liveness` and `/actuator/health/readiness` ([Health checks](03-configuration.md#health-checks)) |

---

## B. Start a new project that uses HashtagCMS as a dependency

### B1. Create the project

Use [start.spring.io](https://start.spring.io) with **Spring Boot 4.2.x**, **Java 21**, and Maven or Gradle (Groovy).
You don't need to pick any dependencies there: the starter brings web, security, JPA and Thymeleaf. Or write the
files below by hand.

### B2. Build file

**Maven** (`pom.xml`, complete):

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
  <modelVersion>4.0.0</modelVersion>

  <parent>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-parent</artifactId>
    <version>4.2.0</version>
    <relativePath/>
  </parent>

  <groupId>com.example</groupId>
  <artifactId>my-site</artifactId>
  <version>0.0.1-SNAPSHOT</version>

  <properties>
    <java.version>21</java.version>
    <hashtagcms.version>1.0.1</hashtagcms.version>
  </properties>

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
    <dependency>
      <groupId>org.hashtagcms</groupId>
      <artifactId>hashtagcms-starter</artifactId>
    </dependency>
  </dependencies>

  <build>
    <plugins>
      <plugin>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-maven-plugin</artifactId>
      </plugin>
    </plugins>
  </build>
</project>
```

**Gradle** (`settings.gradle` holds `rootProject.name = 'my-site'`; `build.gradle`, complete):

```groovy
plugins {
    id 'java'
    id 'org.springframework.boot' version '4.2.0'
}

group = 'com.example'
version = '0.0.1-SNAPSHOT'

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

repositories {
    mavenCentral()
}

dependencies {
    implementation platform('org.hashtagcms:hashtagcms-bom:1.0.1')
    implementation 'org.hashtagcms:hashtagcms-starter'
}
```

### B3. Application class and settings

`src/main/java/com/example/site/MySiteApplication.java`:

```java
package com.example.site;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class MySiteApplication {
    public static void main(String[] args) {
        SpringApplication.run(MySiteApplication.class, args);
    }
}
```

`src/main/resources/application.properties`:

```properties
spring.application.name=my-site

spring.datasource.url=jdbc:mysql://localhost:3306/mycms
# PostgreSQL: jdbc:postgresql://localhost:5432/mycms    SQLite: jdbc:sqlite:./mycms.db
spring.datasource.username=mycms
spring.datasource.password=change-me

spring.jpa.open-in-view=false
```

### B4. Install, run, check

```bash
# 1. an empty database (MySQL; PostgreSQL: createdb mycms; SQLite needs nothing)
mysql -uroot -p -e "CREATE DATABASE mycms CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;"

# 2. tables, CMS data and your admin, with your app's own jar
./mvnw package -DskipTests    # or: ./gradlew bootJar  (then build/libs/...)
java -jar target/my-site-0.0.1-SNAPSHOT.jar cms:install \
    --admin-email you@example.com --admin-password 'Choose-a-strong-one1!' \
    --site-context my-site --site-domain http://localhost:8080

# 3. run
./mvnw spring-boot:run        # or: ./gradlew bootRun
```

Check the same URLs as in [A4](#a4-install-run-check): the website at `http://localhost:8080/`, the admin at
`/admin`, the API at `/api/hashtagcms/health-check`.

---

## C. Clone from GitHub and run

This runs the **bundle** (`hashtagcms-app`): API, admin and website in one jar, plus the web installer, the `cms:*`
console and the "Site is not installed" page.

### 1. Get the code and build

```bash
git clone https://github.com/hashtagcms/hashtagcms-java.git
cd hashtagcms-java
mvn -DskipTests -pl hashtagcms-app -am package    # the bundle jar only
# or: mvn -DskipTests install                     # also copies every module to ~/.m2, for paths A, B, D, E and F
```

The jar is `hashtagcms-app/target/hashtagcms-app-<version>.jar`. (`./htcms build` does the same after rebuilding the
assets.)

### 2. Point it at a database

Copy [`config/application.properties.example`](../config/application.properties.example) to
`config/application.properties` and set your database. `./htcms` (the server and the CMS
commands) uses it, and git ignores it. Every other setting keeps its default unless you set it there (see
[Configuration](03-configuration.md#your-settings-configapplicationproperties)).

```properties
spring.datasource.url=jdbc:mysql://localhost:3306/hashtagcms
# PostgreSQL: jdbc:postgresql://localhost:5432/hashtagcms
# SQLite (no server, nothing to create): jdbc:sqlite:./hashtagcms.db
spring.datasource.username=root
spring.datasource.password=secret
```

With nothing set, the bundle uses `jdbc:mysql://localhost:3306/hashtagcms` as `root` with no password. For MySQL,
MariaDB or PostgreSQL, create the empty database first (as in [B4](#b4-install-run-check)).

### 3. Install

```bash
./htcms cms:install --admin-email you@example.com --admin-password 'Choose-a-strong-one1!'
```

Or skip the command and use the **web installer**: start the server (step 4) and open
`http://localhost:8082/hashtag-cms/install`. It creates the tables, loads the CMS data, and asks for the site and your
admin. The first browser to open it owns the install; others see "installation in progress" (free it with
`./htcms cms:install-unlock`, or wait 30 idle minutes). It turns itself off once an admin exists;
`htcms.installer.enabled=false` removes it.

### 4. Run and check

```bash
./htcms serve     # in the background (./htcms status, ./htcms stop); or: java -jar hashtagcms-app/target/hashtagcms-app-<version>.jar
```

| What | URL |
|---|---|
| Website | `http://localhost:8082/hashtag-cms/` |
| Admin | `http://localhost:8082/hashtag-cms/admin` |
| API | `http://localhost:8082/hashtag-cms/api/hashtagcms/health-check` |
| Health | `http://localhost:8082/hashtag-cms/health` (works before install too); probes at `/hashtag-cms/actuator/health/liveness` and `/hashtag-cms/actuator/health/readiness` |

The port is `server.port` (8082) and the path is `server.servlet.context-path` (`/hashtag-cms`; set `/` to serve
from the root), both in `config/application.properties`. Until the CMS is installed, pages answer 503 "Site is not installed" with a link to `/install`.

Day-to-day commands are in [RUNNING.md](../RUNNING.md).

### Docker

```bash
export DB_PASSWORD='choose-one' DB_ROOT_PASSWORD='choose-another'
docker compose up -d --build        # the bundle and its own MySQL 8.4
docker compose exec app java -jar app.jar cms:install --admin-email you@example.com --admin-password 'Choose-a-strong-one1!'
# or open http://localhost:8082/hashtag-cms/install
```

Same port and path as above. Uploaded media is kept in the `hashtagcms-uploads` volume and the database in
`hashtagcms-db`. To use a database you already run, delete the `db` service and set `SPRING_DATASOURCE_URL`.

---

## D. API only

A server that answers only the REST API: for a mobile app, a JavaScript site, or a website on another server
(path E).

**Maven:**

```xml
<dependency>
  <groupId>org.hashtagcms</groupId>
  <artifactId>hashtagcms-api</artifactId>
</dependency>
```

**Gradle:**

```groovy
implementation platform('org.hashtagcms:hashtagcms-bom:1.0.1')
implementation 'org.hashtagcms:hashtagcms-api'
```

The rest of the build file and the application class are as in
[B](#b-start-a-new-project-that-uses-hashtagcms-as-a-dependency).

**Settings:**

```properties
spring.datasource.url=jdbc:mysql://localhost:3306/mycms
spring.datasource.username=mycms
spring.datasource.password=change-me
spring.jpa.open-in-view=false

htcms.api.route-prefix=api/hashtagcms   # the default; blank serves the API from the root
htcms.api.etag.enabled=true             # the default: GET answers carry an ETag, and If-None-Match gets 304
# Only when a website in api mode (path E) reads this API: the same key on both sides
htcms.api.internal-key=${HTCMS_API_INTERNAL_KEY:}
```

**Install:** build the app and run `cms:install` with its jar, as in [B4](#b4-install-run-check). Pass
`--site-context` (for example `my-site`): a website in api mode (path E) needs it, and the `?site=` below is that
context.

**Check it works:**

```bash
curl http://localhost:8080/api/hashtagcms/health-check
# {"result":"okay"}
curl "http://localhost:8080/api/hashtagcms/public/configs/v1/site-configs?site=<site context>"
```

`/` answers 404 on an API-only server: there is no website.

**Tokens.** `public/...` routes need no token. A visitor signs in with
`POST /api/hashtagcms/public/user/v1/login` (JSON `{"email": "...", "password": "..."}`), which returns
`token.access_token`. Send it as `Authorization: Bearer <token>` to the `user/...` routes, such as
`POST /api/hashtagcms/user/v1/logout`. Without a token they answer 401.

**CORS.** HashtagCMS sets no CORS rules. If a browser page on another origin calls the API, allow that origin in your
app:

```java
@Configuration
public class CorsConfig implements WebMvcConfigurer {
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/hashtagcms/**")
                .allowedOrigins("https://app.example.com")
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .exposedHeaders("ETag");
    }
}
```

The endpoints have the same paths and JSON as the PHP edition's API.

---

## E. Website only (no database)

The website alone, with no database of its own: every page, setting and sign-in comes from a HashtagCMS API over HTTP
(a Java one from path A, B, C or D, or a PHP one). There is nothing to install on this server.

**Maven:**

```xml
<dependency>
  <groupId>org.hashtagcms</groupId>
  <artifactId>hashtagcms-frontend</artifactId>
</dependency>
```

**Gradle:**

```groovy
implementation platform('org.hashtagcms:hashtagcms-bom:1.0.1')
implementation 'org.hashtagcms:hashtagcms-frontend'
```

No `spring.datasource` settings: the jar has no JDBC driver, JPA or Flyway in it.

**Settings:**

```properties
htcms.frontend.data.mode=api
# The API's base URL, including its prefix (for the bundle: .../hashtag-cms/api/hashtagcms)
htcms.frontend.data.api-base-url=https://api.example.com/api/hashtagcms
# Every host this website answers on, mapped to its site context (required in api mode)
htcms.frontend.domains=www.example.com=my-site,localhost=my-site
# The same key as the API's htcms.api.internal-key (recommended)
htcms.api.internal-key=${HTCMS_API_INTERNAL_KEY:}
# Where staff go after signing in here, when the admin runs elsewhere (else: the home page)
# htcms.admin.url=https://admin.example.com/admin
```

One website can serve several sites: list each host with its site's context in `htcms.frontend.domains`
(`www.shop.example=shop,www.blog.example=blog`). A port and a leading `www.` don't count, so
`example.com=my-site` also covers `www.example.com:8080`.

Without `htcms.frontend.data.mode=api` the app refuses to start and says why, since it has no database to read.
Without the internal key it starts with a warning, and the API then hides login-required content from this website
and rate-limits all its visitors as one.

**Check it works:** `http://localhost:8080/` shows the home page, and `http://localhost:8080/health` answers
`Health check OK` (unless `htcms.frontend.public-routes.enabled=false`; then use `/actuator/health`).

The website keeps its own copy of the API's answers (site config 60 minutes, pages 30 minutes). How to shorten that,
or clear it after an edit, is in [Headless Frontend → Caching](15-headless-frontend.md#caching-in-api-mode).

---

## F. Admin panel only

### F1. Dependencies and settings

**Maven:**

```xml
<dependency>
  <groupId>org.hashtagcms</groupId>
  <artifactId>hashtagcms-admin</artifactId>
</dependency>
```

**Gradle:**

```groovy
implementation platform('org.hashtagcms:hashtagcms-bom:1.0.1')
implementation 'org.hashtagcms:hashtagcms-admin'
```

**Settings:**

```properties
spring.datasource.url=jdbc:mysql://localhost:3306/mycms
spring.datasource.username=mycms
spring.datasource.password=change-me
spring.jpa.open-in-view=false
htcms.admin.prefix=/admin   # the default
```

**Install:** build the app and run `cms:install` with its jar, as in [B4](#b4-install-run-check). Pass
`--site-context` (for example `my-site`) when a website in api mode (path E) will show this site.

### F2. Sign in

Open `http://localhost:8080/admin`. It sends you to the admin's own sign-in page, `/admin/login`; sign in with the
admin from `cms:install`, and the dashboard opens. Forgot password, remember-me and logout are there too, so an
admin-only server needs nothing else.

---

## Split deployment: API, admin and website on separate servers

Each part runs as its own small Spring Boot app (paths D, F and E), and the API and admin share one database:

```
   admin server (F)  hashtagcms-admin ──────┐
                                            ├── database
   api server (D)    hashtagcms-api ────────┘
          ▲
          │ HTTP: htcms.frontend.data.api-base-url + the internal key
          │
   web server (E)    hashtagcms-frontend, no database
```

The web server can read the database directly instead: give it `hashtagcms-frontend` **and** `hashtagcms-api`, the
database settings, and leave `htcms.frontend.data.mode` at its default (`database`).

Sample settings (environment variables work as well, for example `HTCMS_FRONTEND_DATA_MODE=api`):

**api server**

```properties
server.port=8080
spring.datasource.url=jdbc:mysql://db:3306/hashtagcms
spring.datasource.username=hashtagcms
spring.datasource.password=${DB_PASSWORD}
htcms.api.internal-key=${HTCMS_API_INTERNAL_KEY}
```

**admin server**

```properties
server.port=8080
spring.datasource.url=jdbc:mysql://db:3306/hashtagcms
spring.datasource.username=hashtagcms
spring.datasource.password=${DB_PASSWORD}
```

**web server**

```properties
server.port=8080
htcms.frontend.data.mode=api
htcms.frontend.data.api-base-url=http://api:8080/api/hashtagcms
htcms.frontend.domains=www.example.com=my-site
htcms.api.internal-key=${HTCMS_API_INTERNAL_KEY}
htcms.admin.url=https://admin.example.com/admin   # staff go there after signing in on the website
```

Things to plan for:

- **Uploaded media.** The admin saves uploads on its own disk by default. When the website runs elsewhere, use shared
  storage: `htcms.storage.driver=s3`, `minio` or `gcs` (see
  [Configuration → Media & File Storage](03-configuration.md#media--file-storage-pluggable-drivers)).
- **Caches.** Each server caches in its own memory. An edit in the admin reaches the website when its copy expires;
  see [Headless Frontend → Caching](15-headless-frontend.md#caching-in-api-mode) for shorter lifetimes and clearing.
- **Background jobs** (site clone, language copy) belong to the admin module and run on the admin server, with the
  default `htcms.jobs.driver=database`; see [Configuration → Background jobs](03-configuration.md#background-jobs).

### docker-compose example

The folders `api-server`, `admin-server` and `web-server` are the three apps (each built with `mvn package` first).
The admin app's image also runs `cms:install` once. Each app folder has this `Dockerfile`:

```dockerfile
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY target/*.jar app.jar
ENTRYPOINT ["java", "-jar", "app.jar"]
```

`docker-compose.yml`:

```yaml
services:
  db:
    image: mysql:8.4
    environment:
      MYSQL_DATABASE: hashtagcms
      MYSQL_USER: hashtagcms
      MYSQL_PASSWORD: ${DB_PASSWORD:-change-me}
      MYSQL_ROOT_PASSWORD: ${DB_ROOT_PASSWORD:-change-me-root}
    volumes:
      - db-data:/var/lib/mysql
    healthcheck:
      test: ["CMD-SHELL", "mysqladmin ping -h localhost -u hashtagcms -p\"$$MYSQL_PASSWORD\""]
      interval: 5s
      retries: 20

  # Run once: docker compose --profile install run --rm install
  install:
    profiles: ["install"]
    build: ./admin-server
    depends_on:
      db: { condition: service_healthy }
    environment:
      SPRING_DATASOURCE_URL: jdbc:mysql://db:3306/hashtagcms
      SPRING_DATASOURCE_USERNAME: hashtagcms
      SPRING_DATASOURCE_PASSWORD: ${DB_PASSWORD:-change-me}
    command: ["cms:install", "--admin-email", "you@example.com", "--admin-password", "${ADMIN_PASSWORD:-Change-me-now1!}",
              "--site-context", "my-site", "--site-domain", "http://localhost:8080"]

  api:
    build: ./api-server
    depends_on:
      db: { condition: service_healthy }
    ports: ["8081:8080"]
    environment: &db
      SERVER_PORT: 8080
      SPRING_DATASOURCE_URL: jdbc:mysql://db:3306/hashtagcms
      SPRING_DATASOURCE_USERNAME: hashtagcms
      SPRING_DATASOURCE_PASSWORD: ${DB_PASSWORD:-change-me}
      HTCMS_API_INTERNAL_KEY: ${HTCMS_API_INTERNAL_KEY:-change-me-too}

  admin:
    build: ./admin-server
    depends_on:
      db: { condition: service_healthy }
    ports: ["8082:8080"]
    environment: *db

  web:
    build: ./web-server
    depends_on: [api]
    ports: ["8080:8080"]
    environment:
      SERVER_PORT: 8080
      HTCMS_FRONTEND_DATA_MODE: api
      HTCMS_FRONTEND_DATA_API_BASE_URL: http://api:8080/api/hashtagcms
      HTCMS_FRONTEND_DOMAINS: localhost=my-site
      HTCMS_API_INTERNAL_KEY: ${HTCMS_API_INTERNAL_KEY:-change-me-too}

volumes:
  db-data:
```

```bash
docker compose --profile install run --rm install   # once
docker compose up -d --build
# website http://localhost:8080/   admin http://localhost:8082/admin   API http://localhost:8081/api/hashtagcms/health-check
```

---

## Before going to production (all paths)

- Set `htcms.security.remember-me-key` (`REMEMBER_ME_KEY`, for example from `openssl rand -base64 32`), or remember-me
  logins don't survive a restart.
- Set `htcms.security.password-reset.base-url` to your public URL and configure `spring.mail.*`, so reset emails go out.
- Set `htcms.security.registration-enabled=false` if only staff should create accounts.
- Bundle only: set `HTCMS_INSTALLER_ENABLED=false` if you install with `cms:install`.
- Keep uploads on lasting storage: a persistent `uploads/` folder, or `htcms.storage.driver=s3`, `minio` or `gcs`.
- Give the admin a strong password (`cms:user-password <email> <password>`).
- Several servers or containers: sessions are already shared through the database (the default,
  [Sessions on several servers](03-configuration.md#sessions-on-several-servers)); also give every server the same
  `REMEMBER_ME_KEY` and shared uploads storage.
- Point the load balancer or Kubernetes at `/actuator/health/readiness` (503 while the database is down) and
  `/actuator/health/liveness` ([Health checks](03-configuration.md#health-checks)).

## Troubleshooting

| Symptom | Cause | Fix |
|---|---|---|
| `Could not find artifact org.hashtagcms:...` | A wrong version, or a mirror in `settings.xml` blocks Maven Central | Check the version, and that your mirror passes through Maven Central |
| The website answers 404 "No site matches this domain" | Several sites, and the request's host is none of their domains | Set the site's domain in the admin, `htcms.frontend.domains=<host>=<context>` or `htcms.frontend.site=<context>`, or install with the right `--site-domain` |
| `Ambiguous handler methods mapped for '/'` | Your app and the website both map `/` | See [Who owns `/`](#a2-things-to-check-in-an-existing-app) |
| `no such table` for a CMS table | Tables not created | Run `cms:install` with your app's jar, or set `htcms.db.migrate=true` |
| Admin opens but has no sites or modules | Tables created by `htcms.db.migrate`, CMS data not loaded | Run `cms:install` once |
| A website-only app stops at startup asking for `api` mode | `htcms.frontend.data.mode` not set | Set it to `api`, with `api-base-url` and `domains` (path E) |
| Can't sign in | No admin yet | `cms:install --admin-email ... --admin-password ...`, or `cms:user-password <email> <password>` |

## Next steps

- [Configuration](03-configuration.md) and the [Configuration Reference](04-config-reference.md)
- [Console Commands](02-console-commands.md): `cms:install` and the other `cms:*` commands
- [Extending HashtagCMS](07-extending-hashtagcms.md): your own admin modules, overriding shipped controllers
- [Headless Frontend](15-headless-frontend.md): how `api` mode works
- [Running Without a Database Server](09-running-without-a-database.md): SQLite and in-memory H2
