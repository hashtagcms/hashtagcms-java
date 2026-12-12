# Licensing for add-on modules

HashtagCMS itself (core, api, admin, frontend) is Apache 2.0 and never asks for a
licence key. A normal install has no licence code running at all.

The licence check is there for **add-on modules** that need one, for example a future
Data API module. It stays asleep until such an add-on is on the classpath and asks.

## How it switches on

- `hashtagcms-common` holds the licence classes, but the library they use,
  `org.hashtagcms:license-client-jvm` (MIT), is an **optional** dependency. A normal
  install doesn't carry it.
- An add-on that needs a licence depends on `license-client-jvm`. With it on the
  classpath, `LicenseAutoConfiguration` registers a `LicenseEnforcer` bean.
- Even then nothing is read (key, public key, state file) and nothing is logged until
  the add-on calls the enforcer. There is no on/off setting: adding the add-on is the
  switch.

## The key

A licence is an RS256 JWT issued by the licence server (`htcms.license.host`, default
`https://hashtagcms.org`). It lists:

- `packages`: the add-on slugs it allows (`data-api`, `workflows`, ... or `*`),
- optional allowed domains,
- an expiry.

The JWT signature is checked **offline** against the public key bundled in
`hashtagcms-common` at `classpath:/license/public.key`. Never ship the private key.

Set the key in `config/application.properties` or as an env var:

```properties
htcms.license.key=eyJhbGciOiJSUzI1Ni...
# production: pin the domain the key allows (leave blank on localhost)
htcms.license.domain=www.example.com
```

```bash
export HTCMS_LICENSE_KEY="eyJhbGciOiJSUzI1Ni..."
```

## Trial

With **no key at all**, each add-on runs on a trial (`htcms.license.trial.days`,
default 14) counted from the first time that add-on starts. Each add-on has its own
trial, so one added later still gets its full trial. The start date is kept in
`~/.hashtagcms/license.state` (checksummed), so a restart doesn't reset it. A wrong or
expired key is an error, not a trial: remove the key to fall back to the trial.

## Settings (`htcms.license.*`)

| Key | Default | What it does |
| :--- | :--- | :--- |
| `key` | *(blank)* | The licence JWT. Env `HTCMS_LICENSE_KEY` |
| `domain` | *(blank)* | Domain the key must allow; blank = not checked |
| `public-key-location` | `classpath:/license/public.key` | Licence server RSA public key (PEM), `classpath:` or `file:` |
| `host` | `https://hashtagcms.org` | Licence server, for the online revocation check |
| `validate-path` | `/api/hashtagcms/public/license/validate` | Revocation endpoint |
| `online-check` | `true` | Run the online revocation check |
| `fail-open` | `true` | Server unreachable: a genuine, unexpired key keeps working |
| `http-timeout-seconds` | `4` | Timeout of the revocation check |
| `cache-ttl-hours` | `24` | How long a revocation answer is cached |
| `cache-dir` | `~/.hashtagcms` | Where the trial start and last good check are kept |
| `trial.enabled` | `true` | Allow a trial when no key is set |
| `trial.days` | `14` | Trial length per add-on |

## Using it in an add-on (Java)

Depend on the library (version from the HashtagCMS parent/BOM):

```xml
<dependency>
    <groupId>org.hashtagcms</groupId>
    <artifactId>license-client-jvm</artifactId>
</dependency>
```

**Stop the add-on at startup without a licence** (fail-closed):

```java
@Bean
AbstractModuleLicenseGuard dataApiLicenseGuard(LicenseEnforcer enforcer) {
    return new AbstractModuleLicenseGuard(enforcer) {
        protected String slug() { return "data-api"; }
    };
}
```

**Register a bean only when licensed:**

```java
@Bean
@ConditionalOnLicense("data-api")
DataApiController dataApiController() { ... }
```

**Check at runtime:** `licenseEnforcer.has("data-api")` (never throws) or
`licenseEnforcer.requireLicensed("data-api")` (throws `LicenseException`).

The enforcer gives the same answer whatever the CMS settings say, so an add-on can't be
unlocked by turning something off.

## Tests

`hashtagcms-testkit` has `FakeLicenseEnforcer` (allow or deny slugs), `TestLicenseGates`
and `TestLicenseKeys` (in-memory key pair and signed test JWTs). When the licence
library is on the test classpath, the testkit registers the fake enforcer, which allows
everything; turn that off with `htcms.license.testkit.enabled=false`.

## Troubleshooting

| Log / error | Meaning |
| :--- | :--- |
| `[license] 'x' running in TRIAL mode, N day(s) left` | No key set; trial active |
| `module 'x' is not licensed (reason: missing_license_key)` | No key and the trial is over or off |
| `reason: expired` / `invalid_signature` | Key expired, or not signed by the licence server |
| `reason: package_not_entitled` | The key doesn't list this add-on's slug |
| `reason: domain_not_allowed` | `htcms.license.domain` isn't in the key's allowed domains |
