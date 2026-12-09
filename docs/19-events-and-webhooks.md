# Events and Webhooks

Every time someone saves data in the admin, HashtagCMS fires one event, `CmsDataChanged`. Your own code can listen
to it, and HashtagCMS can also POST it to other systems as a webhook. Use it to clear a CDN, update a search index,
send a Slack message, or sync another system, without changing HashtagCMS code.

The PHP edition fires the same event with the same fields and the same webhook body.

## When it fires

| Action | When |
|---|---|
| `created` | a record is added in the admin |
| `updated` | a record is saved again |
| `deleted` | a record is deleted |
| `published` / `unpublished` | the publish switch is turned on or off |
| `sorted` | rows are reordered (modules, categories, festivals, gallery) |

It fires **after the database transaction commits**, so a listener never sees data that was rolled back. A listener
that throws is logged and does not break the admin save.

## The event

`org.hashtagcms.core.event.CmsDataChanged` (a record):

| Field | Example | Meaning |
|---|---|---|
| `action` | `updated` | one of the actions above (`CmsDataChanged.CREATED` etc.) |
| `resource` | `city` | the admin module (controller name) |
| `id` | `42` | the record's id (null for `sorted`) |
| `data` | `{name: "Pune", ...}` | the record as saved; language fields under `lang` |
| `before` | `{name: "Poona"}` | for `updated`: only the fields that changed, with their old values; for `deleted`: the whole record |
| `user` | `{id: 1, name: "Admin"}` | who did it |
| `siteId` | `1` | the record's site, when it has one |
| `source` | `admin` | where the change came from |
| `occurredAt` | `2026-12-09T10:15:00Z` | when |

Passwords, tokens, secrets, fields starting with `_` and the module's hidden fields are never included.

## Listening in your own code

```java
@Component
public class CityChanges {

    @EventListener
    public void onChange(CmsDataChanged event) {
        if (event.is("city", CmsDataChanged.CREATED, CmsDataChanged.UPDATED)) {
            // event.data().get("name"), event.before(), event.user() ...
        }
    }
}
```

`is(resource, actions...)` matches the resource and, when you give actions, one of them. Use `@Async` or a job if
the work is slow, because a plain listener runs in the request thread.

## Webhooks

Add one or more webhooks in `config/application.properties`. `resources` and `actions` are comma lists; leave them
out to receive everything.

```properties
htcms.events.webhooks[0].url=https://example.com/hooks/cms
htcms.events.webhooks[0].secret=change-me
htcms.events.webhooks[0].resources=category,page
htcms.events.webhooks[0].actions=created,updated,deleted
htcms.events.webhook-timeout-seconds=5
```

Each matching change is sent as a background job (`webhook`), so a slow receiver never slows the admin. The request is a
`POST` with this JSON body (`toPayload()`):

```json
{
  "event": "cms.data.changed",
  "action": "updated",
  "resource": "city",
  "id": 42,
  "data": { "name": "Pune" },
  "before": { "name": "Poona" },
  "user": { "id": 1, "name": "Admin" },
  "site_id": 1,
  "source": "admin",
  "occurred_at": "2026-12-09T10:15:00Z",
  "delivery_id": "6f1c..."
}
```

Headers: `X-HashtagCMS-Event: cms.data.changed`, `X-HashtagCMS-Delivery: <delivery_id>` and, when a secret is set,
`X-HashtagCMS-Signature: sha256=<hex HMAC-SHA256 of the raw body with the secret>`.

### Checking the signature

```js
const expected = 'sha256=' + crypto.createHmac('sha256', secret).update(rawBody).digest('hex');
const ok = crypto.timingSafeEqual(Buffer.from(expected), Buffer.from(req.headers['x-hashtagcms-signature']));
```

Use `delivery_id` to ignore a delivery you have already handled.

### Retries and safety

- A `2xx` answer is success. `408`, `429` and `5xx` (or no answer) are retried, using the job settings
  `htcms.jobs.tries` (default 3) and `htcms.jobs.retry-delay-seconds` × attempt. Any other `4xx` is not retried.
- The URL goes through the same guard as service modules: cloud metadata and link-local addresses are always
  blocked, and `htcms.security.service-urls.*` applies.
