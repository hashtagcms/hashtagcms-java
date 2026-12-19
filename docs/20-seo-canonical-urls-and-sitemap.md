# SEO: Canonical URLs, hreflang and the Sitemap

Every page has **one address**. The site's default language and platform are left out of the URL, so `/example` is the
page and `/en/web/example` is the same page under another name. Same rules and output as the PHP edition
(PHP docs/49).

## The URL rule

| Page | Address |
| :--- | :--- |
| Default language and platform | `/example` (no prefix) |
| Another language | `/hi/web/example` (language **and** platform) |
| Another platform | `/en/android/example` (language **and** platform) |
| The site's default category | `/` (and `/hi/web` in another language) |
| A page of a listing | `?page=2` and up; page 1 has no `?page` |

A prefix is also kept when the page's own first segment is a language or platform code. Only languages linked to the
site count as language segments. One class builds every address, in pages, links, load-data and the sitemap:
[`CanonicalUrl`](../hashtagcms-support/src/main/java/org/hashtagcms/support/web/CanonicalUrl.java).

The base is the site prop **`canonical_base`** when set (for a frontend or CDN on another host); otherwise the
request's own scheme, host and context path when the host is the site's Domain (port and a leading `www.` don't count);
otherwise the request's scheme plus the site's Domain.

## The 301 redirect

`/en/web/example`, `/web/example`, `/en/example` and `/example/` answer **301** to `/example`; `/hi/example` to
`/hi/web/example`. Only the prefix and a trailing slash change; the query string is kept. GET and HEAD frontend
requests only, and never for a request that chose its language or platform with `x-lang` / `x-platform` or
`?lang=` / `?platform=`. Off with `htcms.seo.redirect-default-prefix=false`.

## What the page prints

```html
<meta name="generator" content="HashtagCMS (https://www.hashtagcms.org/)">
<link rel="canonical" href="https://www.example.com/example">
<link rel="alternate" hreflang="en" href="https://www.example.com/example">
<link rel="alternate" hreflang="hi" href="https://www.example.com/hi/web/example">
<link rel="alternate" hreflang="x-default" href="https://www.example.com/example">
```

hreflang links appear only when the site has more than one language (off with `htcms.seo.hreflang=false`). A
**Meta Canonical** set on a category or page in the admin wins, and the page then has no hreflang links. In templates,
`h.path(...)` and `h.languageUrl(...)` build links by the same rule.

## The load-data API

`sites/v1/load-data` returns the same as `meta.canonicalUrl` and `meta.alternates` (`[{lang, href}]`), so a headless
frontend can print the tags itself.

## The sitemap

`/sitemap.xml` lists the site's canonical URLs: one `<url>` per page and language, with `<lastmod>` and, with more
than one language, the `xhtml:link` hreflang alternates.

Listed: every published category linked to the site, on each platform it is linked to, and every published page or
blog post under one of them (`/blog/my-post`). Left out: anything that needs a login, is deleted, unpublished or outside
its Publish at / Expire at window; anything hidden from listings (**Exclude in listing**, such as login and register); a
category whose URL pattern needs a value (`{link_rewrite}` without `?`); and, in one language, a category or page with
no text in that language or whose **Meta Robots** contains `noindex`. At most 50,000 URLs (one sitemap file).

The data is kept for `htcms.seo.sitemap-cache-ttl` (default `60m`); any save in the admin clears it. Off with
`htcms.seo.sitemap=false`, or with every other route around the pages by `htcms.frontend.public-routes.enabled=false`
(then the controller is not made at all, and an app can serve its own `/sitemap.xml`). Add it to your `robots.txt`:
`Sitemap: https://www.example.com/sitemap.xml`.

### `api` mode

`GET /api/hashtagcms/public/sites/v1/sitemap?site=<context>` answers the list as data (the site's Domain,
`canonicalBase`, default language, platform and category, its languages and platforms, and
`urls: [{platform, path, langs, lastmod}]`; 400 without `site`, 404 for an unknown one). A frontend in `api` mode
builds its `/sitemap.xml` from it with addresses on its own host, and keeps a copy for
`htcms.frontend.data.config-cache-ttl`. It works against the PHP API too, which has the same endpoint.

## Settings

| Property | Default | What it does |
| :--- | :--- | :--- |
| `htcms.seo.redirect-default-prefix` | `true` | 301 other spellings to the canonical address. |
| `htcms.seo.hreflang` | `true` | hreflang links in pages, load-data and the sitemap. |
| `htcms.seo.sitemap` | `true` | Serve `/sitemap.xml` (not served at all with `htcms.frontend.public-routes.enabled=false`). |
| `htcms.seo.sitemap-cache-ttl` | `60m` | How long the API keeps the sitemap data. |
| *(site prop)* `canonical_base` | *(none)* | Fixed base of every canonical URL. |
