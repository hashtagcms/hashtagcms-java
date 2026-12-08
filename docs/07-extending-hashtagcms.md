# Extending HashtagCMS (the Example Consumer App)

This page explains how the **example consumer app**
([`examples/consumer-app`](../examples/consumer-app)) is built, and — more
importantly — how you extend or override HashtagCMS **without modifying any core
module** (`hashtagcms-core`, `-api`, `-admin`, `-frontend`, `-contract`).

The golden rule: **you never fork or edit the shipped JARs.** Every customization is
a bean, a subclass, a new entity, or a config property in your own application. The
libraries are designed with explicit seams (Spring `@ConditionalOnMissingBean`, an
SPI interface, and component scanning) so your code slots in and shipped defaults
back off.

---

## What the example app is

A standalone Spring Boot app that depends on the CMS libraries and demonstrates every
extension seam. It runs entirely on an **in-memory H2** database (no MySQL/Redis
needed), which is why it's also the integration-test harness for the whole build.

```
examples/consumer-app/
├── ConsumerApplication.java            # boot class + scan configuration
├── controller/
│   ├── ArticleAdminController.java      # (1) a brand-new admin module
│   └── CustomCountryController.java     # (2) overriding a shipped controller
├── eloquent/ArticleWrapper.java        # (3) Eloquent wrapper w/ relation to a shipped model
├── model/Article.java                  # (3) custom entity extending CrudTimeProp
├── repository/ArticleRepository.java   # standard Spring Data repo
├── provider/CustomLoadDataProvider.java# (4) swapping the data-source SPI
├── config/CustomProviderConfig.java    # (4) conditionally enabling the provider
└── resources/application.properties    # wiring + config knobs
```

---

## How a consumer app wires itself to the CMS

Three things connect your app to the libraries — all in **your** app, none in core:

