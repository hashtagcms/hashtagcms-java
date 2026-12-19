<p align="center">
  <img src="docs/img/hashtagcms-java-logo.png" alt="HashtagCMS Java Edition" width="440">
</p>

# HashtagCMS — Java Edition

A headless, multi-site CMS for **Spring Boot 4 / Java 21**, with the same data model and API as the PHP/Laravel
HashtagCMS. It comes as three parts you can use together or apart:

- **API**: the headless REST API (`hashtagcms-api`).
- **Admin panel**: manage sites, pages, modules, users and permissions (`hashtagcms-admin`).
- **Website**: server-rendered pages with themes (`hashtagcms-frontend`), reading the database directly or another
  install's API, so it can run with no database at all.

Each part is a Spring Boot auto-configured library: add the dependency and it wires itself. Define your own bean with
the same name and it replaces the shipped one, so you can change behaviour without forking. Or run everything at once
from the ready-made bundle jar.

Free and open source under the Apache License 2.0 (see [LICENSE](LICENSE)). The PHP edition is MIT-licensed; both are
free.

### HashtagCMS ecosystem

The Java edition is one half of the HashtagCMS ecosystem. Both editions share one data model and one headless API.

![HashtagCMS Ecosystem](docs/img/hashtagcms-ecosystem.png)

---

## Installation

Pick how you want to run it. Each path is covered step by step, in Maven and Gradle, in the
**[Installation Guide](docs/01-installation.md)**.

| You want to | Add | Database? | Guide |
|---|---|---|---|
| Add the CMS to your existing Spring Boot app | `hashtagcms-starter` | Yes | [A](docs/01-installation.md#a-add-hashtagcms-to-your-existing-spring-boot-project) |
| Start a new project with HashtagCMS as a dependency | `hashtagcms-starter` | Yes | [B](docs/01-installation.md#b-start-a-new-project-that-uses-hashtagcms-as-a-dependency) |
| Run the CMS as it is, from GitHub or Docker | the bundle | Yes (SQLite is enough to try it) | [C](docs/01-installation.md#c-clone-from-github-and-run) |
| Serve only the REST API | `hashtagcms-api` | Yes | [D](docs/01-installation.md#d-api-only) |
| Serve only the website, reading an API | `hashtagcms-frontend` | **No** | [E](docs/01-installation.md#e-website-only-no-database) |
| Serve only the admin panel | `hashtagcms-admin` | Yes | [F](docs/01-installation.md#f-admin-panel-only) |
| API, admin and website on separate servers | D + F + E | One shared database | [Split deployment](docs/01-installation.md#split-deployment-api-admin-and-website-on-separate-servers) |
| Only the pages in your app (your own sign-up, blog, sitemap; no public API) | `hashtagcms-frontend` + `hashtagcms-api`, both route switches off | Yes | [Pages only](docs/01-installation.md#a2-things-to-check-in-an-existing-app) |

### Quick start (try it with no database server)

Needs JDK 21 and Maven 3.9+.

```bash
git clone https://github.com/hashtagcms/hashtagcms-java.git
cd hashtagcms-java
mvn -DskipTests -pl hashtagcms-app -am package
echo 'spring.datasource.url=jdbc:sqlite:./hashtagcms.db' > config/application.properties   # your settings file
./htcms cms:install --admin-email you@example.com --admin-password 'Choose-a-strong-one1!'
./htcms serve
```

Then open the website at `http://localhost:8082/hashtag-cms/` and the admin at `http://localhost:8082/hashtag-cms/admin`.
Every other setting keeps its default; [`config/application.properties.example`](config/application.properties.example)
lists what you can change. For MySQL, MariaDB, PostgreSQL or Docker, see [path C](docs/01-installation.md#c-clone-from-github-and-run).

### Using it as a dependency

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

<dependencies>
  <dependency>
    <groupId>org.hashtagcms</groupId>
    <artifactId>hashtagcms-starter</artifactId>   <!-- or hashtagcms-api / -admin / -frontend -->
  </dependency>
</dependencies>
```

```groovy
dependencies {
    implementation platform('org.hashtagcms:hashtagcms-bom:1.0.0')
    implementation 'org.hashtagcms:hashtagcms-starter'
}
```

The artifacts are on Maven Central under `org.hashtagcms`.

---

## Modules

| Artifact | Role |
|---|---|
| `hashtagcms-starter` | One dependency that brings `api`, `admin` and `frontend` |
| `hashtagcms-api` | Headless REST API, at the same paths as the PHP edition |
| `hashtagcms-admin` | Admin panel |
| `hashtagcms-frontend` | Website rendering (Thymeleaf), from the database or from an API |
| `hashtagcms-bom` | Bill of Materials that aligns all module versions |
| `hashtagcms-testkit` | Test doubles for your own tests (`test` scope) |
| `hashtagcms-core` | Entities, repositories, the Eloquent-style query layer, migrations (comes with `api` and `admin`) |
| `hashtagcms-common`, `-contract`, `-support` | Shared interfaces, data shapes and database-free helpers (come in on their own) |
| `hashtagcms-app` | The runnable bundle: everything together, plus the web installer and the `cms:*` console |
| `examples/consumer-app` | A sample app that overrides controllers, extends models and swaps the data provider |

## Documentation

All pages are listed in [docs/00-index.md](docs/00-index.md). The ones most people need:

- [Installation](docs/01-installation.md): every way to install and run it
- [RUNNING.md](RUNNING.md): day-to-day use of `./htcms` (the server and the CMS commands)
- [Console Commands](docs/02-console-commands.md): `cms:install`, the generators and the other `cms:*` commands
- [Configuration](docs/03-configuration.md) and the [Configuration Reference](docs/04-config-reference.md)
- [Creating Admin Modules](docs/06-creating-admin-modules.md), [Extending HashtagCMS](docs/07-extending-hashtagcms.md)
  and [Overriding Admin Controllers](docs/08-overriding-admin-controllers.md)
- [Headless Frontend](docs/15-headless-frontend.md): the website with no database of its own
- [Admin Permissions](docs/17-admin-permissions.md) and [Query Modules on Another Database](docs/18-multiple-databases.md)
- [Upgrading](docs/14-github-setup-and-upgrade.md): `./htcms cms:upgrade`

Concepts such as sites, platforms, hooks, modules and zones are the same as in the PHP edition, so its
[documentation](https://github.com/hashtagcms/hashtagcms/tree/master/docs) applies.

## Contributing and security

See [CONTRIBUTING.md](CONTRIBUTING.md) and [SECURITY.md](SECURITY.md). Changes are listed in
[CHANGELOG.md](CHANGELOG.md).
