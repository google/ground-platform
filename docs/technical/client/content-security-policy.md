<!--
  Copyright 2026 The Collect One Authors.

  Licensed under the Apache License, Version 2.0 (the "License");
  you may not use this file except in compliance with the License.
  You may obtain a copy of the License at

      https://www.apache.org/licenses/LICENSE-2.0

  Unless required by applicable law or agreed to in writing, software
  distributed under the License is distributed on an "AS IS" BASIS,
  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
  See the License for the specific language governing permissions and
  limitations under the License.
-->

# Content Security Policy of the Web Apps

The web console (`webApp`), the mobile app for the web (`mobileWebApp`), and the
form that Google Earth shows in a placemark's balloon (`balloonFormApp`, served
by the web console's site under `/balloon/`) are served with a
Content-Security-Policy. It comes in two tiers:

-   An **enforced** policy (`Content-Security-Policy`), for what could be
    verified by running the apps: which scripts run, and who may frame the
    pages.
-   A **report-only** policy (`Content-Security-Policy-Report-Only`), for what
    depends on hosts that can't all be listed or exercised yet: where the pages
    connect to, and what they frame. The browser blocks nothing under it; it
    logs each violation to the console. There is no reporting endpoint.

WebKit also logs once per page that a report-only policy without a reporting
endpoint "will have no effect"; it still logs the violations.

Both are response headers in the apps' Firebase Hosting configs,
[`webApp/firebase.json`](../../../webApp/firebase.json) and
[`mobileWebApp/firebase.json`](../../../mobileWebApp/firebase.json). They hold
nothing that differs between deployments. The dev server
(`wasmJsBrowserDevelopmentRun`) sends neither, so a host other than Firebase
Hosting has to send the same headers.

## What Is Served Where

| Path | Enforced | Report-only |
| :--- | :--- | :--- |
| Every path of both sites, except the overrides below | App policy | App policy |
| `/debug`, `/debug/**` (web console site) | Server debug pages policy | App policy |
| `/balloon/**` (web console site) | Balloon form policy | Balloon form policy |
| `/balloon-auth.html` (web console site) | Its own header, plus the `<meta>` policy in the page | App policy |

The app policy is on every path, not only on pages, because hosting serves
`index.html` for any path that has no file. It is the first entry of
`hosting.headers`, and the entries for `/debug`, `/debug/**`, `/balloon/**`, and
`/balloon-auth.html` come after it: when several entries set the same header for
a path, Firebase Hosting sends the value of the last one. Keep that order. After
a deployment, check it with
`curl -sI https://<site>/balloon/balloon-form.html | grep -i content-security`,
which must not show `frame-ancestors`.

A page with both a header policy and a `<meta>` policy (`balloon-auth.html`)
must satisfy both: each one can only restrict further.

### App Policy (Web Console and Mobile App)

Enforced:

| Directive | Value | Why |
| :--- | :--- | :--- |
| `script-src` | `'self' 'wasm-unsafe-eval' https://api.mapbox.com https://www.gstatic.com https://apis.google.com` | The app's own scripts and its WebAssembly modules; Mapbox GL JS; the Firebase SDK (`firebase-auth-bridge.js` imports it from `www.gstatic.com`), which loads Google's sign-in helper from `apis.google.com`. No inline scripts and no `eval`. |
| `worker-src` | `'self' blob:` | The local database's worker (mobile app); Mapbox GL JS starts its workers from `blob:` URLs. |
| `object-src` | `'none'` | No plugins. |
| `base-uri` | `'self'` | The web console's `<base href="/">`. |
| `form-action` | `'self'` | The apps submit no forms. |
| `frame-ancestors` | `'none'` | No other page may frame the apps. |

Report-only:

