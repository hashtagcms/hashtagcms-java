# GitHub Setup, Upgrade Workflow (`cms:upgrade`), and Release Checklist

This document covers the end-to-end journey for someone downloading **HashtagCMS Java** from GitHub, the design for a **`cms:upgrade`** command (pulling new releases from GitHub and running Flyway migrations), and a **security hardening checklist**.

---

## 1. Fresh Download from GitHub — What a User Does

When someone clones or downloads HashtagCMS Java from GitHub:

```bash
git clone https://github.com/hashtagcms/hashtagcms-java.git
cd hashtagcms-java
```

### Step 1: Prerequisites
- **JDK 21** (`java -version`)
- **Maven 3.9+** (`mvn -version`)
- **MySQL 8.x, MariaDB 10.6+ or PostgreSQL 13+** (or a SQLite file, or H2 in-memory, for evaluation — see [09-running-without-a-database.md](09-running-without-a-database.md))
- **Redis** *(optional, only if `REDIS_ENABLED=true`; the default cache is in memory)*

### Step 2: Configure Environment & Database
Create an empty database (MySQL shown; for PostgreSQL use `createdb mycms` and a `jdbc:postgresql://` URL) and configure credentials (via environment variables or `hashtagcms-app/src/main/resources/application.properties`):

```bash
mysql -uroot -p -e "CREATE DATABASE mycms CHARACTER SET utf8mb4;"
cp .env.example .env
```

Set at minimum:
- `SPRING_DATASOURCE_URL=jdbc:mysql://localhost:3306/mycms`
- `SPRING_DATASOURCE_USERNAME=<user>`
- `SPRING_DATASOURCE_PASSWORD=<strong-password>`

### Step 3: Build
```bash
mvn clean install        # or: ./cms build
```

### Step 4: Provision Schema & Seed Data (Flyway + Seeder)
```bash
SPRING_DATASOURCE_URL="jdbc:mysql://localhost:3306/mycms" \
  ./htcms cms:install --admin-email admin@yourdomain.com --admin-password 'StrongPassword!'
```
This runs the Flyway baseline (`V1__baseline.sql`), seeds `classpath:db/seed/*.json`, and creates the `Staff` admin account.

### Step 5: Run
```bash
./cms run
# or: java -jar hashtagcms-app/target/hashtagcms-app-1.0.0.jar
```
- Frontend: `http://localhost:8082/hashtag-cms/`
- Admin: `http://localhost:8082/hashtag-cms/admin/dashboard`
- API: `http://localhost:8082/hashtag-cms/api/hashtagcms/`

---

## 2. Upgrade Workflow (`cms:upgrade`) — Design

Currently `./htcms` has `cms:install` and `cms:version`, but **no `cms:upgrade` command**. Below is the recommended design for `cms:upgrade` so users can upgrade from GitHub and run migrations safely.

### Proposed CLI Usage
```bash
./htcms cms:upgrade                    # upgrade to latest GitHub release
./htcms cms:upgrade --version v1.2.0   # upgrade to a specific tag/release
./htcms cms:upgrade --dry-run          # check available version & pending Flyway migrations only
```

### Step-by-Step Execution Flow
1. **Version Check**:
   - Read the current version (same source as `cms:version`).
   - Query GitHub Releases API (`https://api.github.com/repos/hashtagcms/hashtagcms-java/releases/latest` or `/releases/tags/<version>`).
   - If already on the target version, exit cleanly.
2. **Pre-flight & Backup**:
   - Verify DB connectivity and check `flyway_schema_history`.
   - Back up the current runnable JAR (`hashtagcms-app-*.jar`) and `config/` directory (e.g., to `.backups/<timestamp>/`).
   - Recommend/trigger a DB snapshot before applying destructive migrations.
3. **Download & Verify Artifact from GitHub**:
   - Download the release asset (`hashtagcms-app-<version>.jar` + `.sha256` checksum file) from GitHub Releases (or pull + `mvn package` if running from a git clone).
   - **Verify SHA-256 checksum** before replacing any binary. Never execute an unverified download.
   - Preserve the user's `config/*.properties`, `.env`, and `uploads/` files.
4. **Run Flyway Migrations**:
   - Invoke `Flyway.configure().dataSource(dataSource).baselineOnMigrate(true).locations("classpath:db/migration").load().migrate()` using the **new** JAR's `V2__*.sql`, `V3__*.sql`, ... scripts.
   - Important: Never modify `V1__baseline.sql` after release — all schema changes must be new incremental `V<n>__<description>.sql` files.
   - If multi-DB (MySQL + PostgreSQL) is supported, use `classpath:db/migration/{vendor}`.
5. **Post-Upgrade**:
   - Clear Redis/Spring caches if configured.
   - Print the new version, migrations executed, and prompt to restart the service (`./cms restart` or `systemctl restart ...`).

### For Consumer Apps (Using the BOM)
Consumer apps that embed `hashtagcms-admin`, `hashtagcms-api`, and `hashtagcms-frontend` upgrade by:
1. Bumping `${hashtagcms.version}` in their `pom.xml`.
2. Enabling Flyway on startup (`spring.flyway.enabled=true`, `spring.flyway.baseline-on-migrate=true`) or running Flyway via their own CI/CD migration step.

---

## 3. Security Hardening Checklist

Items identified during the security audit of `hashtagcms-java`:

| Priority | Area | Finding | Recommended Fix |
|---|---|---|---|
| **Critical** | `InstallController` (`/install/**`) | Endpoints (`/install/save`, `/install/seed?force=true`, `/install/migrate`) remain unauthenticated after installation | Block `/install/**` once users/sites exist (PHP `EnsureNotInstalled` parity) or gate behind `cms.installer.enabled=false` |
| **High** | `WebSecurityConfig` (CSRF & Remember-Me) | `.csrf(AbstractHttpConfigurer::disable)` is set globally despite CSRF tokens wired in admin templates; `rememberMe` uses hardcoded key `"hashtagcms-remember-me"` and `alwaysRemember(true)` | Re-enable CSRF for `/admin/**` and web forms (exempt only stateless `/api/**`), externalize remember-me key to env var, disable `alwaysRemember(true)` |
| **High** | `QueryServiceModuleLoader` (SQL Injection) | `:key` placeholders are substituted with `String.replaceAll(...)` directly into native SQL (`entityManager.createNativeQuery`) | Use JPA named parameters (`query.setParameter(...)`) or `NamedParameterJdbcTemplate` |
| **Medium** | `RedisCacheConfig` (Deserialization) | `BasicPolymorphicTypeValidator` allows `Object.class` | Restrict `allowIfSubType` to `org.hashtagcms.` and safe `java.util.` / `java.time.` classes |
| **Medium** | `CacheController` (`/api/hashtagcms/private/cache/**`) | `requireAuth()` allows any non-anonymous user (including frontend `Visitor` accounts) to list/flush caches | Require `Staff`/Admin role or an admin API token/`api_secret` |
| **Medium** | `application.properties` & Rate Limiting | Default fallback passwords (`root_password`, `redis_password`); `ApiProperties.Throttle` limits are defined but not enforced | Remove insecure fallbacks in prod profiles; add a rate-limiting filter/interceptor for login, register, password reset, contact, and KPI routes |
