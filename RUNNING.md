# HashtagCMS Java — Getting Started & Run Guide

A quick-start and operational guide for building, configuring, and running **HashtagCMS Java**.

---

## 1. Prerequisites

Before starting the application, ensure the following services and tools are running:

- **Java Development Kit (JDK)**: Java 21+ (`java -version`)
- **Maven**: 3.9+ (`mvn -version`)
- **Database**: MySQL 8, MariaDB or PostgreSQL (for example MySQL on port `3306`, database `test_htcms`, or as configured in properties)
- **Redis** (optional): only when `REDIS_ENABLED=true`, on port `6379` by default

---

## 2. Build Instructions

To clean and compile all modules:

```bash
# Build the entire project
mvn clean install -DskipTests

# Or package just the application module
mvn -q -DskipTests -pl hashtagcms-app -am package
```

The resulting executable fat JAR is located at:
```
hashtagcms-app/target/hashtagcms-app-1.0.0.jar
```

---

## 3. How to Run

### Tip: If Port 8082 is Already in Use
Kill any previous instance occupying port 8082:
```bash
# Find and kill process on port 8082
kill -9 $(lsof -ti:8082) 2>/dev/null || true
# Or stop the jar by name
pkill -f hashtagcms-app-1.0.0.jar || true
```

### Option A: Run via Executable JAR (Recommended)

In foreground:
```bash
java -jar hashtagcms-app/target/hashtagcms-app-1.0.0.jar
```

In background with logging:
```bash
nohup java -jar hashtagcms-app/target/hashtagcms-app-1.0.0.jar > /tmp/hashtagcms-app.log 2>&1 &
```

To stop a background process:
```bash
pkill -f hashtagcms-app-1.0.0.jar
```

### Option B: Run via Maven Spring Boot Plugin

```bash
mvn spring-boot:run -pl hashtagcms-app
```

---

## 4. Application URLs & Default Credentials

By default, the server runs on port **8082** under the servlet context path **/hashtag-cms**.

| Area | URL |
| :--- | :--- |
| **Frontend Home** | [http://localhost:8082/hashtag-cms](http://localhost:8082/hashtag-cms) |
| **Admin Login** | [http://localhost:8082/hashtag-cms/login](http://localhost:8082/hashtag-cms/login) |
| **Admin Dashboard** | [http://localhost:8082/hashtag-cms/admin/dashboard](http://localhost:8082/hashtag-cms/admin/dashboard) |

### Admin Login Credentials

The bundled seed data contains no user accounts. Create the first admin during install (see [Console commands](#6-cli-management-commands-htcms)):

```bash
./htcms cms:install --admin-email you@yourcompany.com --admin-password '<a strong password>'
```

- Leave out `--admin-password` and a random password is generated and printed once.
- Leave out both options and, if no admin exists yet, `admin@example.com` is created with a random password, printed once.
- With the web installer, call `POST /install/run` and then `POST /install/save` with `adminEmail` and `adminPassword` (at least 8 characters). The installer closes as soon as an admin exists.

The account gets the Super Admin role. Change a password later with `./htcms cms:user-password`.

---

## 5. Configuration & Base Path

Configuration files are located in `hashtagcms-app/src/main/resources/`:

### Core Infrastructure (`application.properties`)
- `server.port=8082` — Web server port (overridable via `SERVER_PORT` or `PORT`).
- `server.servlet.context-path=/hashtag-cms` — Base servlet context path mounting the application (`SERVER_SERVLET_CONTEXT_PATH`).
- `spring.datasource.*` — database connection (MySQL, MariaDB or PostgreSQL; the URL picks it) (`SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`).
- `htcms.redis.enabled` (`REDIS_ENABLED`, default `false`) and `spring.data.redis.*` — whether to cache in Redis, and its host, port and password (`SPRING_DATA_REDIS_HOST`, `SPRING_DATA_REDIS_PORT`, `SPRING_DATA_REDIS_PASSWORD`).
- See [`.env.example`](.env.example) at the repository root for a complete reference of all environment variables.

### Admin Configuration (`config/hashtagcmsadmin.properties`)
- `htcms.admin.prefix=/admin` — Admin panel URL prefix.
- The admin frontend automatically joins `server.servlet.context-path` + `htcms.admin.prefix` to form the admin `base_path` (e.g. `/hashtag-cms/admin`).
- Database tables (such as `sites`) do **not** store hardcoded paths, keeping deployments portable across any subfolder or root domain.

---

## 6. CLI Management Commands (`./htcms`)

HashtagCMS Java includes an artisan-style CLI tool (`./htcms` wrapper).

### Common Commands

```bash
# List all available commands
./htcms help

# Show installation instructions
./htcms cms:showInstructions

# Show CMS version
./htcms cms:version

# Reset / update user password
./htcms cms:user-password admin@example.com "new_password"

# Module creator wizard
./htcms cms:module

# Register frontend modules from a theme folder
./htcms cms:register-modules-from-view-folder
```
