# Admin Permissions and Adding Your Own

The admin panel ships with six permissions: `read`, `edit`, `delete`, `approve`, `publish` and `download`.
You can add your own, such as `export`, `duplicate` or `assign`, without changing any HashtagCMS code.
This is the same model as the PHP edition (its `docs/47-adding-your-own-permission.md`); only the syntax differs.

| | PHP | Java |
|---|---|---|
| Mark a controller method | `#[AdminAction('export')]` | `@AdminAction("export")` |
| Check in a controller | `$this->can('export', $record)` | `can("export", record)` |
| Refuse with a 403 | `$this->authorize('export')` | `authorize("export")` |
| Show or hide in a template | `@can('export') ... @endcan` | `th:if="${@cms.can('export')}"` |
| Read-only grant setting | `hashtagcmsadmin.permissions.readonly_actions` | `htcms.admin.permissions.read-only-actions` |
| Own rules for a module | a policy extending `BaseCmsPolicy` | a `ModulePolicy` bean |

## How a permission check works

Every admin check goes through `PermissionService.can(userId, module, action, record)`. The interceptor,
`@AdminAction`, the controller's `can()` and `authorize()`, and `@cms.can()` in templates all call it, so they
always agree. A check runs in this order:

1. No signed-in user: refused.
2. A super admin or admin (role `super-admin`, `super-duper-admin` or `admin`, or role id 1 or 2): allowed.
3. If a `ModulePolicy` bean exists for the module, it decides. Otherwise the standard rules follow.
4. The module must be granted to the user (Admin > Authors > Permissions, table `cms_permissions`).
5. A **read-only** grant allows only the actions in `htcms.admin.permissions.read-only-actions`
   (default `read,download`). Everything else is refused, whatever the role allows.
6. The user's role must hold the permission (Admin > Roles rights, table `permission_role`). Any name in the
   `permissions` table works.
7. When a record is checked, a contributor must own it (`insert_by`, else `user_id`).

Before the policy, a module must offer the action at all: delete and publish run only on modules whose
`actionFields(...)` list them (an empty `actionFields()` offers nothing, as on the CMS log).

## Step 1: add the permission

In **Admin > Permissions**, add a row with the name you will use in code, such as `export`, and tick it for the
roles that should have it in **Admin > Roles rights**. A module or package can insert the row in a Flyway migration
instead; ship it in all three folders (`db/migration/mysql`, `postgresql`, `sqlite`).

Rights are read from the database on each check, so a new permission works at once.

## Step 2: protect the controller method

```java
import org.hashtagcms.common.web.AdminAction;

@HashtagAdminController
@RequestMapping("/report")
public class ReportController extends BaseController<Report, Long> {

    @AdminAction("export")
    @GetMapping("/export")
    public ResponseEntity<?> export() {
        // only users who may export in this module get here
    }
}
```

The admin permission interceptor reads the mark before the method runs and answers a refusal with a 403.
A subclass that overrides a marked method keeps the mark. A method without it is checked by the action its URL
implies: forms and posts need `edit`, `/destroy` needs `delete`, `/publish` needs `publish`, the rest `read`.

## Step 3: check inside code, when you need to

```java
if (can("export")) { ... }          // true or false, for this controller's module
if (can("edit", page)) { ... }      // for one record (contributor ownership, module policies)
authorize("export");                // throws AccessDeniedException, answered with a 403
```

Outside a `BaseController`, inject `PermissionService` and call `can(userId, "report", "export", record)`.

## Step 4: show or hide things in a template

The `cms` bean is Thymeleaf's answer to Blade's `@can`:

```html
<a th:if="${@cms.can('export')}" th:href="@{/admin/report/export}">Export</a>
<button th:if="${@cms.can('edit', row)}">Edit</button>
<a th:if="${@cms.can('read', null, 'page')}">Pages</a>   <!-- another module -->
```

It asks about the module the request is for (the interceptor leaves it on the request), or the module named in the
third argument. The listing's Download button already works this way.

Thymeleaf 3.1 does not allow bean references in `th:data-*` and some other attributes. There, ask in `th:with`
first and use the variable:

```html
<pagination-view th:with="canDownload=${@cms.can('download')}"
                 th:data-show-download="${canDownload ? 'true' : 'false'}"></pagination-view>
```

## Read-only grants

A module granted read-only lets the user look and nothing more. To let read-only users use one of your actions too:

```properties
htcms.admin.permissions.read-only-actions=read,download,export
```

## Your own rules for a module

Register a `ModulePolicy` bean. It decides that module's checks instead of the standard rules;
`check.standard()` gives the standard answer, to add to it. Admins pass before it is asked.

```java
@Component
class InvoicePolicy implements ModulePolicy {
    public String module() { return "invoice"; }

    public boolean allows(PolicyCheck check) {
        if ("delete".equals(check.action())) return false;   // invoices are never deleted
        return check.standard();
    }
}
```

## The built-in Download

Download (the listing's CSV export) needs the `download` permission; it used to need `read`. The seed gives
`download` to every role that has `read`, and the Flyway migration `V3__download_permission` does the same on an
installed site, so nobody loses it. To stop a role from downloading, untick `download` for it in Roles rights.
