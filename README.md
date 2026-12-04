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
| `hashtagcms-core` | Entities, repositories, the Eloquent query layer, HTTP client, security |
| `hashtagcms-contract` | DTOs and contracts decoupled from JPA |
| `hashtagcms-api` | Headless load-data REST API |
| `hashtagcms-admin` | Backend admin panel (generic CRUD controllers) |
| `hashtagcms-frontend` | View rendering (Thymeleaf) |
| `hashtagcms-testkit` | Test doubles and fake providers for consumer tests |
| `hashtagcms-bom` | Bill of Materials aligning all module versions |
| `hashtagcms-app` | Runnable **bundle** (all modules together) |
| `examples/consumer-app` | Reference consumer application demonstrating extensions |

`core`/`common` are shared libraries pulled transitively; the three **products**
are `api`, `admin`, `frontend`.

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
repository is needed. MySQL, MariaDB and PostgreSQL are supported: the JDBC URL picks the
database. Your plain `@SpringBootApplication`
needs no `@ComponentScan`/`@EntityScan`; the modules auto-configure themselves.

---

## SSO & Social Login (Standalone Module)

For OAuth2/OpenID Connect social authentication (**Google**, **GitHub**, **Facebook**, **Apple**, **Microsoft**) and enterprise token introspection (`opaque` / `jwt` JWKS), add the companion commercial package **[`org.hashtagcms:sso-social`](https://github.com/hashtagcms/sso-social-java)**:

```xml
<dependency>
  <groupId>org.hashtagcms</groupId>
  <artifactId>sso-social</artifactId>
  <version>1.0.0</version>
</dependency>
```

- **Documentation**: See the companion package documentation in **[`sso-social/docs/`](https://github.com/hashtagcms/sso-social-java/blob/main/docs/index.md)**:
  - [Getting Started](https://github.com/hashtagcms/sso-social-java/blob/main/docs/getting-started.md) — 5-minute setup tutorial.
  - [Configuration Reference](https://github.com/hashtagcms/sso-social-java/blob/main/docs/configuration.md) — YAML properties & schema matrix.
  - [Social Providers Setup Guide](https://github.com/hashtagcms/sso-social-java/blob/main/docs/providers.md) — OAuth2 credentials for all providers.
  - [UI Integration & Login Screen Overrides](https://github.com/hashtagcms/sso-social-java/blob/main/docs/ui-integration-and-overrides.md) — Thymeleaf, SPA, and Mobile UI overrides.
  - [Callbacks, Custom Logic & Event Hooks](https://github.com/hashtagcms/sso-social-java/blob/main/docs/callbacks-and-events.md) — success/failure callbacks and Spring events.
  - [Enterprise Single Sign-On (SSO)](https://github.com/hashtagcms/sso-social-java/blob/main/docs/enterprise-sso.md) — token introspection and JWT/JWKS drivers.
  - [Commercial Licensing Guide](https://github.com/hashtagcms/sso-social-java/blob/main/docs/licensing.md) — keys, domain bindings, and 14-day trial mode.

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
cms.frontend.data.mode=local           # or remote
cms.frontend.data.api-base-url=http://localhost:8082/hashtag-cms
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

