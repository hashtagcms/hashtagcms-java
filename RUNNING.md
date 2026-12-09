# Running HashtagCMS Java day to day

To **install** for the first time (database, schema, your admin), follow the
[README's Installation section](README.md#installation). This page is for after that: building, starting, stopping
and the two command-line scripts.

## Two scripts

| Script | What it is for | Examples |
|---|---|---|
| `./cms` | The web server: build it, start and stop it, rebuild assets, run tests | `./cms build`, `./cms run`, `./cms status`, `./cms stop` |
| `./htcms` | The CMS commands, like PHP's `php artisan` (runs the jar without the web server) | `./htcms cms:install`, `./htcms cms:module`, `./htcms cms:help` |

## Build

```bash
mvn -DskipTests -pl hashtagcms-app -am package   # the runnable jar
./cms build                                      # the same, after rebuilding the admin and site assets
```

The jar is `hashtagcms-app/target/hashtagcms-app-1.0.0.jar`. Use `mvn install` only when your own app depends on these
modules from `~/.m2` (see [docs/01](docs/01-installation.md)): your app keeps using the installed copies until you run
it again.

## Start and stop

```bash
./cms run          # in the background, log in hashtagcms-app.log
./cms run fg       # in the foreground (Ctrl+C stops it)
./cms status       # running or not, and the URLs
./cms stop         # or ./cms restart
```

Without the script: `java -jar hashtagcms-app/target/hashtagcms-app-1.0.0.jar`, or `mvn spring-boot:run -pl hashtagcms-app`.

## Develop with hot reload

```bash
./cms dev          # foreground, Ctrl+C stops it; needs Maven
```

`./cms dev` runs the app from the source folders with the `dev` profile:

- Templates, CSS, JS and images are read straight from each module's `src/main/resources`: save, then reload the page.
- Java classes and other resources (properties, i18n): the changed module is recompiled and Spring Boot DevTools
  restarts the app, usually within about 10 seconds.
- Admin Vue components are compiled by npm: run `./cms assets watch` in a second terminal.

It is for development only. The jar from `./cms build` (what `./cms run` and production use) has no DevTools and
never turns the `dev` profile on.

## Where it runs

| What | URL |
|---|---|
| Website | `http://localhost:8082/hashtag-cms/` |
| Admin panel | `http://localhost:8082/hashtag-cms/admin` (sign-in page: `/hashtag-cms/login`) |
| REST API | `http://localhost:8082/hashtag-cms/api/hashtagcms/` |
| Health check | `http://localhost:8082/hashtag-cms/api/hashtagcms/health-check` |

The port is `server.port` (default 8082) and the path is `server.servlet.context-path` (default `/hashtag-cms`; set
it to `/` to serve from the root), in `config/application.properties` or as the environment variables `SERVER_PORT`
and `SERVER_SERVLET_CONTEXT_PATH`. Docker uses the same port and path. `./cms` reads the same two settings, so it
watches the port the app really uses. If 8082 is taken, `./cms stop` frees it, or `kill $(lsof -ti:8082)`.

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
