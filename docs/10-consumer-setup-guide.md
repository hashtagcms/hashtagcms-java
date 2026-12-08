# Consumer Setup Guide — running your own app on HashtagCMS

The install steps for an app that uses HashtagCMS as a dependency are in the
[Installation Guide](01-installation.md):

- [A. Add HashtagCMS to your existing Spring Boot project](01-installation.md#a-add-hashtagcms-to-your-existing-spring-boot-project)
- [B. Start a new project that uses HashtagCMS as a dependency](01-installation.md#b-start-a-new-project-that-uses-hashtagcms-as-a-dependency)
- [D. API only](01-installation.md#d-api-only), [E. Website only](01-installation.md#e-website-only-no-database),
  [F. Admin panel only](01-installation.md#f-admin-panel-only), and
  [Split deployment](01-installation.md#split-deployment-api-admin-and-website-on-separate-servers)

This page keeps what comes after the install: the production checklist and the common problems.

---

## Production checklist

- [ ] A managed MySQL, MariaDB or PostgreSQL (not in-memory; SQLite only for one server); connection pool sized for your load.
- [ ] Schema provisioned by `cms:install` (or Flyway with `baseline-on-migrate`), and a
      migration strategy for upgrades.
- [ ] Redis only if you want a shared cache: set `htcms.redis.enabled=true` plus `spring.data.redis.*` (default is an in-memory cache).
- [ ] Secrets (DB password, mail and storage credentials) supplied via environment, not properties files.
- [ ] Your admin user's password set to a strong value (`cms:user-password`).
- [ ] `htcms.security.remember-me-key` (env `REMEMBER_ME_KEY`) set, so remember-me cookies survive a restart.
- [ ] `htcms.security.password-reset.base-url` set to your public URL, and `spring.mail.*` for SMTP.
- [ ] `htcms.security.registration-enabled=false` if only staff create accounts.
- [ ] Background jobs: the default `htcms.jobs.driver=database` needs nothing more; see
      [Background jobs](03-configuration.md#background-jobs) for Redis or SQS.
- [ ] Uploaded files on lasting storage: a persistent `uploads/` folder, or `htcms.storage.driver=s3`, `minio` or `gcs`.

---

## Troubleshooting

| Symptom | Likely cause | Fix |
|---|---|---|
| `Table 'x' doesn't exist` at runtime | Schema not provisioned | Run `java -jar my-app.jar cms:install` ([Installation](01-installation.md#creating-the-tables-and-the-first-admin)), or set `htcms.db.migrate=true` |
| Admin loads but has no sites/modules | Schema created but not seeded | Run `cms:install` once to load the CMS data |
| Can't resolve `org.hashtagcms:*` artifacts | Version not yet on Maven Central, or a mirror blocks it | Before the Maven Central release, `mvn -DskipTests install` in a clone; otherwise check the version and your `settings.xml` mirrors |
| Can't log in | No admin user created | `cms:install --admin-email … --admin-password …`, or `cms:user-password <email> <pwd>` |

---

## See also
- [Installation](01-installation.md) — every way to install and run HashtagCMS.
- [Configuration](03-configuration.md) / [Configuration Reference](04-config-reference.md).
- [Extending HashtagCMS](07-extending-hashtagcms.md) — add modules, override controllers, swap the data provider.
- [Console Commands](02-console-commands.md) — `cms:install` and the other `cms:*` tools.
- [Running Without a Database](09-running-without-a-database.md) — SQLite, and in-memory H2 for tests and CI.