| Directive | Value | Why |
| :--- | :--- | :--- |
| `connect-src` | `'self' data: blob:` and the hosts below | Everything the apps fetch: the server, map tiles, thumbnails, avatars, media. |
| `img-src` | `'self' data: blob:` | Compose draws images it fetched itself; `<img>` elements only show map icons (`data:`), fetched map tiles and picked files (`blob:`). |
| `style-src` | `'self' 'unsafe-inline' https://api.mapbox.com` | The pages' `<style>` blocks, the style element of the resize cursor, and the Mapbox GL JS stylesheet. |
| `font-src` | `'self' data:` | Compose fetches the bundled fonts itself. |
| `media-src` | `'self' blob:` | The `<video>` element that shows the live camera preview while a photo is taken. |
| `manifest-src` | `'self'` | The mobile app's web manifest. |
| `frame-src` | `'self' https://*.firebaseapp.com https://*.web.app` | The hidden frame Firebase Authentication loads from the project's auth domain. |

Hosts in `connect-src`:

| Host | Used for | Defined in |
| :--- | :--- | :--- |
| `https://*.run.app` | The Collect One server on Cloud Run (see below) | `USER_DATA_SERVICE_URL` |
| `https://identitytoolkit.googleapis.com`, `https://securetoken.googleapis.com` | Firebase Authentication | The Firebase SDK |
| `https://*.googleusercontent.com` | The signed-in user's avatar | `firebase-auth-bridge.js` |
| `https://storage.googleapis.com` | Media uploads and downloads through signed URLs | `server/src/main/kotlin/org/openforis/collectone/server/media/GcsMediaStore.kt` |
| `https://fonts.gstatic.com` | Fonts Compose downloads for scripts and symbols the bundled fonts lack | Compose Multiplatform |
| `https://api.mapbox.com`, `https://*.tiles.mapbox.com`, `https://events.mapbox.com` | Mapbox styles, tiles, fonts, offline area names, survey thumbnails, and Mapbox GL JS's usage events | `shared/map`, `shared/app/data/.../places` |
| `https://earthengine.googleapis.com` | Earth Engine imagery tiles | `server/src/main/kotlin/org/openforis/collectone/server/geo/EarthEngineTileClient.kt` |
| `https://tile.openstreetmap.org`, `https://tile.opentopomap.org`, `https://server.arcgisonline.com` | The imagery sources of the sample organizations | `server/src/main/resources/seed/user_data_seed.json` |

### Balloon Form Policy (`/balloon/**`)

Enforced: `script-src 'self' 'wasm-unsafe-eval'; object-src 'none'; base-uri
'none'; form-action 'none'`.

There is no `frame-ancestors`, on purpose: Google Earth shows the form in a
frame inside the balloon's own sandboxed frame, and exported KML files can be
opened in any Earth client, so the framing pages can't be listed. The form
keeps nothing in the browser and identifies the viewer only by what the KML
file or the sign-in handoff gives it.

In a sandboxed frame the page has an opaque origin (`null`). In `script-src`,
`'self'` still matches the site the page was loaded from (checked in Chromium,
Firefox and WebKit), so the page's scripts run there. In `connect-src` it does
not in WebKit: the report-only policy logs the page's own fonts and WebAssembly
modules there. An enforced `connect-src` for this page therefore has to name the
site's origin instead of `'self'`.

Report-only: `connect-src 'self' data: blob: https://*.run.app
https://fonts.gstatic.com; img-src 'self' data: blob:; style-src 'self'
'unsafe-inline'; font-src 'self' data:; media-src 'none'; frame-src 'none';
worker-src 'none'`.

### Sign-In Page for Google Earth (`/balloon-auth.html`)

Unchanged: `webApp/firebase.json` sends `Content-Security-Policy:
frame-ancestors 'none'; base-uri 'none'; object-src 'none'` alongside
`X-Frame-Options: DENY`, and `webApp/src/wasmJsMain/resources/balloon-auth.html`
adds `<meta http-equiv="Content-Security-Policy" content="connect-src 'self'
@BACKEND_ORIGIN@ https://identitytoolkit.googleapis.com
https://securetoken.googleapis.com; base-uri 'none'; object-src 'none'" />`. The
build writes the backend's origin, from `USER_DATA_SERVICE_URL`, in place of
`@BACKEND_ORIGIN@` (`WasmAppConventionPlugin`). This is the mechanism for any
policy value that differs between deployments: a header in `firebase.json` is
the same for every deployment, a `<meta>` policy is written by the build.
`/balloon-auth.html` uses an inline `<script>` block, which runs only because
its response header omits `script-src`; by contrast, `/balloon/balloon-auth.html`
(`balloonFormApp/src/wasmJsMain/resources/balloon-auth.html`) is served under
`/balloon/**` and loads an external `balloon-auth-redirect.js` script to comply
with the strict Balloon form policy.

