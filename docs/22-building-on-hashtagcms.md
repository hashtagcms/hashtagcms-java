# Building on HashtagCMS

This page is for a developer who wants to build something on top of HashtagCMS Java: a product to sell, or a
feature for their own organisation. It lists the places where your code plugs in, then walks through one small
add-on from an empty folder to Maven Central. Everything here works without changing HashtagCMS code: you never edit
or fork the shipped jars.

The PHP edition has the same page: [Building on HashtagCMS](https://github.com/hashtagcms/hashtagcms/blob/master/docs/50-building-on-hashtagcms.md).
Both editions share the data model, so an add-on's tables, `cms_modules` rows and module settings mean the same in
both.

## Before you start

You need a Spring Boot app with HashtagCMS to develop against: path A or B of the
[Installation Guide](01-installation.md) (your app with `hashtagcms-starter`), then `cms:install` with your app's jar.
Read [Key terms](https://github.com/hashtagcms/hashtagcms/blob/master/docs/00-index.md#key-terms) once: site,
category, theme, hook and module have a precise meaning here.

> Until 1.0.0 is on Maven Central, the `org.hashtagcms` artifacts resolve only from your local Maven repository: clone
> hashtagcms-java and run `mvn -DskipTests install` once ([Installation](01-installation.md)).

## Where your code plugs in

Pick the row that matches what you want to build. Most products use two or three of them.

| You want to | Use | Read |
|---|---|---|
| Show a new block on pages (a widget, a list, a banner) | A frontend **module**. Static, Query and Service modules need no code; a **Custom** module calls your `CustomModuleHandler` bean | [Frontend Rendering, section 6](11-frontend-rendering.md#6-module-types) |
| Change how pages look | A **theme**: rows in the `themes` table, templates under `views/fe/<directory>/`, assets under `assets/fe/<directory>/` | [Frontend Rendering](11-frontend-rendering.md) |
| Add a slot to a page | A **hook** (Admin > Layout > Hooks) and its `%{cms.hook.NAME}%` placeholder in the theme skeleton | [Frontend Rendering, section 5](11-frontend-rendering.md#5-compose-the-html-in-pagerenderer) |
| Add an admin screen | An entity, an `@EloquentModel` wrapper, a `@HashtagAdminController` extending `BaseController`, and a `cms_modules` row | [Creating an Admin Module](06-creating-admin-modules.md), [Extending](07-extending-hashtagcms.md) |
| Change a shipped admin screen | Declare a bean with the shipped controller's bean name; the shipped one backs off | [Overriding a Shipped Admin Controller](08-overriding-admin-controllers.md) |
| Add an action such as `export` that only some roles may use | A permission row, then `@AdminAction("export")` or `can("export")` | [Admin Permissions](17-admin-permissions.md) |
| React when admin data changes (clear a CDN, sync a search index) | An `@EventListener` for `CmsDataChanged`, or a webhook | [Events and Webhooks](19-events-and-webhooks.md) |
| React to page rendering | `ModuleLoadedEvent`, `PageLoadedEvent`, `UserVisitEvent` | [Frontend Rendering, section 7](11-frontend-rendering.md#7-events-extensibility) |
| Add your admin menu items when the CMS is installed | An `@EventListener` for `HashtagCmsInstalledEvent` | [cms:packages-register](02-console-commands.md#cmspackages-register) |
| Serve page data from somewhere else | Your own `LoadDataProvider` bean | [Extending, pattern 4](07-extending-hashtagcms.md#pattern-4--swap-the-data-source-the-loaddataprovider-spi) |
| Build a frontend in another stack (React, a mobile app) | The headless API (`/hashtag-cms/api/public/...`), or this frontend in `api` mode | [Headless Frontend](15-headless-frontend.md) |
| Ship all of that as one dependency | An **add-on jar** with its own Spring Boot auto-configuration | The walkthrough below |

A real add-on to read: [`org.hashtagcms:workflows`](https://github.com/hashtagcms/workflows-java). Its
`WorkflowsAutoConfiguration` and `HashtagCmsInstallListener` follow the pattern used below.

### Things to know before you design

- **Your controllers are found by component scanning.** In your own app, the boot class's package is scanned. An
  add-on jar brings an auto-configuration (listed in
  `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`) that scans its own package.
- **`@HashtagAdminController` maps a controller under `htcms.admin.prefix`** (default `/admin`) whatever package it is
  in. The permission interceptor covers every path under that prefix, so `@AdminAction` works in add-ons too.
- **The admin module is the first URL segment.** `@RequestMapping("/notices")` is the module whose
  `cms_modules.controller_name` is `notices`. Its form is `views/be/modern/notices/addedit`; with no listing template
  the generic listing is used.
- **A Custom module only calls beans that implement `CustomModuleHandler`.** The module's Data Handler is
  `beanName@method` or `fully.qualified.Class@method`.
- **Your routes can take addresses the library would use.** An app that keeps its own sign-up, profile, blog,
  sitemap or `/health` sets `htcms.frontend.public-routes.enabled=false` (and `htcms.api.routes.enabled=false` when
  it publishes no API): the library's controllers for them are not made, their services stay available to call, and
  the pages keep working ([Installation → Pages only](01-installation.md#a2-things-to-check-in-an-existing-app)).
  The library's rate limiter counts only its own routes by exact path, never yours.
- **Templates are read from the classpath** (`templates/...`), so a jar can ship admin forms and frontend module views.
  A module with View Name `notice-board` renders `views/fe/<theme directory>/notice-board`.
- **Add-ons bring their own schema.** `cms:packages-register` runs no migrations in Java. Run your own Flyway
  migrations with your own history table, as the workflows add-on does, so they never mix with the CMS's.
- **Modules belong to a site.** A frontend module is created in the site you are working on. To use it on another
  site, copy it in **Admin > Sites > Site Settings > Modules**.

## Walkthrough: a "Notice board" add-on

We build `com.acme:notice-board`. When it is done:

- the admin has a **Notices** screen to add, edit and delete notices;
- any page can show the latest notices through a frontend module;
- a listener logs each change to a notice;
- it installs by adding one dependency, and is published on Maven Central.

Names used below (change `acme` and `notice-board` to your own):

| What | Value |
|---|---|
| Maven coordinates | `com.acme:notice-board` |
| Java package | `com.acme.noticeboard` |
| Admin module (`cms_modules.controller_name`) | `notices` |
| Admin URL | `/admin/notices` |
| Table | `notices` |
| Custom module bean | `noticeBoard` |

### Step 1: create the project

```
notice-board/
├── pom.xml
└── src/main/
    ├── java/com/acme/noticeboard/
    │   ├── NoticeBoardAutoConfiguration.java
    │   ├── model/Notice.java
    │   ├── admin/NoticeWrapper.java
    │   ├── admin/NoticeController.java
    │   ├── module/NoticeBoardHandler.java
    │   └── install/NoticeBoardInstaller.java
    └── resources/
        ├── META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports
        ├── db/noticeboard/mysql/V1__create_notices.sql
        ├── db/noticeboard/postgresql/V1__create_notices.sql
        ├── db/noticeboard/sqlite/V1__create_notices.sql
        └── templates/views/
            ├── be/modern/notices/addedit.html     # admin form
            └── fe/modern/notice-board.html        # frontend module view
```

`pom.xml` (the parts that matter):

```xml
<groupId>com.acme</groupId>
<artifactId>notice-board</artifactId>
<version>1.0.0</version>

<dependencyManagement>
  <dependencies>
    <dependency>
      <groupId>org.hashtagcms</groupId>
      <artifactId>hashtagcms-bom</artifactId>
      <version>1.0.1</version>
      <type>pom</type>
      <scope>import</scope>
    </dependency>
  </dependencies>
</dependencyManagement>

<dependencies>
  <!-- Provided: the app that installs the add-on already has HashtagCMS. -->
  <dependency>
    <groupId>org.hashtagcms</groupId>
    <artifactId>hashtagcms-admin</artifactId>
    <scope>provided</scope>
  </dependency>
  <dependency>
    <groupId>org.hashtagcms</groupId>
    <artifactId>hashtagcms-api</artifactId>
    <scope>provided</scope>
  </dependency>
</dependencies>
```

`hashtagcms-admin` brings the admin classes (`BaseController`, `EloquentWrapper`, `CmsDataChanged`,
`HashtagCmsInstalledEvent`) and `hashtagcms-api` brings `CustomModuleHandler`. Pick your own licence for the add-on
(see [Selling it or keeping it private](#selling-it-or-keeping-it-private)).

To try it in your dev app, `mvn install` the add-on and add it to the app's dependencies:

```xml
<dependency>
  <groupId>com.acme</groupId>
  <artifactId>notice-board</artifactId>
  <version>1.0.0</version>
</dependency>
```

### Step 2: the auto-configuration

```java
// NoticeBoardAutoConfiguration.java
package com.acme.noticeboard;

import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurationPackages;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.ImportBeanDefinitionRegistrar;
import org.springframework.core.type.AnnotationMetadata;

@AutoConfiguration
@ComponentScan(basePackages = "com.acme.noticeboard",
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE,
                classes = NoticeBoardAutoConfiguration.class))
@Import(NoticeBoardAutoConfiguration.Packages.class)
public class NoticeBoardAutoConfiguration {

    /** Adds the entity package to Spring Boot's JPA scan, next to the CMS's and the app's own. */
    static class Packages implements ImportBeanDefinitionRegistrar {
        @Override
        public void registerBeanDefinitions(AnnotationMetadata metadata, BeanDefinitionRegistry registry) {
            AutoConfigurationPackages.register(registry, "com.acme.noticeboard.model");
        }
    }
}
```

```
# META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports
com.acme.noticeboard.NoticeBoardAutoConfiguration
```

Registering the package with `AutoConfigurationPackages` (as `hashtagcms-core` does) adds to the scan. A plain
`@EntityScan` in an add-on would replace the app's own entity scan.

### Step 3: the table, the entity and the wrapper

One migration per database the CMS supports, in your own folder:

```sql
-- db/noticeboard/mysql/V1__create_notices.sql
CREATE TABLE IF NOT EXISTS notices (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  title VARCHAR(255) NOT NULL,
  body TEXT NULL,
  created_at TIMESTAMP NULL,
  updated_at TIMESTAMP NULL,
  deleted_at TIMESTAMP NULL
);
```

```sql
-- db/noticeboard/postgresql/V1__create_notices.sql
CREATE TABLE IF NOT EXISTS notices (
  id BIGSERIAL PRIMARY KEY,
  title VARCHAR(255) NOT NULL,
  body TEXT NULL,
  created_at TIMESTAMP NULL,
  updated_at TIMESTAMP NULL,
  deleted_at TIMESTAMP NULL
);
```

```sql
-- db/noticeboard/sqlite/V1__create_notices.sql
CREATE TABLE IF NOT EXISTS notices (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  title VARCHAR(255) NOT NULL,
  body TEXT NULL,
  created_at TIMESTAMP NULL,
  updated_at TIMESTAMP NULL,
  deleted_at TIMESTAMP NULL
);
```

The entity extends `CrudTimeProp`, which brings `created_at`, `updated_at` and `deleted_at`:

```java
// model/Notice.java
package com.acme.noticeboard.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.hashtagcms.core.model.CrudTimeProp;

@Entity
@Table(name = "notices")
@Data
@EqualsAndHashCode(callSuper = true)
public class Notice extends CrudTimeProp {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String body;
}
```

```java
// admin/NoticeWrapper.java
package com.acme.noticeboard.admin;

import com.acme.noticeboard.model.Notice;
import org.hashtagcms.core.annotations.EloquentModel;
import org.hashtagcms.core.eloquent.EloquentWrapper;

@EloquentModel
public class NoticeWrapper extends EloquentWrapper<Notice> {
    public NoticeWrapper() {
        super(Notice.class);
        super.enableSoftDelete();
    }
}
```

(Lombok is optional; write the getters and setters yourself if you leave it out.)

**Shortcut with the generators.** With the bundle's console (`./htcms`) pointed at your dev database, the generators
read a live table and write a starting point: `./htcms cms:model Notice`, `./htcms cms:controller Notice --module notices`
and `./htcms cms:validator Notice`, or `./htcms cms:module` for a whole module. Outside the HashtagCMS repository they
write to `generated/` with `org.hashtagcms.app.*` packages (change them with `--package`, `--model-package` and
`--wrapper-package`); move the files into the add-on. See [Console Commands](02-console-commands.md#code-generation).

### Step 4: the admin controller and its form

```java
// admin/NoticeController.java
package com.acme.noticeboard.admin;

import com.acme.noticeboard.model.Notice;
import org.hashtagcms.admin.controller.BaseController;
import org.hashtagcms.admin.util.HashtagCmsValidator;
import org.hashtagcms.common.web.HashtagAdminController;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Map;

@HashtagAdminController("noticeController")
@RequestMapping("/notices")
public class NoticeController extends BaseController<Notice, Long> {

    @Autowired
    private HashtagCmsValidator validator;

    public NoticeController(NoticeWrapper wrapper) {
        super(wrapper);
    }

    @Override
    protected void configure() {
        dataFields("id", "title", "updated_at");   // listing columns
        actionFields("edit", "delete");
    }

    @PostMapping("/save")
    public String store(@RequestParam Map<String, Object> request, Model model) {
        var validation = validator.validate(request, Map.of("title", "required|max:255"));
        if (validation.fails()) return validationError(validation, request, model);

        // Saves, then publishes CmsDataChanged (resource "notices").
        return saveEntityData(request, pick(request, "id", "title", "body"), model);
    }
}
```

`BaseController` gives you the listing, search, create and edit forms, delete and CSV download; you write
`configure()` and `/save` ([what you get for free](06-creating-admin-modules.md#what-you-get-for-free)).

The form is `templates/views/be/modern/notices/addedit.html`. Copy the shipped `zone/addedit.html` from
`hashtagcms-admin` and change the action and fields. The parts `BaseController` relies on:

```html
<!DOCTYPE html>
<html xmlns:th="http://www.thymeleaf.org"
      xmlns:layout="http://www.ultraq.net.nz/thymeleaf/layout"
      layout:decorate="~{views/be/modern/index}">
<body>
<div layout:fragment="content">
    <title-bar th:attr="data-title=${moduleName},data-back-url=${backURL}"></title-bar>
    <form th:action="@{${adminPrefix} + '/notices/save'}" method="post" id="addEditForm">
        <input type="hidden" name="id" th:value="${data != null ? data.id : 0}"/>
        <input type="hidden" name="backURL" th:value="${backURL}"/>
        <input type="hidden" name="actionPerformed" th:value="${actionPerformed}"/>

        <label for="title">Title</label>
        <input type="text" id="title" name="title" th:value="${data != null ? data.title : ''}" required/>

        <label for="body">Body</label>
        <textarea id="body" name="body" th:text="${data != null ? data.body : ''}"></textarea>

        <button type="submit" name="submit">Save</button>
    </form>
</div>
</body>
</html>
```

Use the class names from the shipped forms for the look; the admin stylesheet only has the classes the CMS uses.

### Step 5: tables and menu items on install

`HashtagCmsInstalledEvent` is published after the seed by `cms:install` (also when you run it again on an installed
database), by the web installer's seed step, and by `./htcms cms:packages-register`. It can come more than once, so
everything here must be safe to repeat.

```java
// install/NoticeBoardInstaller.java
package com.acme.noticeboard.install;

import org.flywaydb.core.Flyway;
import org.hashtagcms.core.event.HashtagCmsInstalledEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;

@Component
public class NoticeBoardInstaller {

    private final DataSource dataSource;
    private final JdbcTemplate jdbc;

    public NoticeBoardInstaller(DataSource dataSource) {
        this.dataSource = dataSource;
        this.jdbc = new JdbcTemplate(dataSource);
    }

    @EventListener
    public void onInstalled(HashtagCmsInstalledEvent event) throws Exception {
        // 1. Our tables, with our own Flyway history table.
        Flyway.configure(getClass().getClassLoader())
                .dataSource(dataSource)
                .locations("classpath:db/noticeboard/" + vendorFolder())
                .table("noticeboard_schema_history")
                .baselineOnMigrate(true)      // the database already holds the CMS tables
                .baselineVersion("0")
                .load()
                .migrate();

        // 2. The admin menu item, looked up by controller_name; never a fixed id.
        jdbc.update("INSERT INTO cms_modules (name, display_name, controller_name, parent_id, icon_css, menu_group, "
                + "package, position, created_at, updated_at) "
                + "SELECT 'Notices', 'Notices', 'notices', 0, 'fa fa-bullhorn', 'Notice Board', 'notice-board', 80, "
                + "CURRENT_TIMESTAMP, CURRENT_TIMESTAMP "
                + "WHERE NOT EXISTS (SELECT 1 FROM cms_modules WHERE controller_name = 'notices')");
    }

    private String vendorFolder() throws Exception {
        try (Connection c = dataSource.getConnection()) {
            String product = c.getMetaData().getDatabaseProductName().toLowerCase();
            if (product.contains("postgres")) return "postgresql";
            if (product.contains("sqlite")) return "sqlite";
            return "mysql";   // MySQL and MariaDB
        }
    }
}
```

A listener that throws is reported by the installer ("An add-on failed to register its modules"). Admins see every
module; other staff see it once it is granted under **Admin > Authors > Permissions**.

### Step 6: a frontend module

```java
// module/NoticeBoardHandler.java
package com.acme.noticeboard.module;

import org.hashtagcms.api.moduleloaders.CustomModuleHandler;
import org.hashtagcms.core.model.Module;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component("noticeBoard")
public class NoticeBoardHandler implements CustomModuleHandler {

    private final JdbcTemplate jdbc;

    public NoticeBoardHandler(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Data Handler "noticeBoard@latest"; params are the module's Service Params, e.g. limit=5. */
    public Map<String, Object> latest(Module module, Map<String, String> params) {
        int limit = Math.min(Integer.parseInt(params.getOrDefault("limit", "5")), 20);
        List<Map<String, Object>> items = jdbc.queryForList(
                "SELECT id, title, body FROM notices WHERE deleted_at IS NULL ORDER BY created_at DESC LIMIT ?", limit);
        return Map.of("items", items);
    }
}
```

The view, `templates/views/fe/modern/notice-board.html` (for a theme whose directory is `modern`):

```html
<section xmlns:th="http://www.thymeleaf.org" class="notice-board">
    <article th:each="notice : ${data['items']}">
        <h3 th:text="${notice['title']}">Title</h3>
        <p th:text="${notice['body']}">Body</p>
    </article>
</section>
```

The view also gets `module`, `moduleProps`, `site`, `lang`, `category` and the helper `h`
([variables](11-frontend-rendering.md#variables-available-to-every-module-template)). For another theme, ship the same
file under that theme's directory.

### Step 7: react to changes

```java
// install/NoticeChanges.java
package com.acme.noticeboard.install;

import lombok.extern.slf4j.Slf4j;
import org.hashtagcms.core.event.CmsDataChanged;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class NoticeChanges {

    @EventListener
    public void onChange(CmsDataChanged event) {
        if (event.is("notices")) {
            log.info("Notice {} was {} by {}", event.id(), event.action(), event.user());
        }
    }
}
```

This is where a real product clears a cache or calls another system. A plain listener runs in the request thread, so
make slow work `@Async` or a job. To send changes to another service without code, set a webhook instead
([Events and Webhooks](19-events-and-webhooks.md)).

### Step 8: install it and try it

1. Add the dependency to the app and restart it.
2. Fire the install event once:
   - in your own app: run `cms:install` again with the app's jar
     (`java -jar target/my-site.jar cms:install`). It skips tables that are already seeded and then tells add-ons to
     register;
   - with the bundle: `./htcms cms:packages-register`.

   On a new database, the first `cms:install` does it.
3. **Notices** is in the left menu. Add two notices.
4. **Admin > Layout > Frontend Modules > Add New**: Data Type **Custom**, Data Handler `noticeBoard@latest`, View
   Name `notice-board`, Service Params `limit=5`, and an alias such as `NOTICE_BOARD`.
5. **Admin > Pages Manager**: pick the category and platform, drag the module into a hook, save.
6. Open the category on the website. The notices are there. The same data is in the category's load-data answer
   from the API, with no extra code, and `GET /api/hashtagcms/public/service/v1/load-module?name=NOTICE_BOARD` (with
   the same `site`, `lang`, `platform` and `category`) answers the module alone. Add `format=html` to get it rendered
   through your template, and `withCss=true&withJs=true` to include the theme's stylesheets and scripts
   ([Headless Frontend](15-headless-frontend.md#one-module-or-hook-as-html)).

To show it on another site, copy the module in **Admin > Sites > Site Settings > Modules**.

### Optional: an action only some roles may use

1. Add a permission named `export` in **Admin > Permissions** and tick it for those roles in **Admin > Roles rights**
   (or insert the row from your install listener).
2. Mark the method; the admin permission interceptor checks it before the method runs and answers a refusal with 403:

```java
@AdminAction("export")                 // org.hashtagcms.common.web.AdminAction
@GetMapping("/export")
public ResponseEntity<?> export() {
    // ...build and return the file
}
```

3. In a template, show the button only when allowed: `th:if="${@cms.can('export')}"`.

See [Admin Permissions](17-admin-permissions.md) for checks in code (`can()`, `authorize()`) and read-only grants.

### Step 9: publish on Maven Central

1. Own a namespace: verify your `groupId` at [central.sonatype.com](https://central.sonatype.com) (a domain you control,
   or `io.github.<your-user>`), and create a publishing token.
2. Fill in the POM metadata Central requires: `name`, `description`, `url`, `licenses`, `developers` and `scm`.
3. Produce `-sources` and `-javadoc` jars and sign every artifact with GPG.
4. Upload with `org.sonatype.central:central-publishing-maven-plugin`.

HashtagCMS's own `pom.xml` has a `release` profile that does steps 3 and 4 (`mvn -Prelease deploy`, with the token in
the `central` server of `~/.m2/settings.xml`); copy it. After the release, anyone adds `com.acme:notice-board` to their
app and does step 8.

## Selling it or keeping it private

**You may.** HashtagCMS Java is released under the Apache License 2.0 ([LICENSE](../LICENSE)). You can build on it,
sell what you build, and keep your own code closed. If you hand over a copy of HashtagCMS itself, include its
licence and the [NOTICE](../NOTICE) file. The PHP edition is MIT, which also allows commercial use.

**For your own organisation**, you do not have to publish anything. Deploy the jar to your company's Maven repository
(Nexus, Artifactory, GitHub Packages, or a file repository) and depend on it from your apps.

**To sell it**, give customers access to such a private repository, or hand them the jar.

**To check a licence key at runtime (optional).** `org.hashtagcms:license-client-jvm` verifies a signed licence key
(RS256 JWT) offline, checks that it names your add-on, has not expired, matches the domain, and (online, cached) has not
been revoked. There are two ways to use it:

- **Through HashtagCMS's licence check** ([Licensing for add-on modules](21-licensing-add-ons.md)). Depend on
  `license-client-jvm`; HashtagCMS then registers a `LicenseEnforcer`. Use `@ConditionalOnLicense("notice-board")` on
  a bean, an `AbstractModuleLicenseGuard` to stop at startup, or `licenseEnforcer.has("notice-board")`. It reads the
  site-wide `htcms.license.*` settings (key from `HTCMS_LICENSE_KEY`), checks keys against the public key of the
  HashtagCMS licence server (`https://hashtagcms.org`), and gives each add-on a 14-day trial when no key is set. This
  fits add-ons whose keys that server issues.
- **With your own keys.** Build a `LicenseGate` yourself, with your own public key, your own key setting and your own
  licence server, so your add-on does not share the site's key with other add-ons:

```java
LicenseGate gate = LicenseGate.builder()
        .licenseKey(System.getenv("ACME_NOTICE_BOARD_KEY"))
        .publicKey(LicenseGate.loadPublicKey(yourPublicKeyPem))
        .host("https://licences.acme.example")
        .build();
if (!gate.licensed("notice-board", siteDomain)) {
    // register nothing, or show a notice
}
```

Ship only the public key; never the private one. The client's README lists every option and failure reason.

## See also

- [Extending HashtagCMS](07-extending-hashtagcms.md): the example consumer app and the four extension patterns
- [Creating an Admin Module](06-creating-admin-modules.md) and [Console Commands](02-console-commands.md)
- [Frontend Rendering](11-frontend-rendering.md): how a module becomes HTML
- [Events and Webhooks](19-events-and-webhooks.md) and [Admin Permissions](17-admin-permissions.md)
- [Licensing for add-on modules](21-licensing-add-ons.md)
