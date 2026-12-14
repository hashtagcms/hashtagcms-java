# Admin Permissions and Adding Your Own

The admin panel ships with seven permissions: `read`, `edit`, `delete`, `approve`, `publish`, `download` and
`clear-cache`.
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

## Who can manage whom

One rule covers people and roles: **you can only manage people and roles ranked below you.** It lives in one class,
`org.hashtagcms.admin.service.StaffRules` (PHP: `HashtagCms\Core\Policies\StaffRules`, same rules).

| Rank | Who |
|---|---|
| 3 Super admin | role `super-admin` or `super-duper-admin` (or role id 1) |
| 2 Admin | role `admin` (or role id 2) |
| 1 Staff | any other role (editor, approver, contributor, ReadOnly, your own), or user type Staff |
| 0 Visitor | everyone else |

A role has the rank of its name in the same way: the super admin roles 3, `admin` 2, every other role 1.

| | Super admin | Admin | Staff with the Authors or Roles module |
|---|---|---|---|
| Create, edit, delete a person | anyone | staff and visitors, only on sites the admin manages | visitors only |
| Give roles | any role | staff roles only | none |
| Give sites | any site | only sites the admin manages | only sites they manage |
| Change module permissions | anyone else | staff on their sites | visitors only |
| Create, edit, delete a role | any, but see below | staff roles only | none |
| Their own name, e-mail, password | yes | yes | yes |
| Their own roles, sites, user type, module permissions | yes, but see below | no | no |
| Delete their own account | no | no | no |

So an admin can never become a super admin, or make someone else an admin: only a super admin gives the admin roles.
A super admin may change their own roles, sites, user type and module permissions. The last super admin cannot
remove their own super admin role or Staff type (make someone else a super admin first), so the panel never
locks everyone out. Nobody can delete their own account. The
super admin roles cannot be deleted or renamed, not even by a super admin.

A person who also works on a site you do not manage is out of your reach: ask a super admin. These rules only narrow
the usual checks: you still need the Authors or Roles module, and its edit or delete right, first.

## Step 1: add the permission

In **Admin > Permissions**, add a row with the name you will use in code, such as `export`, and tick it for the
roles that should have it in **Admin > Roles rights**. A module or package can insert the row in a Flyway migration
instead; ship it in all three folders (`db/hashtagcms/mysql`, `postgresql`, `sqlite`).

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

Download (the listing's CSV export) needs the `download` permission. The seed gives `download` to every role
that has `read`. To stop a role from downloading, untick `download` for it in Roles rights.

## Clearing the cache over the API

The private cache API (`{api prefix}/private/cache/v1/keys`, `clear-all`, `clear-key`, `clear-site-config`,
`clear-load-data`; default prefix `/api/hashtagcms`) needs an API bearer token. Two kinds of users get through:

- an admin (`admin`, `super-admin` or `super-duper-admin` role), as before;
- a Staff user whose role has the `clear-cache` permission. The seed gives `clear-cache` to no role, so tick it
  in Roles rights for a role that should clear the cache (for example a deploy or support account).

Everyone else gets `403`, and a call without a token (a session cookie included) gets `401`. The clear actions are
`POST` only. Same in the PHP edition.

## Records that can't be deleted

Some records hold HashtagCMS together, so the admin refuses to delete them and says why (same rules in the PHP and Java editions). This applies to the module's delete button and to Site Settings' "Remove selected".

| What | Why |
|------|-----|
| Site 1, user 1, language 1, platform 1 | The installer, the `cms` commands and the fallbacks use them. |
| A site's default language, platform, theme and category | The site can't render without them. Choose another default for the site first. |
| A theme that a category still uses | Give those categories another theme first. |
| A hook that a module placement or a theme's skeleton still uses | Remove it from those first. |
| The core admin modules (Dashboard, Sites, CMS Modules, Authors, Roles, Roles Rights) and the menus that hold them | Without them you could lock yourself out of the admin. |
| The site property `site_installed` | It keeps the installer closed. |

The "keep at least N records" rule (`minResults(n)`) still applies on top of this. Editing these records is not affected.
