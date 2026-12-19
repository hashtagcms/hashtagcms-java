# Running Without a Database Server (SQLite or In-Memory H2)

> This is the whole CMS with no database *server*. For a frontend with no database at all that reads another
> install's API, see [Headless Frontend](15-headless-frontend.md).

Two ways to run HashtagCMS with **no database server to set up**:

- **[SQLite](#sqlite--a-single-file-database)**: the whole CMS in one file. The schema,
  seed data, admin, languages and background jobs work as on MySQL, and the data is kept.
  Use it for **demos, trying the full CMS, local development and small sites**.
- **[In-memory H2](#in-memory-h2)**: the schema is generated in memory from the JPA
  entities and thrown away on shutdown, with empty tables. Use it for **automated tests
  and CI**.

---

## SQLite — a single-file database

Point the JDBC URL at a file. It is created on first use; there is no user name or password.

```bash
echo 'spring.datasource.url=jdbc:sqlite:./hashtagcms.db' >> config/application.properties
./htcms cms:install --admin-email you@example.com --admin-password 'choose-one'
java -jar hashtagcms-app/target/hashtagcms-app-<version>.jar
```

The web installer works too: leave out `cms:install`, start the jar and open `/install`.
`cms:language-install`, `cms:upgrade` and the admin behave as on MySQL. The driver ships
in `hashtagcms-core`, and the migrations in `db/hashtagcms/sqlite` are picked from the URL.

HashtagCMS sets SQLite up by itself (`SqliteDataSource`): dates are stored as text
(`yyyy-MM-dd HH:mm:ss`), foreign keys are enforced, write-ahead logging lets pages be read
while one request writes, and a request waits up to 30 seconds for the write lock. Settings
in the URL win, for example `jdbc:sqlite:./hashtagcms.db?busy_timeout=5000`.

> **Limits.** SQLite lets one connection write at a time, and the file must be on a local
> disk (not a network share). Run one server on it, not a cluster. For a busy site, or
> several servers, use MySQL, MariaDB or PostgreSQL ([Installation](01-installation.md)).
> To back it up, copy the file while the app is stopped, or run
> `sqlite3 hashtagcms.db ".backup copy.db"`.

---

## In-memory H2

> ⚠️ **Not for production.** The data is ephemeral (lost on every restart) and the
> schema comes from Hibernate's DDL generation, not the versioned migrations. For a
> persistent install, use SQLite (above) or a real database — see [Installation](01-installation.md).

### How it differs from a normal install

| | Normal install (MySQL) | No-database (H2) |
|---|---|---|
| Database | You create it (`CREATE DATABASE …`) | None — in-memory, auto-created at boot |
| Schema | `cms:install` (Flyway baseline) or Flyway on startup | **Hibernate `ddl-auto`** builds it from entities |
| Seed data | `cms:install` loads the JSON seed | None by default (empty tables) — see [Getting data](#getting-usable-data) |
| Persistence | Durable | Ephemeral — gone on restart |
| `cms:install` | Yes | **No** (its Flyway migrations exist for MySQL/MariaDB, PostgreSQL and SQLite, not H2) |

---

### Option A — Use the example consumer app (ready-made)

The example app ([`examples/consumer-app`](../examples/consumer-app)) is already a
complete no-database setup: it boots the whole CMS stack (`admin` + `api` + `frontend`)
on in-memory H2, and is the project's own integration harness.

```bash
# runs the full context on H2 — no MySQL, no setup
mvn test -pl examples/consumer-app
```

Its tests boot the entire Spring context on H2 and exercise real persistence (see
[`ConsumerAppIntegrationTest`](../examples/consumer-app/src/test/java/com/example/consumer/ConsumerAppIntegrationTest.java)),
proving the CMS runs end-to-end with zero database provisioning. Copy this module as
the starting point for your own no-DB app.

---

### Option B — Configure your own app for in-memory H2

#### 1. Add the H2 dependency (runtime)

```xml
<dependency>
    <groupId>com.h2database</groupId>
    <artifactId>h2</artifactId>
    <scope>runtime</scope>
</dependency>
```

#### 2. Point the datasource at in-memory H2

In `application.properties` (this is exactly the working config the example app uses):

```properties
# In-memory H2 in MySQL-compatibility mode
spring.datasource.url=jdbc:h2:mem:cms;MODE=MySQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=VALUE;DB_CLOSE_DELAY=-1
spring.datasource.driver-class-name=org.h2.Driver
spring.datasource.username=sa
spring.datasource.password=

# Let Hibernate build (and drop) the schema from the entities
spring.jpa.database-platform=org.hibernate.dialect.H2Dialect
spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect
spring.jpa.hibernate.ddl-auto=create-drop
spring.jpa.generate-ddl=true

# No migrations, no external cache
htcms.db.migrate=false
htcms.cache.enabled=false
spring.cache.type=none
```

Key points:
- **`MODE=MySQL`** makes H2 accept the entities' MySQL-flavoured mappings.
- **`ddl-auto=create-drop`** creates the schema at startup and drops it at shutdown
  (use `update` if you want it to survive within a single run but not across restarts —
  still ephemeral for `mem:`).
- **`DB_CLOSE_DELAY=-1`** keeps the in-memory DB alive for the life of the JVM (so it
  isn't dropped when the first connection closes).
- **Flyway is disabled**: the versioned migrations are written for MySQL/MariaDB, PostgreSQL and
  SQLite, not H2; Hibernate owns the schema here.

#### 3. Entity and repository scanning

Nothing to add: a plain `@SpringBootApplication` finds your own entities and repositories under its
package, and `hashtagcms-core` registers the shipped ones (`org.hashtagcms.core.model`,
`org.hashtagcms.core.repo`) itself.

```java
@SpringBootApplication
public class MyApp { … }
```

(See [Extending HashtagCMS](07-extending-hashtagcms.md#how-a-consumer-app-wires-itself-to-the-cms) for the full wiring.)

#### 4. Run

```bash
mvn spring-boot:run
# or run the packaged jar
```

The context starts on H2 with a fresh, empty schema.

---

### Getting usable data

With H2 + `create-drop` the tables start **empty** — there is no site, category,
module, or admin user, so the admin UI and rendered pages have nothing to show. Pick
what fits your goal:

- **Automated tests / CI** — use `hashtagcms-testkit` (test scope). It serves canned page data via `FakeLoadDataProvider`, so tests don't
  need any seeded rows. This is what the example app's tests do. See
  [Extending HashtagCMS → TestKit](07-extending-hashtagcms.md#testing-your-extensions--the-testkit).
- **Interactive dev with real screens** — you need seed data (sites, categories,
  modules, an admin user). `cms:install` seeds a migrated database, not H2's generated
  schema, so for a browsable, data-backed CMS without a server use
  [SQLite](#sqlite--a-single-file-database) rather than H2. In-memory H2 is best for *code/wiring* work and tests, not for
  exercising the full seeded admin UI.
- **Inspect the H2 schema** while running — enable the console:
  ```properties
  spring.h2.console.enabled=true   # then browse /h2-console
  ```

---

## When to use which

| Goal | Use |
|---|---|
| Run tests / CI, try the wiring of a consumer app | **[In-memory H2](#in-memory-h2)** |
| A browsable CMS with seeded content, no server: a demo, local work, a small site | **[SQLite](#sqlite--a-single-file-database)** |
| Production with real traffic, or several servers | [Installation](01-installation.md) (MySQL, MariaDB or PostgreSQL + `cms:install`) |

## See also
- [Installation](01-installation.md) — persistent MySQL install with schema + seed.
- [Extending HashtagCMS](07-extending-hashtagcms.md) — the example app and its TestKit.
- [Console Commands](02-console-commands.md) — `cms:install` and the other `cms:*` tools.
