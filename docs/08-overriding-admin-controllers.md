# Overriding a Shipped Admin Controller

Every admin controller HashtagCMS ships (Country, Site, Category, Page, …) can be
**replaced entirely** by your own version from a consuming application — without
forking or editing any library module. This is the Laravel-style "publish &
override" pattern.

This page explains the mechanism, the **one rule** that makes it work, and the
common pitfalls. The example consumer app demonstrates it with
[`CustomCountryController`](../examples/consumer-app/src/main/java/com/example/consumer/controller/CustomCountryController.java).

---

## How it works

Each shipped controller is **not** component-scanned. Instead it is excluded from
the scan and supplied as an *overridable default bean* in
[`AdminAutoConfiguration`](../hashtagcms-admin/src/main/java/org/hashtagcms/admin/config/AdminAutoConfiguration.java):

```java
@Bean(name = "countryController")
@ConditionalOnMissingBean(name = "countryController")   // ← the override hook
public CountryController countryController(CountryWrapper wrapper) {
    return new CountryController(wrapper);
}
```

The `@ConditionalOnMissingBean(name = "countryController")` is the seam. Auto-configuration
is processed **after** your application's own beans, so:

1. Your app's `@SpringBootApplication` component-scans **your** packages and registers
   a bean named `countryController`.
2. When `AdminAutoConfiguration` is evaluated, a bean with that name already exists →
   the shipped `@Bean` **backs off** and is never created.
3. Your controller becomes the sole `countryController`, mapped at `/admin/country`,
   fully replacing the shipped one.

Because it is a *back-off* (only one bean ever exists), this needs **no**
`spring.main.allow-bean-definition-overriding` — there is nothing to override, the
shipped bean simply isn't registered.

---

## The one rule: the bean name must be the override key

The override triggers **only** when your bean's name equals the key in
`@ConditionalOnMissingBean(name = "…")` — i.e. `countryController` for the country
module. Spring derives the bean name for a `@HashtagAdminController` class like this:

| Your class + annotation | Bean name | Overrides `countryController`? |
|---|---|---|
| `class CountryController` + `@HashtagAdminController` *(no value)* | `countryController` *(default = decapitalized class name)* | ✅ yes — the explicit value isn't even needed |
| `class CountryController` + `@HashtagAdminController("countryController")` | `countryController` | ✅ yes |
| `class CustomCountryController` + `@HashtagAdminController("countryController")` | `countryController` | ✅ yes |
| `class CustomCountryController` + `@HashtagAdminController` *(no value)* | `customCountryController` | ❌ **no** — name mismatch → shipped bean also registers → two controllers map `/country` → ambiguous-mapping error at startup |

**Takeaways:**
- Name your class after the module (`CountryController`) and the default bean name
  already matches — no annotation value required.
- Use any other class name and you **must** pass the explicit
  `@HashtagAdminController("countryController")`.
- The overridable keys are exactly the `@Bean(name = "…")` methods in
  `AdminAutoConfiguration` (`countryController`, `siteController`, `categoryController`,
  `pageController`, `zoneController`, …).

---

## Writing the override

```java
package com.example.consumer.controller;

import org.hashtagcms.admin.cmsmodel.CountryWrapper;
import org.hashtagcms.admin.controller.BaseController;
import org.hashtagcms.common.web.HashtagAdminController;
import org.hashtagcms.core.model.Country;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.Map;

@HashtagAdminController("countryController")   // bean name = the override key
@RequestMapping("/country")
public class CustomCountryController extends BaseController<Country, Long> {

    public CustomCountryController(CountryWrapper countryWrapper) {
        super(countryWrapper);
    }

    @Override
    protected void configure() {
        dataFields("id", "iso_code", "lang.name", "zone.name");
        dataWith("lang", "zone");
        actionFields("edit");          // e.g. drop "delete" from the shipped listing
    }

    // add your own endpoints
    @GetMapping("/custom-action")
    @ResponseBody
    public Map<String, Object> customAction() {
        return Map.of("status", "success", "custom", true);
    }
}
```

Once your build sees this class, `/admin/country` is served by it. You can change the
listing (`configure()`), the validation/persistence (`/save`), add endpoints, or wrap
any inherited behaviour — all while reusing `BaseController` and the shipped
`CountryWrapper`.

### Requirements checklist
- **Extend `BaseController<Entity, Id>`** — not the shipped controller (you never import it).
- **Carry `@HashtagAdminController`** — it is `@Controller` **plus** the marker that maps
  the class under `htcms.admin.prefix` (`/admin`) regardless of your package. A plain
  `@Controller` would map at the wrong path.
- **Bean name = the override key** (see the table above).
- Live in a package covered by your app's component scan.

---

## Common pitfalls

| Symptom | Cause | Fix |
|---|---|---|
| Startup fails: *ambiguous mapping* / two handlers for `/country` | Bean name ≠ `countryController`, so both your bean and the shipped one register | Match the class name to the module, or add `@HashtagAdminController("countryController")` |
| Override ignored, shipped controller still runs | Class not component-scanned (outside your `@SpringBootApplication` base package) | Move it under a scanned package |
| Your controller maps at `/country` not `/admin/country` | Used `@Controller` instead of `@HashtagAdminController` | Use `@HashtagAdminController` (applies the admin prefix) |
| Needed `allow-bean-definition-overriding=true` | Misdiagnosis — you don't. If you needed it, your bean name was wrong and both beans registered | Fix the bean name; remove the flag |

---

## How this is verified

[`ConsumerAppIntegrationTest`](../examples/consumer-app/src/test/java/com/example/consumer/ConsumerAppIntegrationTest.java)
boots the full consumer context and asserts the override actually took over **and** the
shipped bean backed off:

```java
Object countryController = applicationContext.getBean("countryController");
assertInstanceOf(CustomCountryController.class, countryController);
assertFalse(countryController instanceof org.hashtagcms.admin.controller.CountryController);
assertEquals(0, applicationContext
        .getBeanNamesForType(org.hashtagcms.admin.controller.CountryController.class).length,
        "shipped CountryController @Bean must back off");
```

The zero-beans-of-the-shipped-type assertion is the real guarantee: the consumer's
controller *replaces* the shipped one rather than being registered alongside it.

---

## See also
- [Extending HashtagCMS](07-extending-hashtagcms.md) — all four extension seams (new module, override, Eloquent, provider swap).
- [Creating an Admin Module](06-creating-admin-modules.md) — building a controller from scratch.