### 1. Dependencies
In your own app, import `hashtagcms-bom` (or add `hashtagcms-starter`) and declare the modules you need
with **no version numbers**; see the [Consumer Setup Guide](10-consumer-setup-guide.md#2-add-the-dependencies).
The example lives inside this repository, so it takes its versions from the root `pom.xml` as its Maven
parent instead. It pulls `-admin`, `-api`, `-frontend`, `-core` (to extend the shipped entities),
`-contract`, H2 at runtime, plus `hashtagcms-testkit` at `test` scope.

### 2. Boot class scan configuration — [`ConsumerApplication`](../examples/consumer-app/src/main/java/com/example/consumer/ConsumerApplication.java)
```java
@SpringBootApplication
public class ConsumerApplication { … }
```
- `@SpringBootApplication` on `com.example.consumer` component-scans **your** packages and registers them
  for JPA, so your entities (`model.Article`) and repositories are found. The CMS controllers and services
  come from the libraries' **auto-configuration**, so you do not scan `org.hashtagcms.*` yourself.
- `hashtagcms-core` adds `org.hashtagcms.core.model` and `org.hashtagcms.core.repo` to Spring Boot's
  auto-configuration packages, so the shipped entities and repositories are found next to yours. No
  `@EntityScan` or `@EnableJpaRepositories` is needed. Add them only if your entities live outside the
  boot class's package; then list `org.hashtagcms.core.model` too, because an explicit `@EntityScan`
  replaces the defaults.

### 3. Configuration — [`application.properties`](../examples/consumer-app/src/main/resources/application.properties)
Datasource, `htcms.admin.prefix` / `htcms.api.route-prefix`, pagination, and any `htcms.*`
overrides (theme, labels, etc.). See [Configuration](03-configuration.md) and the
[Configuration Reference](04-config-reference.md).

> The override seams below (`@ConditionalOnMissingBean`) do **not** need
> `spring.main.allow-bean-definition-overriding`, and the example doesn't set it.

---

## The four extension patterns

### Pattern 1 — Add a brand-new admin module

A custom entity gets a full admin CRUD screen with zero core changes. This is the same
shape the `cms:module` generator produces (see [Creating an Admin Module](06-creating-admin-modules.md)).

- **Entity** [`Article`](../examples/consumer-app/src/main/java/com/example/consumer/model/Article.java) extends `CrudTimeProp` → inherits `created_at/updated_at/deleted_at`, `BaseEntity`, and reflective PK resolution. It lives in **your** package (covered by `@EntityScan`).
- **Repository** [`ArticleRepository`](../examples/consumer-app/src/main/java/com/example/consumer/repository/ArticleRepository.java) — a plain Spring Data `JpaRepository` in your repo package.
- **Wrapper** [`ArticleWrapper`](../examples/consumer-app/src/main/java/com/example/consumer/eloquent/ArticleWrapper.java) — `@EloquentModel` (a `@Component`), so component scanning registers it automatically.
- **Controller** [`ArticleAdminController`](../examples/consumer-app/src/main/java/com/example/consumer/controller/ArticleAdminController.java):
  ```java
  @HashtagAdminController("articleAdminController")
  @RequestMapping("/article")
  public class ArticleAdminController extends BaseController<Article, Long> {
      public ArticleAdminController(ArticleWrapper w) { super(w); }
      @Override protected void configure() {
          dataFields("id", "title", "author", "created_at");
          dataWith("site");
          actionFields("edit", "delete");
      }
  }
  ```
  `@HashtagAdminController` is a `@Controller` stereotype **plus** the marker that maps the class under `htcms.admin.prefix` (→ `/admin/article`). Because it lives in your scanned package and isn't in the core exclude list, it's picked up automatically — **no `AdminAutoConfiguration` edit**.

To surface it in the left-nav, add a `cms_modules` row (via `./htcms cms:module …`,
see [Console Commands](02-console-commands.md)). An add-on shipped as a jar adds that row itself:
it listens for `HashtagCmsInstalledEvent`, published after `cms:install`, after the web installer's
seed step and by `./htcms cms:packages-register` for a site that is already installed, and inserts
its rows if they aren't there yet (see [cms:packages-register](02-console-commands.md#cmspackages-register)).

### Pattern 2 — Override a shipped admin controller

> For the full reference — the bean-name rule, class-naming, pitfalls, and how it's
> verified — see [Overriding a Shipped Admin Controller](08-overriding-admin-controllers.md).

Every shipped admin controller is registered as an *overridable* default bean —
`@Bean(name = "xController")` guarded by `@ConditionalOnMissingBean(name = "xController")`
in [`AdminAutoConfiguration`](../hashtagcms-admin/src/main/java/org/hashtagcms/admin/config/AdminAutoConfiguration.java).
Declare your own bean with the **same name** and the shipped one backs off entirely —
the "publish & override" behaviour.

[`CustomCountryController`](../examples/consumer-app/src/main/java/com/example/consumer/controller/CustomCountryController.java):
```java
@HashtagAdminController("countryController")   // <-- the bean name is the hook
@RequestMapping("/country")
public class CustomCountryController extends BaseController<Country, Long> {
    public CustomCountryController(CountryWrapper w) { super(w); }
    @Override protected void configure() { … }          // change the listing
    @GetMapping("/custom-action") @ResponseBody
    public Map<String,Object> customAction() { … }      // add new endpoints
}
```
The bean name `countryController` satisfies `@ConditionalOnMissingBean(name = "countryController")`,
so the shipped `/country` controller is replaced by yours. You can change `configure()`,
add endpoints, or wrap behaviour — all while reusing `BaseController` and the shipped
`CountryWrapper`. The list of overridable bean names is the `@Bean(name = "…")` methods
in `AdminAutoConfiguration`.

### Pattern 3 — Extend the Eloquent layer with relations to shipped models

Your wrapper can declare relations to **shipped** wrappers/entities. `ArticleWrapper`
`belongsTo("site", siteWrapper)` — injecting the shipped `SiteWrapper` — and enables
soft deletes. `@EloquentModel` makes it a component, so it's discovered and injectable
into your controller's constructor with no extra wiring.

### Pattern 4 — Swap the data-source (the `LoadDataProvider` SPI)

The frontend depends on the [`LoadDataProvider`](../hashtagcms-contract/src/main/java/org/hashtagcms/api/spi/LoadDataProvider.java)
**interface**, not a concrete service. The default is chosen in
[`ApiAutoConfiguration`](../hashtagcms-api/src/main/java/org/hashtagcms/api/config/ApiAutoConfiguration.java):
```java
@Bean
@ConditionalOnMissingBean(LoadDataProvider.class)
public LoadDataProvider loadDataProvider(LoadDataService s, SiteConfigService c) {
    return new LocalLoadDataProvider(s, c);   // in-process DB access
}
```
Provide your **own** `@Bean implements LoadDataProvider` and the default backs off, so
page/module data can come from a remote service, an aggregation layer, a cache, or a
mock. The example's [`CustomLoadDataProvider`](../examples/consumer-app/src/main/java/com/example/consumer/provider/CustomLoadDataProvider.java)
is enabled by [`CustomProviderConfig`](../examples/consumer-app/src/main/java/com/example/consumer/config/CustomProviderConfig.java)
behind `@ConditionalOnProperty(cms.consumer.custom-provider.enabled=true)` — a clean way
to keep an override in the codebase but toggle it per environment.

---

## Testing your extensions — the TestKit

`hashtagcms-testkit` (add at `test` scope) lets CMS integration tests run
without **a live data source**.

| TestKit piece | Purpose |
|---|---|
| `FakeLoadDataProvider` / `TestProviderConfiguration` | Serve canned page/module responses without a DB or remote service. |
| `WithHashtagCmsTestKit` | Convenience meta-annotation to pull the above into a test. |

The example's tests show the patterns: `ProviderSwapIntegrationTest` boots with
`cms.consumer.custom-provider.enabled=true` and asserts (via `MockMvc`) that the custom
provider drives the page; `FrontendWithFakeProviderTest` renders the frontend against a
fake provider; `ConsumerAppIntegrationTest` is the end-to-end smoke test; `CustomApiPrefixIntegrationTest` and
`RoutePrefixPropertyIntegrationTest` check that `htcms.api.route-prefix` moves every API route.

Run them:
```bash
mvn test -pl examples/consumer-app
```

---

## Decision guide — which seam do I use?

| I want to… | Do this | Touches core? |
|---|---|---|
| Add a CRUD screen for my own table | New entity + wrapper + `BaseController` controller (Pattern 1) | No |
| Change an existing admin screen's fields/behaviour | Override its bean by name (Pattern 2) | No |
| Add fields/relations queryable via Eloquent | Your own `@EloquentModel` wrapper (Pattern 3) | No |
| Change where page/module data comes from | Your own `LoadDataProvider` bean (Pattern 4) | No |
| Change theme folder / labels / pagination | `htcms.*` properties (see [Configuration](03-configuration.md)) | No |
| React when the CMS is installed (add your admin modules and permissions) | An `@EventListener` for `HashtagCmsInstalledEvent` (see [cms:packages-register](02-console-commands.md#cmspackages-register)) | No |
| Per-environment URLs in props | `{{env.*}}` placeholders (see [Configuration](03-configuration.md)) | No |

If a customization seems to require editing a core module, it usually means a seam is
missing — prefer adding one (an overridable bean, an SPI method) over forking.

---

## See also
- [Creating an Admin Module](06-creating-admin-modules.md) — the anatomy of Pattern 1 and the `cms:module` generator.
- [Console Commands](02-console-commands.md) — install/seed and the code generators.
- [Configuration](03-configuration.md) / [Configuration Reference](04-config-reference.md).
