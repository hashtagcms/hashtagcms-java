# HashtagCMS Java: Modular Maven Central Release Plan

Status: in progress. Written 2026-12-04.

Decided so far: public repo **`github.com/hashtagcms/hashtagcms-java`** (2026-12-04); 1.0.0 targets **Spring Boot 4.2** (2026-12-04).

Progress (2026-12-04): licence removed (Apache 2.0), packages renamed to `org.hashtagcms.*`, upgraded to Spring Boot 4.2.0 (Jackson 3, Spring Shell 4, Resilience4j `resilience4j-spring-boot4`; Spring Cloud and `bootstrap.properties` dropped). Steps 1, 2, 4 and 5 are done, plus the bootstrap part of step 7. Next: step 3 (fold `common` into `core`), then step 6 onward.

Goal: publish `hashtagcms-java` as fully open-source, modular artifacts on Maven Central under
`org.hashtagcms`, so a Spring Boot app can add only the API, only the frontend, only the admin
panel, or everything at once.

---

## 0. TL;DR

The repository is **already a multi-module Maven reactor** with most of the target shape in place:
`common, core, contract, api, admin, frontend, testkit, app, bom`, and every library module already
registers a Spring Boot auto-configuration. A `release` profile already attaches sources and
javadoc, signs with GPG and uses the Central Portal plugin (copied from `workflows`).

So this is not a restructure. It is a cleanup in five areas:

1. **Remove the commercial licensing layer** (license-client, `*LicenseGuard` beans, `public.key` in
   six jars, EULA in POM/LICENSE/NOTICE/docs) and relicense.
2. **Fix module boundaries** so "API only", "frontend only" and "admin only" actually work in
   isolation (contract must not depend on core, per-module security chains, kill switches,
   optional Redis, no `bootstrap.properties` in a library jar).
