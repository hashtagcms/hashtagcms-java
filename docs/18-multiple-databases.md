# Query Modules on Another Database

A **Query** or **QueryService** module normally runs its SQL on the CMS's own database. It can run it
on another database instead, for example a reporting or CRM database, by naming that database in the
module's **Description** field. This is the same feature as in PHP HashtagCMS, where the name is a
connection from Laravel's `config/database.php`.

## 1. Declare the database

Give each extra database a short name of your own and list its settings under
`htcms.datasources.<name>`, in `config/hashtagcms.properties`, `application.properties` or any other
property source:

```properties
# The CMS's own database: unchanged, still spring.datasource.*
spring.datasource.url=jdbc:mysql://localhost:3306/hashtagcms

# Extra database "reports" (MySQL)
htcms.datasources.reports.url=jdbc:mysql://reports-host:3306/analytics
htcms.datasources.reports.username=report_user
htcms.datasources.reports.password=${REPORTS_DB_PASSWORD}

# Extra database "crm" (PostgreSQL)
htcms.datasources.crm.url=jdbc:postgresql://crm-host:5432/crm
htcms.datasources.crm.username=crm_reader
htcms.datasources.crm.password=${CRM_DB_PASSWORD}
```

The same settings can come from environment variables alone, with no file edit:

```bash
HTCMS_DATASOURCES_REPORTS_URL=jdbc:mysql://reports-host:3306/analytics
HTCMS_DATASOURCES_REPORTS_USERNAME=report_user
HTCMS_DATASOURCES_REPORTS_PASSWORD=secret
```

| Key | Default | Meaning |
| :--- | :--- | :--- |
| `htcms.datasources.<name>.url` | *(required)* | JDBC URL of the database. |
| `htcms.datasources.<name>.username` | *(none)* | User to connect as. |
| `htcms.datasources.<name>.password` | *(none)* | Its password. Keep it in an environment variable. |
| `htcms.datasources.<name>.driver-class-name` | *(from the URL)* | Only needed when the driver can't be found from the URL. |
| `htcms.datasources.<name>.maximum-pool-size` | `5` | Most connections kept open to this database. |
| `htcms.datasources.<name>.read-only` | `true` | Connections are opened read-only. Turn off only for a driver that refuses read-only connections. |

A name is letters, digits, `_` and `-`. Declare as many as you need.

## 2. Name it in the module

In **Admin > Modules**, open the Query (or QueryService) module and type the name, and nothing else,
into **Description**:

| Field | Value |
| :--- | :--- |
| Name | Top pages |
| Data Type | Query |
| Data Handler | `SELECT page, total FROM visits ORDER BY total DESC LIMIT 5` |
| Description | `reports` |

That query now runs on the `reports` database. The rows reach the module's view as `data`, exactly as
for a query on the CMS's own database. A QueryService module runs its **Query Statement** there; its
service call is unchanged.

| Description | Database used |
| :--- | :--- |
| *(empty)* | the CMS's own database |
| `reports` (a declared name; spaces around it are ignored) | `reports` |
| `Top 5 pages this week` (any other text) | the CMS's own database |
| `crm` when `crm` is not declared | the CMS's own database |

So a normal description never breaks a module, and a module set up in PHP works in Java once the same
name is declared here.

## How it works

- Each name gets its own small connection pool (Hikari), opened the first time a module uses it and
  closed when the application stops. An extra database that no module names is never connected to.
- The CMS's own data source, JPA and Flyway are not touched. HashtagCMS never migrates, seeds or
  writes to an extra database.
- Connections are read-only: MySQL and MariaDB refuse writes, PostgreSQL runs every statement in a
  read-only transaction, and SQLite opens the file read-only. A module query should only select.
- Named parameters work as on the CMS's database: `WHERE site_id = :site_id` is bound from the
  module's data key map and the page's context, never pasted into the SQL.
- A JSON query (with `htcms.admin.json-query-in-query-module=true`) is turned into SQL for the extra
  database's own dialect.
- Only declared names can be reached. A module row can't point at a database by URL.

## Drivers

HashtagCMS ships the MySQL, MariaDB, PostgreSQL and SQLite drivers, so those work as they are. For
any other database, such as SQL Server or Oracle, add its JDBC driver to your application's own
dependencies; the URL is then all you set.

```xml
<dependency>
    <groupId>com.microsoft.sqlserver</groupId>
    <artifactId>mssql-jdbc</artifactId>
    <scope>runtime</scope>
</dependency>
```

## PHP and Java side by side

| | PHP | Java |
| :--- | :--- | :--- |
| Declare a database | `config/database.php` → `'connections' => ['reports' => [...]]` | `htcms.datasources.reports.*` |
| Pick it in a module | Description: `reports` | Description: `reports` |
| Unknown name or real text | default database | default database |
| Query and QueryService | both | both |
