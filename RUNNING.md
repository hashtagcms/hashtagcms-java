# Running HashtagCMS Java day to day

To **install** for the first time (database, schema, your admin), follow the
[README's Installation section](README.md#installation). This page is for after that: building, starting, stopping
and the two command-line scripts.

## One command: `./htcms`

| Part | What it is for | Examples |
|---|---|---|
| Server | Build it, start and stop it, rebuild assets, run tests | `./htcms build`, `./htcms serve`, `./htcms status`, `./htcms stop` |
| CMS commands | Like PHP's `php artisan cms:*` (runs the jar without the web server) | `./htcms cms:install`, `./htcms cms:module`, `./htcms cms:help` |

`./htcms help` lists both. (The old `./cms` script is gone: `./cms run` is now `./htcms serve`, the rest keep their names.)

## Build

```bash
mvn -DskipTests -pl hashtagcms-app -am package   # the runnable jar
./htcms build                                      # the same, after rebuilding the admin and site assets
```

The jar is `hashtagcms-app/target/hashtagcms-app-<version>.jar` (the version in `pom.xml`, for example `1.0.1-SNAPSHOT` on a development branch). Use `mvn install` only when your own app depends on these
modules from `~/.m2` (see [docs/01](docs/01-installation.md)): your app keeps using the installed copies until you run
it again.

## Start and stop

```bash
./htcms serve          # in the background, log in hashtagcms-app.log
./htcms serve fg       # in the foreground (Ctrl+C stops it)
./htcms status       # running or not, and the URLs
./htcms stop         # or ./htcms restart
```

Without the script: `java -jar hashtagcms-app/target/hashtagcms-app-<version>.jar`, or `mvn spring-boot:run -pl hashtagcms-app`.

## Develop with hot reload

```bash
./htcms dev          # foreground, Ctrl+C stops it; needs Maven
```

`./htcms dev` runs the app from the source folders with the `dev` profile:

- Templates, CSS, JS and images are read straight from each module's `src/main/resources`: save, then reload the page.
- Java classes and other resources (properties, i18n): the changed module is recompiled and Spring Boot DevTools
  restarts the app, usually within about 10 seconds.
- Admin Vue components are compiled by npm: run `./htcms assets watch` in a second terminal.

It is for development only. The jar from `./htcms build` (what `./htcms serve` and production use) has no DevTools and
never turns the `dev` profile on.

## Where it runs

| What | URL |
|---|---|
| Website | `http://localhost:8082/hashtag-cms/` |
| Admin panel | `http://localhost:8082/hashtag-cms/admin` (sign-in page: `/hashtag-cms/admin/login`) |
| REST API | `http://localhost:8082/hashtag-cms/api/hashtagcms/` |
| Health check | `http://localhost:8082/hashtag-cms/api/hashtagcms/health-check` |
| Probes | `http://localhost:8082/hashtag-cms/actuator/health/liveness` and `.../actuator/health/readiness` |

The port is `server.port` (default 8082) and the path is `server.servlet.context-path` (default `/hashtag-cms`; set
it to `/` to serve from the root), in `config/application.properties` or as the environment variables `SERVER_PORT`
and `SERVER_SERVLET_CONTEXT_PATH`. Docker uses the same port and path. `./htcms` reads the same two settings, so it
watches the port the app really uses. If 8082 is taken, `./htcms stop` frees it, or `kill $(lsof -ti:8082)`.

There are no default credentials: you sign in with the admin you created at install. To change a password:
`./htcms cms:user-password you@example.com 'new-password'`.

## Configuration

The defaults are inside the jar (`hashtagcms-app/src/main/resources/application.properties` and `config/*.properties`).
Your own settings go in `config/application.properties` in the project folder: copy
[`config/application.properties.example`](config/application.properties.example) and uncomment what you change; git
ignores the copy. Environment variables (`SPRING_DATASOURCE_PASSWORD`, `SERVER_PORT`, ...) override the file, which
is the usual way on servers and in Docker. [docs/04](docs/04-config-reference.md) explains each key. The database is
any of MySQL, MariaDB, PostgreSQL or SQLite: `spring.datasource.url` picks it.

## Common commands

```bash
./htcms cms:help                                   # every command
./htcms cms:version
./htcms cms:module                                 # module creator wizard
./htcms cms:register-modules-from-view-folder      # register frontend modules from a theme folder
```

All of them are in [docs/02](docs/02-console-commands.md).