## The Server's Debug Pages

A deployment may route `/debug` and `/debug/**` on the web console's site to the
server (the staging deploy does). Those pages are the server's own, use inline
scripts, and load the Firebase SDK, so `webApp/firebase.json` overrides the
enforced `Content-Security-Policy` on both paths to:

```text
script-src 'self' 'unsafe-inline' https://www.gstatic.com https://apis.google.com; object-src 'none'; base-uri 'self'; frame-ancestors 'none'
```

They still can't be framed, and the App `Content-Security-Policy-Report-Only`
header from `**` still applies. Directives not needed by the server's debug
pages—`worker-src`, `form-action`, `'wasm-unsafe-eval'`, and
`https://api.mapbox.com`—are omitted from this header.

## Why `connect-src` and `frame-src` Are Report-Only

-   **Imagery hosts are open-ended.** Organizations add imagery sources with any
    XYZ tile URL (`XyzTileSource.url_template`), and Mapbox GL JS loads raster
    tiles with `fetch()`, which `connect-src` governs (not `img-src`). An
    enforced list of hosts would break every imagery source that isn't on it.
-   **The server's origin differs between deployments**, and a report-only
    policy can't be a `<meta>` policy, so the build can't write it in. The
    header names `https://*.run.app` instead, since the server is deployed to
    Cloud Run. That is far too wide to enforce (anyone can deploy there) and
    doesn't cover a server on a custom domain, whose calls then show up as
    violations.
-   **The auth domain differs between deployments** too
    (`<project>.firebaseapp.com` by default), hence the wildcards in
    `frame-src`.
-   **Not everything could be exercised.** The integration tests sign in
    without Firebase and without a Mapbox token, so real sign-in, Mapbox's
    hosted styles and tiles, third-party imagery, and media in Cloud Storage
    are covered by reading the code, not by running it.

To enforce them:

1.  Decide how to handle imagery hosts: fetch tiles through the server, or keep
    a list of allowed hosts per deployment that organizations choose from.
2.  Move `connect-src` and `frame-src` into a `<meta>` policy in the pages'
    `index.html`, with the server's origin (`@BACKEND_ORIGIN@`) and the auth
    domain (from `FIREBASE_WEB_CONFIG`) written by the build, like
    `balloon-auth.html`. The integration tests point the bundles at their own
    server, so [`serve-apps.mjs`](../../../e2eTests/harness/serve-apps.mjs)
    then has to write that origin too.
3.  Before that, use a real deployment with the browser console open (sign in
    and out with Google, switch basemaps, turn on each imagery source,
    attach and view media, export a PDF, open a balloon form in
    Google Earth) and add what the report-only policy logs.

`style-src` stays report-only because it needs `'unsafe-inline'` for now, which
adds little when enforced; `img-src`, `font-src`, `media-src` and
`manifest-src` saw no violations in the tests and can move to the enforced
header once a deployment confirms it.

## Changing the Policy

-   **A new host**: add it to the directive in the `firebase.json` of each app
    that uses it (`connect-src` for anything fetched, including map tiles;
    `script-src` only for a script the page itself loads), and add a row above.
    A deployment whose server isn't on Cloud Run adds its origin to
    `connect-src` in its own copy of `firebase.json`.
-   **A new script**: put it in a file next to the page (or in a shared
    `wasmJsMain/resources` directory the build copies) and load it with
    `<script src>`. On App policy and Balloon form policy pages, inline
    `<script>` blocks, `on…` attributes, and `eval` don't run (`/balloon-auth.html`
    and `/debug` / `/debug/**` are the only explicit exceptions).
-   **Checking a change**: the integration tests
    ([`e2eTests/`](../../../e2eTests/README.md)) serve the apps with the headers
    of `firebase.json`. A test fails when the enforced policy blocked
    something, and its report lists what the report-only policy logged
    (attachment `csp-report-only-violations`).
