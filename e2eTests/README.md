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

# Golden-Screenshot Integration Tests

End-to-end tests that drive the real web console (`webApp`) and mobile app (`mobileWebApp`) in
headless Chromium against a local server (`server/`), and compare each
screen with a checked-in golden image.

## Running the tests

You need Node.js 22 or later and what the Gradle build needs (a JDK and the Android SDK; see the
apps' READMEs). From this directory:

```bash
npm ci              # Once, and after package-lock.json changes
npm run setup       # Once per Playwright version: downloads Chromium's headless shell
npm test            # Builds the apps and the service, then runs the tests
npm run report      # Opens the HTML report, with diffs for any failed screenshots
```

`npm test` runs the Gradle build first (`:server:installDist` for the service, `wasmJsBrowserDistribution`
for both apps), which can take several minutes even when little changed. Run `npx playwright test`
instead to reuse the last builds.

CI runs the same `npm test` in the `e2e` job of
[`.github/workflows/goldens.yml`](../.github/workflows/goldens.yml) and uploads the report when it
fails. It runs on pushes to `c1` or `wip/baobab` and on pull requests that are ready for review, but not on
drafts: add the `run-goldens` label to run it on a draft (on that push and every later one), or
start the workflow from the Actions tab to run it on any branch.

## Running tests manually

Build once with `npm run build`, then pick what to run and how to watch it:

```bash
npx playwright test --project=webConsole        # One app: webConsole or mobileApp
npx playwright test tests/mobileApp.spec.ts     # One file
npx playwright test -g "sign-in page"           # Tests whose title matches
npx playwright test --headed                    # Shows the browser while the tests run
npx playwright test --ui                        # Interactive runner: pick tests, watch, time-travel
npx playwright test --debug -g "sign-in page"   # Steps through one test in the Playwright Inspector
```

Each run starts its own Spanner emulator, Collect One server, and bundle server, and stops them when
it ends.

To try the apps by hand with the exact setup the tests use, start the servers yourself, from this
directory, in three terminals:

```bash
# Terminal 1: the Spanner emulator that stores the service's data
SPANNER_EMULATOR_GRPC_PORT=18110 SPANNER_EMULATOR_REST_PORT=18120 bash ../server/scripts/spanner-emulator.sh

# Terminal 2: the Collect One server, which loads its sample data into the emulator
PORT=18180 SPANNER_EMULATOR_HOST=localhost:18110 AUTH_MODE=dev \
  ../server/build/install/c1-server/bin/c1-server

# Terminal 3: the web console and the mobile app bundles
node harness/serve-apps.mjs
```

The emulator script needs Bash, and Docker on platforms other than Linux x86_64.

Then open the web console at <http://127.0.0.1:18192/> and the mobile app at
<http://127.0.0.1:18193/?chrome=0> (leave out `?chrome=0` to see it in the workbench's simulated
device). Stop the servers before running the tests, which need the same ports. Set
`E2E_SERVER_PORT`, `E2E_WEB_CONSOLE_PORT`, `E2E_MOBILE_APP_PORT`,
`E2E_SPANNER_EMULATOR_PORT`, or `E2E_SPANNER_EMULATOR_REST_PORT` to use other ports (and the
matching variables above when starting the servers yourself).

## Updating goldens

When a change alters what a screen looks like on purpose, regenerate its goldens and review the
images before you commit them:

```bash
npm run test:update                       # All goldens
npx playwright test --update-snapshots -g "signs in"   # Tests whose title matches
```

Goldens are in [`goldens/`](goldens/), one directory per test file.

## How it works

- **Real builds.** The tests run the production bundles that `wasmJsBrowserDistribution` builds for
  deployment. [`harness/serve-apps.mjs`](harness/serve-apps.mjs) serves them and supplies the two
  generated config scripts: one points the apps at the test's server, and the other
  turns Firebase and the development sign-in dialog off, so signing in uses the service's
  development user.
- **Hosting headers.** The bundle server sends the response headers of each app's Firebase Hosting
  config (`firebase.json`), so the apps run under the Content-Security-Policy of a deployment
  ([`harness/hosting-headers.mjs`](harness/hosting-headers.mjs)). A test fails when the enforced
  policy blocked something; what only the report-only policy logged is attached to the test in
  the report as `csp-report-only-violations`
  ([`tests/cspViolations.ts`](tests/cspViolations.ts)).
- **Real service.** Playwright starts a Spanner emulator and the server binary
  (`AUTH_MODE=dev`) on their own ports, so the tests can run alongside the launchpad. The service
  loads its bundled sample data into the emulator. Before each test,
  [`tests/fixtures.ts`](tests/fixtures.ts) calls `POST /debug/reset` to restore the database to
  that initial state.
- **Same pixels everywhere.** Compose draws text with the fonts bundled in the app (Skia compiled
  to Wasm), and Chromium renders WebGL with its bundled software renderer (SwiftShader), so the
  goldens don't depend on the machine's fonts or GPU. The tests block every request that isn't to
  the local apps or service; without the Mapbox GL JS script, maps fall back to Compose's own
  renderer.
- **Finding controls.** Compose draws the UI into a canvas and mirrors it into a hidden
  accessibility tree. Composite cards and controls define explicit roles, labels
  (`contentDescription`), merged descendants (`mergeDescendants = true`), and deterministic
  traversal indices (`isTraversalGroup` / `traversalIndex`) so tests can find controls by role and
  name (`getByRole`) and click where they are drawn ([`tap`](tests/fixtures.ts)).
- **Waiting for the app.** [`expectScreen`](tests/fixtures.ts) waits until the app has stopped
  calling the server, then retries the screenshot comparison until it matches or times
  out.
- **Offline behavior.** [`tests/mobileAppOffline.spec.ts`](tests/mobileAppOffline.spec.ts) checks
  the mobile app without goldens: it takes the browser offline (`context.setOffline`) or makes the
  local server unreachable (`page.route`), and checks that unsent edits upload within seconds of
  the connection returning and that a reload without the server goes straight back into the app.
  The mobile project runs every `mobileApp*.spec.ts` file.

## Adding a test

Add a `*.spec.ts` file under [`tests/`](tests/) and a matching project in
[`playwright.config.ts`](playwright.config.ts) if it needs a new app or viewport. Import `test`,
`tap`, and `expectScreen` from [`tests/fixtures.ts`](tests/fixtures.ts), run
`npx playwright test --update-snapshots` to create its goldens, and check the new images.
