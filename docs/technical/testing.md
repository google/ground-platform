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

# Testing Guide

How to run, write, and maintain the tests of Collect One: the kinds of tests the
repository has, the commands that run them, the guardrail tests that enforce the
architecture, the coverage gate, and what continuous integration runs.

Collect One is a single root Gradle build: run every `./gradlew` command below
from the repository root. For formatting, license, and static analysis checks,
see [`CONTRIBUTING.md`](../../CONTRIBUTING.md#checks-to-run-before-submitting).

## Quick Reference

| Task | Command |
| :--- | :--- |
| Run the JVM unit, Compose UI, architecture, and guardrail tests of every module | `./gradlew jvmTest` |
| Run the JVM tests of one module | `./gradlew :shared:core:jvmTest` |
| Run one test class | `./gradlew :shared:web:jvmTest --tests org.openforis.collectone.web.ThemeScreenshotTest` |
| Run the server's unit and end-to-end tests (in-memory store) | `./gradlew :server:test` |
| Run the server's Spanner emulator tests | `./gradlew -Pcollectone.serverOnly=true :server:spannerTest` |
| Run the server's load test | `./gradlew :server:loadTest` |
| Run the Compose Desktop light and dark golden tests | `./gradlew :shared:web:jvmTest --tests "*ThemeScreenshotTest" :shared:mobile:jvmTest --tests "*ThemeScreenshotTest"` |
| Run the Playwright golden-screenshot suite | `cd e2eTests && npm ci && npm run setup && npm test` |
| Write the merged coverage report | `./gradlew :koverHtmlReportJvmTests` |
| Print the measured merged line coverage | `./gradlew :koverLogJvmTests` |
| Check the merged coverage minimum | `./gradlew :koverVerifyJvmTests` |
| Check one module's coverage minimum | `./gradlew :shared:core:koverVerifyJvmTests` |

## Kinds of Tests

| Kind | Where | Runs with |
| :--- | :--- | :--- |
| Unit and Compose UI tests of the shared and workbench Kotlin Multiplatform modules | `src/commonTest` and `src/jvmTest` of each module under [`shared/`](../../shared/), plus `:balloonFormApp` and `:mobileWebApp:workbench` | `./gradlew jvmTest` |
| Architecture and guardrail tests | `src/jvmTest` of `:shared:app`, `:shared:web`, `:shared:mobile`, `:shared:ui`, and `:mobileWebApp:workbench`, plus [`server/src/test`](../../server/src/test/) (`EnvAccessGuardrailTest`) | `./gradlew jvmTest` (`./gradlew :server:test` for server guardrails) |
| Compose Desktop golden-screenshot tests | `ThemeScreenshotTest` in `:shared:web` and `:shared:mobile` | `./gradlew jvmTest` |
| Server unit and end-to-end tests | [`server/src/test`](../../server/src/test/) | `./gradlew :server:test` |
| Server tests that need Spanner | [`server/src/test`](../../server/src/test/) (tagged `spanner`) | `./gradlew :server:spannerTest` |
| Server load test | `LocalLoadTest` (tagged `load`) | `./gradlew :server:loadTest` |
| Android unit tests | [`androidApp/`](../../androidApp/) | `./gradlew :androidApp:testDebugUnitTest` |
| Playwright golden-screenshot integration tests | [`e2eTests/`](../../e2eTests/) | `npm test` in `e2eTests/` |
| Dev Launchpad Node unit tests | [`devTools/launchpad/security.test.mjs`](../../devTools/launchpad/security.test.mjs) | `node --test devTools/launchpad/security.test.mjs` |

## Running the Shared Module Tests

`./gradlew jvmTest` runs the JVM tests of every module. To run one module, name
it, for example the core library's unit and round-trip tests:

```bash
# Run JVM unit and round-trip tests
./gradlew :shared:core:jvmTest

# Compile JS and WasmJS targets
./gradlew :shared:core:compileKotlinJs :shared:core:compileKotlinWasmJs
```

Each module's README lists its own test commands and anything specific to it:
[`shared/core`](../../shared/core/README.md),
[`shared/app`](../../shared/app/README.md),
[`shared/web`](../../shared/web/README.md),
[`shared/mobile`](../../shared/mobile/README.md),
[`shared/map`](../../shared/map/README.md), and the mobile web app's
[workbench](../../mobileWebApp/README.md).

## Writing Tests

-   **Cover new behavior.** Pull requests include unit tests covering the new
    behavior or the bug fix (see [`CONTRIBUTING.md`](../../CONTRIBUTING.md)).
-   **Construct the class under test directly, with fakes.** Unit tests don't
    use Koin. Each dependency graph has one test that creates every definition
    (`AppModulesTest`, `WebModulesTest`, `MobileModulesTest`), so a missing
    binding fails in CI, not at runtime. See
    [Dependency Injection with Koin](client/architecture.md#dependency-injection-with-koin).
-   **Use the shared fixture modules.** `:shared:app:testing` holds the
    data-level fixtures, `:shared:app:ui-testing` the assembled app session, and
    `:shared:web:testing` the Survey and Form editor fixtures. Depend on them
    from test source sets only: `ModuleGraphTest` fails when a production source
    set depends on one. [Client Modules](client/modules.md#tests) explains which
    fixture module a test needs and which tests stay in `:shared:app`.
-   **Add a round-trip test for new form schema.** Round-trip fidelity is the
    acceptance criterion for the ProtoForms schema: new schema surface needs a
    test in
    [`shared/core/src/commonTest/.../serialization/`](../../shared/core/src/commonTest/kotlin/org/openforis/collectone/core/forms/serialization/)
    proving XML → proto → XML preserves the construct.
-   **Keep fixtures open source.** Use only public-domain or openly licensed
    test fixtures and assets, and never put proprietary or confidential content
    in tests (see [`GEMINI.md`](../../GEMINI.md)). `ReservedDomainGuardrailTest`
    fails when a fixture's email address uses anything but a reserved example
    domain.

### Generated Seed Data

Two checked-in seed files are generated from Kotlin fixtures, and a test fails
while either is out of date:

| Seed | Failing test | Regenerate with |
| :--- | :--- | :--- |
| The server's sample data ([`server/src/main/resources/seed/`](../../server/src/main/resources/seed/)), generated from the fixtures in `shared/app/testing` | `UserDataSeedSnapshotTest` | `./gradlew :shared:app:data:jvmTest -PregenerateUserDataSeed` |
| The global library seed ([`shared/assets/library/*.textproto`](../../shared/assets/library/)) | `GlobalLibrarySeedTest` | `./gradlew :shared:app:data:jvmTest -PregenerateLibrarySeed` |

See [`server/README.md`](../../server/README.md) and
[Web Console Features](client/web-console.md) for what each seed holds.

## Golden-Screenshot Tests

Two suites compare screens with checked-in golden images. When a change alters
what a screen looks like on purpose, regenerate the goldens and review the
images before you commit them.

### Compose Desktop Goldens

The web console (`shared/web`) and mobile app (`shared/mobile`) include headless
Compose Desktop golden-screenshot tests that render full app screens in both
light and dark themes and verify them against checked-in golden images
(`src/jvmTest/resources/goldens/`). They run with the other JVM tests.

```bash
# Run web console golden tests:
./gradlew :shared:web:jvmTest --tests org.openforis.collectone.web.ThemeScreenshotTest

# Run mobile app golden tests:
./gradlew :shared:mobile:jvmTest --tests org.openforis.collectone.mobile.ThemeScreenshotTest

# Regenerate golden images when UI changes intentionally:
UPDATE_GOLDENS=true ./gradlew :shared:web:jvmTest --tests org.openforis.collectone.web.ThemeScreenshotTest
UPDATE_GOLDENS=true ./gradlew :shared:mobile:jvmTest --tests org.openforis.collectone.mobile.ThemeScreenshotTest

# Export PNG copies to a directory for visual inspection or design reviews:
THEME_SCREENSHOT_DIR=/tmp/web-screenshots ./gradlew :shared:web:jvmTest --tests org.openforis.collectone.web.ThemeScreenshotTest
```

### Playwright Goldens

The tests in [`e2eTests/`](../../e2eTests/) drive the production Wasm bundles of
the web console and the mobile app in headless Chromium against a local server
and the Spanner emulator. They need Node.js 22 or later and what the Gradle
build needs. From `e2eTests/`:

```bash
npm ci              # Once, and after package-lock.json changes
npm run setup       # Once per Playwright version: downloads Chromium's headless shell
npm test            # Builds the apps and the service, then runs the tests
npm run report      # Opens the HTML report, with diffs for any failed screenshots
npm run test:update # Regenerates all goldens
```

[`e2eTests/README.md`](../../e2eTests/README.md) covers running a subset of the
tests, watching them in a browser, starting the test servers by hand, how the
harness works, and how to add a test.

## Server Tests

```bash
./gradlew :server:test          # Unit and end-to-end tests, on the in-memory fake store
./gradlew :server:spannerTest   # Tests that need Spanner (the store, the backend on Spanner, the debug UI)
```

`spannerTest` runs on the emulator at `SPANNER_EMULATOR_HOST`, or, when that
isn't set, on one it starts from `server/scripts/spanner-emulator.sh` on free
ports and stops afterwards. These tests use their own instance and databases, so
they don't touch a development database on the same emulator. The emulator
script needs Bash, and Docker on platforms other than Linux x86_64. Backend-only
developers can pass `-Pcollectone.serverOnly=true` to run the server's tests
without an Android SDK.

Unit tests use an in-memory fake store (`InMemoryDataStore`);
`CollectOneStoreContractTest` checks that it behaves like the Spanner store, and
the backend tests also run on Spanner.

`./gradlew :server:loadTest` runs `LocalLoadTest` against the local Spanner
emulator only, never a deployed server. See
[Load Testing](../../server/README.md#load-testing) for its options and how to
read its results.

## Guardrail Tests

Most guardrail tests run with `./gradlew jvmTest` (and `EnvAccessGuardrailTest`
runs with `./gradlew :server:test`), failing the build when code breaks a rule
the compiler can't check:

-   **Module and layer boundaries (`ModuleGraphTest` and Konsist's
    `LayerDependencyArchitectureTest` across `:shared:app`, `:shared:web`,
    `:shared:mobile`, and `:mobileWebApp:workbench`)**: Fail if `domain` imports
    `data`/`ui`/Compose, if `data` imports presentation types, or if feature
    modules introduce upward dependency cycles. See
    [Enforcement](client/modules.md#enforcement).
-   **UI state ownership (`StateOwnershipArchitectureTest`)**: Enforces
    immutable `*UiState` data classes, private `MutableStateFlow` /
    `MutableSharedFlow` properties, no Compose `mutableStateOf` state in
    ViewModels, no Wire proto types imported in `ui/` packages, and repositories
    or use cases injected only into ViewModels (shrink-only allowlist).
-   **Theme color and typography purity (`ThemeColorTokenGuardrailTest`,
    `ThemeFontSizeGuardrailTest`)**: Requires UI colors to reference
    `MaterialTheme.colorScheme`, `LocalAppFixedColors`, or `AppStaticColors`
    tokens rather than ad-hoc hex literals, and forbids raw
    `fontSize = <n>.sp` literals outside theme typography definitions
    (shrink-only allowlist).
-   **Interactive controls and rounded clipping
    (`InteractivePointerCursorGuardrailTest`,
    `RoundedSurfaceClickableClipGuardrailTest`)**: Requires interactive Material
    3 controls and click modifiers to come from
    `org.openforis.collectone.ui.controls` for consistent mouse hover pointer
    cursors, and requires rounded surfaces and shaped backgrounds to clip before
    applying `.clickable`, `.hoverable`, `.selectable`, `.toggleable`, or
    `.combinedClickable`.
-   **Composable parameter limits (`ComposableParameterCountGuardrailTest`)**:
    Caps `@Composable` functions in production source sets at 12 required
    (non-default) parameters, complementing detekt's `LongParameterList`.
-   **Coroutine dispatchers (`UnconfinedDispatcherGuardrailTest`)**: Forbids
    `Dispatchers.Unconfined` in production `commonMain` outside a shrink-only
    allowlist.
-   **9-locale completeness and domain text purity (`LocaleKeyParityTest`,
    `DomainTextGuardrailTest`, `WebDomainTextGuardrailTest`)**: Domain types,
    enums, and errors in `:shared:app:domain` and `:shared:web:domain` carry
    zero hardcoded English UI strings or unit symbols, and every user-facing
    string key exists across all 9 supported locales.
-   **Logging (`ClientLoggingGuardrailTest`)**: Forbids `println`/`console.*` in
    client production code. See [Logging](client/architecture.md#logging).
-   **Sample data and reserved domains (`SampleDataGuardrailTest`,
    `ReservedDomainGuardrailTest`)**: `SampleDataGuardrailTest` scans all
    production Kotlin source sets across clients and `server/src/main` and
    forbids referencing sample fixture objects or hardcoding sample survey,
    form, organization, entity, submission, mutation, or map layer IDs.
    `ReservedDomainGuardrailTest` ensures seed JSON and test fixtures only use
    RFC 2606 / RFC 6761 reserved example domains for email addresses.
-   **Server environment access (`EnvAccessGuardrailTest`, runs with
    `./gradlew :server:test`)**: Restricts `System.getenv` in server production
    code to approved configuration entrypoints (shrink-only allowlist).
-   **Docs (`DocsSymbolGuardrailTest`)**: Backticked file paths and symbol names
    in [`docs/technical/client/`](client/) must exist in the repository.

Companion parity and contract tests guard against behavioral regressions during
refactors: `DomainStringsParityTest` and `EditorIssueTextParityTest`
(`:shared:app`) confirm English resource copy stays faithful after labels and
validation issues moved out of domain models, while
`PersistentLocalStoreContractTest` (`:shared:app:data`) verifies
`PersistentLocalStore` (SQLite/SQLDelight) against the full
`LocalStoreContractTest` suite.

## Test Coverage

Kover measures the coverage of the JVM tests. `./gradlew :koverHtmlReportJvmTests`
runs the tests and writes one report merging every covered module (each module
that applies the `collectone.kover` convention plugin) to
`build/reports/kover/htmlJvmTests/`; `./gradlew :koverXmlReportJvmTests` writes
the XML report, `./gradlew :koverLogJvmTests` prints the measured merged line
coverage to the console, and `./gradlew :<module>:koverHtmlReportJvmTests`
reports one module. Use the `JvmTests` tasks: the ones without the suffix also
run the Android unit tests, which CI runs in a separate `android` job. Generated
code (Wire messages, the SQLDelight database, Compose resource accessors,
Compose compiler `*.ComposableSingletons*`, `AppBuildConfig`, and
`ServerBuildConfig`) is left out.

`./gradlew :koverVerifyJvmTests` fails when the merged line coverage drops below
the minimum set in the root [`build.gradle.kts`](../../build.gradle.kts) (80% at
the time of writing). When a change raises coverage, check `./gradlew :koverLogJvmTests`
and raise the minimum to the new line coverage rounded down, minus 1.

Three modules also have their own minimum, set a few points below the module's
measured line coverage in its build script, so a drop in one of them fails even
when the merged coverage stays above its minimum:

| Module | Check | Minimum at the time of writing |
| :--- | :--- | :--- |
| `:shared:core` ([`build.gradle.kts`](../../shared/core/build.gradle.kts)) | `./gradlew :shared:core:koverVerifyJvmTests` | 90% |
| `:shared:app:data` ([`build.gradle.kts`](../../shared/app/data/build.gradle.kts)) | `./gradlew :shared:app:data:koverVerifyJvmTests` | 83% |
| `:server` ([`build.gradle.kts`](../../server/build.gradle.kts)) | `./gradlew :server:koverVerifyJvmTests` | 73% |

The server's coverage counts its unit tests only, not the Spanner or load tests.

New modules with tests apply `collectone.kover`, which adds them to the root
merged report. The test fixture modules, the resources modules, and the platform
host modules `:androidApp`, `:webApp`, and `:mobileWebApp` don't apply it (while
`:balloonFormApp` and `:mobileWebApp:workbench` do).

## Continuous Integration

[`.github/workflows/check.yml`](../../.github/workflows/check.yml) runs on every
push to `c1` or `wip/baobab` and every pull request, drafts included: formatting
and license checks, `detekt-baseline-guard.sh --check` (ensuring detekt
baselines never grow), a check that rejects non-null assertions (`!!`) in
production Kotlin sources, the `kmp-tests` job (running `jvmTest`, `:server:test`,
detekt, the merged coverage report, and the merged and per-module
`koverVerifyJvmTests` checks), the server's Spanner tests, the Android unit
tests, and a Wasm compile of the web console and the mobile web app. On
`wip/baobab`, CI passes `-Pcollectone.requireAllModules=true` so full-tree runs
fail rather than silently skipping missing modules. Each run uploads the
coverage report as the `coverage-report` artifact and shows the totals in the
run summary.

[`.github/workflows/goldens.yml`](../../.github/workflows/goldens.yml) runs the
Playwright golden-screenshot tests in [`e2eTests/`](../../e2eTests/), which take
longer: on pushes to `c1` or `wip/baobab`, and on pull requests once they are
ready for review (marked ready, and on every later push). To run them on a
draft, add the `run-goldens` label; to run them on any branch, start the
workflow from the Actions tab. It uploads the Playwright report when the tests
fail.