3. **Make shipped resources safe to embed** (namespaced templates/assets, Flyway migrations that
   cannot collide with the host app's migrations).
4. **Fix the publishing pipeline** (parentless BOM, flattened POMs, Central Portal token instead of
   the retired OSSRH, add `hashtagcms-starter`, don't deploy the runnable app).
5. **Decide two one-way doors before the first Central upload**, because Central releases are
   immutable: the Spring Boot line (3.5 is out of OSS support since 2026-06-30) and the Java
   package name (`hashtag.cms.*` vs `org.hashtagcms.*`).

**On the BOM:** keep it. It already exists, costs nothing, and is the only clean way to align
7 artifacts that consumers mix (core, contract, api, admin, frontend, starter, testkit). But the
current one has a real bug: it inherits from the root POM, which inherits from
`spring-boot-starter-parent`, so importing it silently imports **all of Spring Boot 3.5.0's
dependency management plus Lombok, MapStruct, Disruptor and license-client pins** into the
consumer's build. It must become a standalone, parentless POM (section 6.3).

---

## 1. What exists today (verified)

| Module | Java files | Auto-config | Notes |
|---|---|---|---|
| `hashtagcms-common` | 10 | `LicenseAutoConfiguration` | 8 of 10 files are licensing. Rest: `HashtagAdminController`, `HashtagApiController` base classes. |
| `hashtagcms-core` | 175 | `CoreAutoConfiguration` | Entities, repos, Eloquent query layer, `SiteScope`, security, storage, Redis cache, Flyway `V1__baseline.sql`, JSON seeds. Ships `bootstrap.properties` with `server.port=8082` and a context path. Has an empty stale `hashtag/cms/api` package dir. |
| `hashtagcms-contract` | 33 | none | DTOs + `LoadDataProvider` SPI in `hashtag.cms.api.dto` / `hashtag.cms.api.spi`. **Depends on core** (only for `ErrorCode` and `core.model.*` in `ErrorDetail`, `ConfigData`). |
| `hashtagcms-api` | 62 | `ApiAutoConfiguration` | REST API, `LocalLoadDataProvider`. Packages `hashtag.cms.api.*` overlap with contract's `hashtag.cms.api.*` (split package). |
| `hashtagcms-admin` | 99 | `AdminAutoConfiguration` | Thymeleaf admin, controllers as `@ConditionalOnMissingBean(name=…)` beans, webpack assets built into `src/main/resources/static/assets/be/modern` (82 built files committed). |
| `hashtagcms-frontend` | 17 | `FrontendAutoConfiguration` | Thymeleaf site renderer, `local` / `remote` data mode. Uses core repositories directly for auth, contact, subscribe, comment. Pulls `spring-cloud-starter-bootstrap`. |
| `hashtagcms-testkit` | 7 | `TestLicenseAutoConfiguration` | Mostly fake licensing, plus `FakeLoadDataProvider`. |
| `hashtagcms-app` | 10 | (application) | Runnable bundle + Spring Shell CLI. Not a library. |
| `hashtagcms-bom` | pom | | Lists the 7 library modules. Inherits root parent (bug, see above). |
| `examples/consumer-app` | | | `maven.deploy.skip=true` already. |

Build: Maven, parent `spring-boot-starter-parent:3.5.0`, Java 21. CI (`ci.yml`) runs `mvn verify`.
`release.yml` deploys to GitHub Packages with `OSSRH_*` secrets for Central.

Reference: `org.hashtagcms:workflows:1.0.1` on Central is MIT, repo `github.com/hashtagcms/workflows-java`,
parent `spring-boot-starter-parent:3.3.4`, `central-publishing-maven-plugin:0.6.0` with
`publishingServerId=central` and `autoPublish=true`, main jar plus `-exec` runnable classifier,
signed sources and javadoc. The `org.hashtagcms` namespace is therefore **already verified** on the
Central Portal (both `workflows` and `license-client-jvm` are published there). No namespace work needed.

### Real bugs found while reading (fix regardless of release)

1. **Remote mode is silently ignored when the API jar is present.** `ApiAutoConfiguration` registers
   `LocalLoadDataProvider` with `@ConditionalOnMissingBean(LoadDataProvider.class)`.
   `FrontendAutoConfiguration` registers `RemoteLoadDataProvider` with the same condition plus
   `cms.frontend.data.mode=remote`. Both are only ordered `after = CoreAutoConfiguration`, so Boot
   falls back to alphabetical order and `hashtag.cms.api…` is processed before
   `hashtag.cms.frontend…`. Result: with the starter (all modules) and `mode=remote`, the local
   provider wins. Fix: `@AutoConfiguration(before = ApiAutoConfiguration.class)` on the frontend
   config (by name, so it doesn't need the class), or make the API's provider
   `@ConditionalOnProperty(name="cms.frontend.data.mode", havingValue="local", matchIfMissing=true)`.
2. **`core/src/main/resources/bootstrap.properties`** sets `server.port=8082`,
   `server.servlet.context-path=/hashtag-cms` and `spring.application.name`. Because the frontend
   pulls `spring-cloud-starter-bootstrap`, any consumer adding the frontend gets their port and
   context path overridden. Move this to `hashtagcms-app`.
3. **Version skew:** `spring-boot-starter-data-redis:3.3.1` and
   `spring-cloud-circuitbreaker-resilience4j:3.3.1`, `spring-cloud-starter-bootstrap:4.1.4` are
   hard-coded against Boot 3.5.0. Manage Spring Cloud through `spring-cloud-dependencies` and drop
   explicit Boot-managed versions.
4. **A consumer `SecurityFilterChain` disables all CMS auth.** Core's single chain is
   `@ConditionalOnMissingBean(SecurityFilterChain.class)` and ends in `anyRequest().permitAll()`.
   If the host app defines any chain of its own, the admin is left with no login requirement from
   HashtagCMS. See 3.4.

---

## 2. Two decisions to make before the first Central upload

Central versions can never be changed or deleted, and the first release defines the public API
(packages, bean names, property keys, template paths, schema). Breaking changes are cheapest now.

### 2.1 Spring Boot line — **decided 2026-12-04: Boot 4.2 for 1.0.0**

Spring Boot 3.5 reached end of OSS support on 2026-06-30. Boot 4.2.0 and Spring Cloud 2026.0.0
are current. Launching a new library on an unsupported line means the first issue every adopter
files is "does it work on Boot 4?", and a 2.0.0 follows within months.

Boot 4 migration items likely to hit this codebase: Jackson 3 (`tools.jackson` packages;
`jackson-datatype-hibernate6` → Hibernate 7 module), Hibernate 7 / JPA 3.2, Spring Security 7
(lambda DSL only, already used), modular starters (e.g. `spring-boot-starter-webmvc`), Spring
Cloud 2026.0 for resilience4j, `httpclient` 4.x → JDK `HttpClient` / `RestClient` (Apache 4 is EOL),
Thymeleaf 3.1 (already fine), Flyway 11.

Alternative: ship 1.0.0 on 3.5 now and 2.0.0 on Boot 4 later. Faster, but you would maintain two
lines from day one.

### 2.2 Java packages — recommend **rename `hashtag.cms.*` → `org.hashtagcms.*` now**

Reasons: matches the groupId and `org.hashtagcms.workflows`; fixes the split package
(`hashtag.cms.api.*` lives in both `contract` and `api`, which breaks JPMS and confuses IDEs);
consumers extend these classes (`HashtagAdminController`, admin controllers, SPI), so renaming after
1.0 is a breaking change for everyone. It is one IDE refactor plus `AutoConfiguration.imports`
updates. Target packages:

```
org.hashtagcms.core.*        (was hashtag.cms.core.*, plus common.web)
org.hashtagcms.contract.*    (was hashtag.cms.api.dto / hashtag.cms.api.spi in contract)
org.hashtagcms.api.*         (was hashtag.cms.api.*)
org.hashtagcms.admin.*
org.hashtagcms.frontend.*
org.hashtagcms.testkit.*
org.hashtagcms.app.*
```

Same reasoning for **property keys**: today they mix `cms.*`, `htcms.*`, `cms.frontend.data.*`,
`cache.enabled`, `disable.default.cache.config`. Recommend a single `hashtagcms.*` root
(`hashtagcms.admin.prefix`, `hashtagcms.frontend.data.mode`, `hashtagcms.cache.enabled`, …) and
keep the old keys working for 1.x through an `EnvironmentPostProcessor` that maps old → new and
logs a deprecation warning, plus `deprecation.replacement` entries in
`additional-spring-configuration-metadata.json`. (The env vars like `CMS_REGISTRATION_ENABLED`
keep working through the same mapping.)

If you prefer zero churn, skip 2.2. Everything else in this plan works with the current names.

---

## 3. Target module layout

```
org.hashtagcms:hashtagcms-bom         pom   standalone, no parent  (version alignment)
org.hashtagcms:hashtagcms-parent      pom   build config only (renamed from hashtagcms-java)
org.hashtagcms:hashtagcms-contract    jar   DTOs + SPI, no Spring Data, no JPA
org.hashtagcms:hashtagcms-core        jar   entities, query layer, services, SiteScope, security base,
                                            storage, cache, migrations  (absorbs hashtagcms-common)
org.hashtagcms:hashtagcms-api         jar   auto-configured REST API
org.hashtagcms:hashtagcms-admin       jar   auto-configured admin panel
org.hashtagcms:hashtagcms-frontend    jar   auto-configured site renderer + default "modern" theme
org.hashtagcms:hashtagcms-starter     jar   empty jar depending on api + admin + frontend
org.hashtagcms:hashtagcms-testkit     jar   test fixtures (FakeLoadDataProvider, slices)

not published to Central:
hashtagcms-app                         runnable bundle + CLI → GitHub Release asset (-exec jar)
examples/consumer-app                  already deploy-skipped
```

Changes from today: `common` is folded into `core` (licensing gone, two base classes left);
`starter` is new; root POM gets a real artifactId `hashtagcms-parent`; `app` stops deploying.

Starter naming: Spring's convention for third-party starters is `<name>-spring-boot-starter`.
`hashtagcms-starter` is shorter and matches how you described it; either works. Recommend
`hashtagcms-starter`, consistent with the other artifact names.

### 3.1 Dependency graph

```
contract  ← (no HashtagCMS deps; jackson-annotations, jakarta.validation only)
core      ← contract
api       ← core, contract
admin     ← core
frontend  ← core, contract        (local data mode additionally needs api, see 3.3)
starter   ← api, admin, frontend
testkit   ← contract, spring-boot-test
bom       ← lists all of the above, nothing else
```

Concrete edits:

- **contract:** move `ErrorCode` from `core.exceptions` into contract (core keeps using it from
  there) and replace the `core.model.*` usage in `ConfigData` with contract DTOs. Then remove the
  `hashtagcms-core` dependency. This makes contract usable by third-party Java clients and by a
  remote-mode frontend without dragging JPA/MySQL/Redis.
- **core:** `mysql-connector-j` → `runtime` scope. `spring-boot-starter-data-redis` →
  `<optional>true</optional>` and make `RedisCacheConfig` `@ConditionalOnClass(RedisConnectionFactory.class)`
  so a consumer without Redis gets Spring's simple cache instead of a startup failure.
  `spring-cloud-circuitbreaker-resilience4j` → optional with `@ConditionalOnClass` if feasible.
  Remove the stale empty `hashtag/cms/api` directory and `bootstrap.properties`.
- **frontend:** drop `spring-cloud-starter-bootstrap` (legacy bootstrap context, only there to load
  that properties file). Replace `httpclient` 4.x with `RestClient`.
- **api:** review `groovy` and `org.json` dependencies; if only used in one place, drop them, since
  every API-only consumer inherits them.
- **all libraries:** Lombok stays `provided`; configuration processor `optional`.
- **testkit:** delete the fake licensing classes; keep `FakeLoadDataProvider`; add a
  `@HashtagCmsTest` meta-annotation for slice tests if useful.

### 3.2 Auto-configuration and conditional beans

Already in place: `AutoConfiguration.imports` per module, `@ConditionalOnMissingBean(name=…)` on
admin controllers, `LoadDataProvider` SPI. Add:

| Module | Class-level conditions to add | Kill switch |
|---|---|---|
| core | `@ConditionalOnClass(EntityManagerFactory.class)` | none (it's the base) |
| api | `@ConditionalOnWebApplication(type = SERVLET)` | `hashtagcms.api.enabled` (default true) |
| admin | `@ConditionalOnWebApplication(type = SERVLET)`, `@ConditionalOnClass(SpringTemplateEngine.class)` | `hashtagcms.admin.enabled` |
| frontend | same as admin | `hashtagcms.frontend.enabled` |

Kill switches let one jar set (the starter) serve different deployments: e.g. an "admin node" and
a "public site node" from the same artifact, toggled by environment.

Ordering: `api`, `admin`, `frontend` all `after = CoreAutoConfiguration`; frontend additionally
`before = ApiAutoConfiguration` (bug 1).

Remove `@EnableWebSecurity` from the library (Boot adds it), and keep `@ComponentScan` inside the
auto-configs for 1.0 (it works because the class-level conditions gate the scan). Longer term,
moving overridable beans into explicit `@Bean` methods, as the admin controllers already do, is
what makes `@ConditionalOnMissingBean` reliable.

### 3.3 "Only X" scenarios, as they will actually work

| Consumer wants | Adds | Needs DB | Notes |
|---|---|---|---|
| Headless API | `hashtagcms-api` | yes | Gets core transitively. |
| Admin only | `hashtagcms-admin` | yes | E.g. separate admin service. |
| Site, same process as data | `hashtagcms-frontend` + `hashtagcms-api` | yes | Local mode uses the API's `LocalLoadDataProvider` in-process (no HTTP). |
| Site, data from a remote API | `hashtagcms-frontend`, `hashtagcms.frontend.data.mode=remote` | **yes in 1.0** | Frontend still uses core repositories for login, register, contact, subscribe, comments. |
| Everything | `hashtagcms-starter` | yes | |

Making a truly DB-less remote frontend means moving those five form/auth flows behind SPIs
(`FrontendAuthProvider`, `FormSubmissionProvider`) with a remote implementation calling the API.
Recommend that for **1.1**, not 1.0. Document the limitation in 1.0.

Alternatively make local mode not need the API jar by moving `LocalLoadDataProvider` (it only wraps
core's `LoadDataService` and `SiteConfigService`) into core. Then "frontend only" works with just
`hashtagcms-frontend`. Recommend this: it's a small move and matches what people expect.

### 3.4 Security

Replace core's single chain with one chain per module, each scoped by `securityMatcher` and
individually overridable:

```java
// admin
@Bean @Order(SecurityProperties.BASIC_AUTH_ORDER - 30)
@ConditionalOnMissingBean(name = "hashtagcmsAdminSecurityFilterChain")
SecurityFilterChain hashtagcmsAdminSecurityFilterChain(HttpSecurity http, AdminProperties p) {
    http.securityMatcher(p.getPrefix() + "/**") ...
}
// api:      securityMatcher(apiPrefix + "/**"), stateless, bearer filter
// frontend: securityMatcher for login/register/profile paths only, NOT anyRequest
```

Core keeps the shared beans (`PasswordEncoder`, `AuthenticationProvider`, `UserDetailsService`,
`RateLimitFilter`), each `@ConditionalOnMissingBean`. A host app's own chain then coexists instead
of switching CMS security off.

---

## 4. Templates, static assets and migrations inside the jars

### 4.1 Templates and static assets

Spring Boot serves `classpath:/templates/**` and `classpath:/static/**` from every jar, and the
application's own `src/main/resources` comes first on the classpath. So the jars must use paths a
host app won't hit by accident, and overriding must be deliberate.

Today admin is well namespaced (`templates/views/be/modern`, `static/assets/be/modern`).
Frontend is not: `templates/index.html`, `login.html`, `blog.html`, `about.html`,
`forgot-password.html`, `reset-password.html` and `static/assets/main.css`, `main.js`, `vite.svg`
sit at the root and will shadow, or be shadowed by, the consumer's files of the same name.

- Move all frontend root templates under `templates/views/fe/modern/…` (or
  `templates/hashtagcms/fe/…`), and root assets under `static/assets/fe/modern/…`.
- Keep the convention: theme `directory` from the DB → `views/fe/<dir>` and `assets/fe/<dir>`.
- Admin assets: keep the built files committed for 1.0 (backend contributors can build without
  Node) and add a CI step that runs `npm ci && npm run build` and fails on `git diff --exit-code`,
  so committed assets can never drift from sources. Same for the frontend assets if they are built.

### 4.2 Database migrations

`V1__baseline.sql` sits in `classpath:db/migration`, Flyway's **default** location. A consumer
with their own Flyway migrations will have both on the path, and their `V1__init.sql` collides
with ours, or Flyway applies our baseline into the app's history table.

- Move to `classpath:db/hashtagcms/migration` (and seeds to `db/hashtagcms/seed`).
- Run them with a dedicated `Flyway` instance in core, separate from the app's, with its own
  history table `hashtagcms_schema_history`. Enabled by `hashtagcms.db.migrate=true` (default
  false, same safety as today), with `hashtagcms.db.baseline-on-migrate`.
- Keep the policy already in the README: V1 frozen at release, changes as V2, V3…
- Every schema change bumps at least the MINOR version and is called out in release notes.

---

## 5. How a consumer customizes

| What | How |
|---|---|
| Config | `application.properties` under `hashtagcms.*`. Full metadata ships in each jar so IDEs autocomplete. |
| Replace a controller | Declare a bean with the same name (`pageController`, …), typically extending the shipped class. Already documented in `docs/08`. |
| Replace a service / data source | Declare your own `LoadDataProvider`, `StorageService`, `PasswordEncoder`, etc. |
| Replace security for one area | Declare `hashtagcmsAdminSecurityFilterChain` (or api/frontend). |
| Override one template | Put a file at the same classpath path in your app, e.g. `src/main/resources/templates/views/fe/modern/blog.html`. App resources win. |
| New theme | Add `templates/views/fe/<mytheme>/` and `static/assets/fe/<mytheme>/`, set the theme's directory in admin. |
| Themes without rebuilding | New property `hashtagcms.frontend.theme-locations=file:./themes/`, registered as an extra Thymeleaf resolver and resource handler with higher priority than the classpath. |
| Turn a module off | `hashtagcms.admin.enabled=false` etc. |

Optional later: split the default theme into `hashtagcms-theme-modern` so it can be excluded or
versioned separately. Not needed for 1.0.

---

## 6. Maven Central publishing

### 6.1 Requirements checklist (Central Portal)

| Requirement | State | Action |
|---|---|---|
| Verified namespace `org.hashtagcms` | done (workflows, license-client) | none |
| `name`, `description`, `url` | present | give each module its own description |
| License | **Commercial EULA** | Apache-2.0 (or MIT) in root POM, `LICENSE`, `NOTICE`, README, docs/05, docs/12, docs/13 |
| `developers` | personal email | use `HashtagCMS / hashtagcms.org` like workflows (and avoid publishing a personal email in every POM forever) |
| `url`, `scm`, `issueManagement` | `hashtagcms.org`, `marghoobsuleman/hashtagcms-java`, none | **Decided:** `github.com/hashtagcms/hashtagcms-java` (see 6.4) |
| `-sources.jar`, `-javadoc.jar` | release profile | keep |
| GPG signatures | release profile | keep; key must be on a public keyserver (same key as workflows) |
| Publishing plugin | `central-publishing-maven-plugin:0.6.0` | upgrade to 0.12.0 |
| Credentials | `OSSRH_USERNAME/PASSWORD` | OSSRH was retired 2025-06-30. Use a Central Portal **user token** as `CENTRAL_TOKEN_USERNAME` / `CENTRAL_TOKEN_PASSWORD` |
| No unresolvable deps | `license-client-jvm` | removed with licensing |

License choice: workflows is MIT and the PHP project is MIT. Apache-2.0 adds an explicit patent
grant and a NOTICE mechanism, which is why it's the usual pick for Spring-ecosystem libraries.
Either is fine; MIT keeps the whole ecosystem on one license. This needs your call; the plan works
with both.

### 6.2 POM hygiene: flatten + CI-friendly version

- Root: `<version>${revision}</version>` with `<revision>1.0.0-SNAPSHOT</revision>`; children
  reference `${revision}`.
- Add `flatten-maven-plugin` (1.10.1), `flattenMode=ossrh` for libraries, so published POMs have
  the version resolved, no build noise and no dependency on our parent for resolution.
- Release sets the version with `-Drevision=1.0.0` (replaces `versions:set`).
- `hashtagcms-app` and `examples/consumer-app`: `maven.deploy.skip=true` plus the Central plugin's
  `excludeArtifacts` (`hashtagcms-app`, `consumer-app`).
- Remove the GitHub Packages `distributionManagement`; Central is the single public channel.

### 6.3 The BOM, fixed

```xml
<project>
  <modelVersion>4.0.0</modelVersion>
  <!-- NO <parent>: importing this must add only HashtagCMS versions -->
  <groupId>org.hashtagcms</groupId>
  <artifactId>hashtagcms-bom</artifactId>
  <version>${revision}</version>
  <packaging>pom</packaging>
  <!-- name/description/url/licenses/developers/scm repeated here (required by Central) -->
  <dependencyManagement>
    <dependencies>
      <!-- contract, core, api, admin, frontend, starter, testkit at ${revision} -->
    </dependencies>
  </dependencyManagement>
  <!-- flatten-maven-plugin with flattenMode=bom so ${revision} is resolved -->
</project>
```

Consumers on `spring-boot-starter-parent` keep their own Boot version. Each module's POM states
which Boot line it's built against; the README states the supported range.

Consumer usage:

```xml
<!-- everything -->
<dependency>
  <groupId>org.hashtagcms</groupId>
  <artifactId>hashtagcms-starter</artifactId>
  <version>1.0.0</version>
</dependency>

<!-- mix and match -->
<dependencyManagement><dependencies>
  <dependency>
    <groupId>org.hashtagcms</groupId><artifactId>hashtagcms-bom</artifactId>
    <version>1.0.0</version><type>pom</type><scope>import</scope>
  </dependency>
</dependencies></dependencyManagement>
<dependencies>
  <dependency><groupId>org.hashtagcms</groupId><artifactId>hashtagcms-api</artifactId></dependency>
  <dependency><groupId>org.hashtagcms</groupId><artifactId>hashtagcms-frontend</artifactId></dependency>
  <dependency><groupId>org.hashtagcms</groupId><artifactId>hashtagcms-testkit</artifactId><scope>test</scope></dependency>
</dependencies>
```

Gradle users get the same via `implementation(platform("org.hashtagcms:hashtagcms-bom:1.0.0"))`.

### 6.4 Repository coordinates (decided: `hashtagcms/hashtagcms-java`)

Root POM, inherited by every module (the standalone BOM repeats it):

```xml
<url>https://github.com/hashtagcms/hashtagcms-java</url>
<scm>
  <connection>scm:git:https://github.com/hashtagcms/hashtagcms-java.git</connection>
  <developerConnection>scm:git:ssh://git@github.com/hashtagcms/hashtagcms-java.git</developerConnection>
  <url>https://github.com/hashtagcms/hashtagcms-java</url>
  <tag>HEAD</tag>
</scm>
<issueManagement>
  <system>GitHub Issues</system>
  <url>https://github.com/hashtagcms/hashtagcms-java/issues</url>
</issueManagement>
<organization>
  <name>HashtagCMS</name>
  <url>https://hashtagcms.org</url>
</organization>
```

This matches the `workflows-java` POM. Also replace `marghoobsuleman/hashtagcms-java` everywhere
else it appears: the GitHub Packages URLs in the root POM (deleted with 6.2), README badges and
clone commands, `docs/01`, `docs/10` (Maven repository section goes away; Central needs none),
`docs/14-github-setup-and-upgrade.md`, `.github/RELEASE_GUIDE.md`, and `CONTRIBUTING.md` /
`SECURITY.md` links. Find them with `grep -rn "marghoobsuleman/hashtagcms-java" --exclude-dir=target .`.

CI: workflows need no repo-specific paths, but the protected `maven-central` environment and the
four secrets (section 8) must be created on `hashtagcms/hashtagcms-java`, and branch protection
on `main` should require the `ci.yml` checks.

### 6.5 Jar metadata

Each jar's manifest gets `Automatic-Module-Name: org.hashtagcms.<module>` and
`Implementation-Version`, set once in the parent's `maven-jar-plugin` config.

---

## 7. Versioning

- **SemVer, lockstep:** every module shares one version; the BOM makes that invisible to users.
- **Public API** (what MAJOR protects): Java packages except `*.internal.*`, SPI interfaces, bean
  names documented as overridable, `hashtagcms.*` property keys, template paths and model attribute
  names, REST response shape, DB schema (additive only within a major).
- **MINOR** for features, new migrations, Spring Boot minor upgrades. **PATCH** for fixes and
  dependency security bumps.
- `main` carries `X.Y.Z-SNAPSHOT`. Snapshots can optionally go to the Central Portal snapshot repo
  (enable for the namespace in the Portal) so early adopters can test fixes.
- First Central release: **1.0.0** (nothing public exists at `org.hashtagcms:hashtagcms-*` yet).
  Do the first upload with `autoPublish=false` and inspect the deployment in the Portal UI before
  pressing Publish; switch to `autoPublish=true` + `waitUntil=published` after.
- `CHANGELOG.md` (Keep a Changelog) in the repo; GitHub Release notes generated from it.

---

## 8. CI release workflow

Replace `release.yml` with a Central-only flow. Trigger: tag `v*`.

```yaml
name: Release
on:
  push:
    tags: ['v*']
  workflow_dispatch:
    inputs:
      version: { required: true, type: string }
      publish: { required: false, type: boolean, default: false }  # false = validate only
permissions:
  contents: write
jobs:
  release:
    runs-on: ubuntu-latest
    environment: maven-central            # protected env: secrets + required reviewer
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          java-version: '21'
          distribution: temurin
          cache: maven
          server-id: central
          server-username: CENTRAL_TOKEN_USERNAME
          server-password: CENTRAL_TOKEN_PASSWORD
          gpg-private-key: ${{ secrets.GPG_PRIVATE_KEY }}
      - uses: actions/setup-node@v4
        with: { node-version: '20' }
      - name: Version
        run: |
          V="${{ inputs.version }}"; [ -z "$V" ] && V="${GITHUB_REF_NAME#v}"
          echo "V=$V" >> "$GITHUB_ENV"
      - name: Verify assets are current
        run: (cd hashtagcms-admin && npm ci && npm run build) && git diff --exit-code
      - name: Test
        run: mvn -B -Drevision=$V verify
      - name: Deploy to Central
        if: startsWith(github.ref, 'refs/tags/v') || inputs.publish
        env:
          CENTRAL_TOKEN_USERNAME: ${{ secrets.CENTRAL_TOKEN_USERNAME }}
          CENTRAL_TOKEN_PASSWORD: ${{ secrets.CENTRAL_TOKEN_PASSWORD }}
          MAVEN_GPG_PASSPHRASE: ${{ secrets.GPG_PASSPHRASE }}   # read natively by maven-gpg-plugin 3.2+
        run: mvn -B -Prelease -Drevision=$V -DskipTests deploy
      - name: GitHub Release
        if: startsWith(github.ref, 'refs/tags/v')
        uses: softprops/action-gh-release@v2
        with:
          generate_release_notes: true
          files: hashtagcms-app/target/hashtagcms-app-*-exec.jar
```

Notes:
- Never pass the GPG passphrase on the command line (the current workflow does
  `-Dgpg.passphrase=…`, which can leak into logs); maven-gpg-plugin 3.2+ reads the
  `MAVEN_GPG_PASSPHRASE` environment variable directly.
- Secrets: `CENTRAL_TOKEN_USERNAME`, `CENTRAL_TOKEN_PASSWORD`, `GPG_PRIVATE_KEY`, `GPG_PASSPHRASE`.
  Delete the `OSSRH_*` secrets.
- `ci.yml`: drop the `with_javel` branch if it's gone; add a job that boots the example
  consumer app with each scenario from 3.3 (api only, admin only, frontend local, frontend remote,
  starter) so a broken boundary fails CI instead of a user's build.
- Update `.github/RELEASE_GUIDE.md`: it documents GitHub Packages and the retired
  `s01.oss.sonatype.org` endpoint.

---

## 9. Migration steps, in order

Start after the in-flight security-fix work is committed, so the tree is clean.

1. **Decide** package/property rename (2.2) and license (6.1). (Boot line decided: 4.2.)
2. **Delete licensing:** `common/license/*`, `*LicenseGuard` beans in api/admin/frontend
   auto-configs, license checks in `PageController`, `BlogController`, `CategoryController`,
   `RemoteLoadDataProvider`, `CMSApplication`; all `resources/license/public.key`; testkit fakes;
   `license-client-jvm` dependency and version property. Rewrite `LICENSE`, `NOTICE`, README,
   docs 05/12/13 and the "Enterprise Edition" naming.
3. **Fold `common` into `core`** (two base classes), delete the module.
4. **Boot 4.2 upgrade** with Spring Cloud 2026.0.0 (one PR, tests green before moving on).
5. **Package and property rename** if chosen (IDE refactor, update all `AutoConfiguration.imports`,
   add the property-mapping `EnvironmentPostProcessor` and metadata deprecations).
6. **Decouple contract from core** (move `ErrorCode`, fix `ConfigData`); move
   `LocalLoadDataProvider` into core.
7. **Dependency cleanup:** remove `bootstrap.properties` and `spring-cloud-starter-bootstrap`,
   import `spring-cloud-dependencies`, drop hard-coded Boot-managed versions, optional Redis,
   runtime MySQL, review groovy/org.json, replace Apache httpclient 4.
8. **Auto-config hardening:** class conditions, kill switches, frontend-before-api ordering
   (bug 1), per-module security chains (3.4).
9. **Resources:** namespace frontend templates/assets; move Flyway to `db/hashtagcms/migration`
   with its own history table; add `theme-locations`.
10. **Build:** rename root to `hashtagcms-parent`, `${revision}` + flatten, standalone BOM, new
    `hashtagcms-starter`, deploy-skip app, Central plugin 0.12.0, manifest entries, Central-ready
    POM metadata, remove GitHub Packages config.
11. **CI:** new `release.yml`, scenario matrix in `ci.yml`, asset-drift check.
12. **Docs:** rewrite `docs/01` and `docs/10` around Central coordinates and the scenario table;
    update `docs/07`, `docs/08` for the new override points; `CHANGELOG.md`.
13. **Publish the repo as `github.com/hashtagcms/hashtagcms-java`** (public, under the `hashtagcms`
    org) after a secrets scan of history (`gitleaks detect`); create the `maven-central` environment
    and secrets there.
14. **Dry run:** `mvn -Prelease -Drevision=1.0.0-RC1 deploy` with `autoPublish=false`; inspect
    the bundle in the Portal (signatures, javadoc, POM metadata), then drop it. Test-consume the
    staged artifacts from a fresh project.
15. **Release 1.0.0:** tag `v1.0.0`, approve the protected environment, verify on
    `repo1.maven.org` (sync takes ~10-30 minutes; search index longer).

Steps 2-3, 6-9 and 10-11 are independent enough to be separate PRs; 4 and 5 should each be
their own PR because they touch nearly every file.
