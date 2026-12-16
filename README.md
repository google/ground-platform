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

# Collect One

This directory contains the Kotlin Multiplatform (KMP) and Compose Multiplatform
(CMP) shared modules, Protocol Buffer data models, platform applications
(`androidApp`, `iosApp`, `webApp`, `mobileWebApp`, `balloonFormApp`), developer tools, and technical documentation
for **Collect One**.

> [!NOTE]
> iOS targets (`iosApp/` and `ios*` source sets) are opt-in in Gradle via `-Pcollectone.ios=true` so default Linux builds don't require Xcode. On macOS (and in the dedicated `iOS Simulator IPA` / `iOS Device IPA` CI workflows), `iosApp/` builds and runs with Xcode (`xcodegen generate` from `iosApp/project.yml`).

## Directory Structure

Each subdirectory documents its own internal modules, packages, and commands in
its local `README.md`:

| Directory | Purpose |
| :--- | :--- |
| [`shared/`](shared/README.md) | Shared Protocol Buffer schemas, assets, and Kotlin/Compose Multiplatform modules (`protos`, `assets`, `core`, `ui`, `map`, `app`, `web`, `mobile`) |
| [`androidApp/`](androidApp/README.md) | Thin Android application wrapper (APK/AAB) hosting `MobileApp()` from `shared/mobile` |
| [`iosApp/`](iosApp/README.md) | Thin iOS Xcode / SwiftUI wrapper (opt-in via `-Pcollectone.ios=true`) embedding `AppMobile.framework` from `shared/mobile` |
| [`webApp/`](webApp/README.md) | Thin Kotlin/Wasm Web Console host (`WebConsoleApp()` from `shared/web`); also bundles `balloonFormApp` under `/balloon/` |
| [`mobileWebApp/`](mobileWebApp/README.md) | Kotlin/Wasm mobile app in the browser (`MobileApp()`), with its simulated device `workbench/` for testing and UX review |
| [`balloonFormApp/`](balloonFormApp/README.md) | Standalone Kotlin/Wasm form runner embedded in KML placemark balloons (depends only on `:shared:core` and `:shared:ui`) |
| [`server/`](server/README.md) | Kotlin/JVM backend (`c1-server`): gRPC / gRPC-Web services, Cloud Spanner store, invite emails, FCM tickles, Earth Engine & Whisp clients, and `/debug` inspectors |
| [`devTools/`](devTools/README.md) | Local development tooling, including the [`launchpad/`](devTools/launchpad/README.md) orchestration dashboard |
| [`e2eTests/`](e2eTests/README.md) | Playwright headless Chromium golden-screenshot integration tests against production Wasm bundles and a local server |
| [`buildLogic/`](buildLogic/README.md) | Gradle convention plugins (`collectone.*`), shared `detekt` rules, and repository formatting/hygiene scripts |
| [`docs/`](docs/README.md) | Product requirements, UX guidelines, technical architecture, and Protocol Buffer specs — new contributors can start with the [**Engineering Onboarding Guide**](docs/technical/onboarding.md) |

See [`shared/README.md`](shared/README.md) for the shared KMP module breakdown
and dependency layering, and
[`docs/technical/client/modules.md`](docs/technical/client/modules.md) for the
enforced Gradle module graphs across `shared/app` and `shared/web`.

## Mental Model & Terminology Mapping to XForms

### The Core Mental Model

-   **Map layers & Data tables = Current State (Persistent Master Data)**:
    Stateful master datasets (`EntityDatasetDef` / `EntityRecord`, internally
    **Entities**) where each item represents a real-world object—presented as a
    **Map layer** when spatial (site, plot, boundary) or a **Data table** when
    non-spatial (farmer roster, species list).
-   **Forms = Transactions / Events (Encounter Logs)**: Questionnaires
    (`FormDef`) filled out in the field. Completed submissions
    (`SubmissionRecord` / `RecordInstance`) are immutable event records
    preserving GPS, timestamps, and raw inputs.

### For Survey Organizers / Form Designers: Forms, Map Layers & Data Tables

Organizers define how a form interacts with Map layers and Data tables (Entity
datasets) using standard XLSForm syntax:

-   **Populate a Map Layer or Data Table (Create Entity)**:
    -   *XForms Concept*: Form configured to create a new entity.
    -   *XLSForm Mapping*:
        -   `entities` sheet: `list_name` specified, `create_condition`
            (optional).
        -   `survey` sheet: Target fields use the `save_to` column to populate
            entity properties.
-   **Update a Map Layer or Data Table (Update Entity)**:
    -   *XForms Concept*: Form configured to update an existing entity.
    -   *XLSForm Mapping*:
        -   `survey` sheet: Select question using
            `select_one_from_file <dataset_name>.csv`.
        -   `entities` sheet: `entity_id` set to the selected entity's ID.
        -   `survey` sheet: Updated fields mapped to entity properties via
            `save_to`.
-   **Reference a Map Layer or Data Table (Lookup / Read-Only)**:
    -   *XForms Concept*: Consuming an Entity List or external dataset without
        writing back.
    -   *XLSForm Mapping*:
        -   `survey` sheet: `select_one_from_file <dataset_name>.csv` used for
            choices/filtering, or pre-filling read-only `calculate` / `note`
            fields with `instance('<dataset_name>')/root/item[...]`. No
            `save_to` mapping.
-   **Log Only (Standard Survey)**:
    -   *XForms Concept*: Traditional standalone XForm.
    -   *XLSForm Mapping*: Standard `survey` and `choices` sheets only. No
        `entities` sheet.

### For Data Collectors (Map UI & Field Workflow)

The map layer drawer displays geospatial entity layers rather than nesting
layers under form menus:

-   **Map features**:
    -   *XForms Concept*: Geospatial Entity Lists (**Map layers**,
        `EntityDatasetDef` with `type = ENTITY_TYPE_GEOSPATIAL`) attached to the survey.
    -   *Field Interaction*: Represents the target locations/features on the
        map. Tapping a site pin opens its current status, submission history,
        and launches available actions (e.g., `[ + Inspect Site ]`, `[ + Update
        Info ]`).
    -   *Why*: Avoids duplicating the layer across multiple forms that interact
        with the same site, enabling a natural "site-first" workflow without
        cluttering the map with raw form submission geometries.

## Local Configuration & API Keys

No API keys, Firebase configs, service account credentials, or project-specific
deployment targets are checked into this repository. Keep local settings in a
gitignored `local.properties` file at the repository root (or supply them as
environment variables or Gradle `-P<KEY>=<VALUE>` properties; precedence is
Gradle property → environment variable → `local.properties`).

### Example `local.properties`

```properties
# Backend endpoint for webApp, mobileWebApp, and androidApp
USER_DATA_SERVICE_URL=http://localhost:8080

# Mapbox public token (required for native maps, map labels, and Places search)
MAPBOX_ACCESS_TOKEN=pk.your_mapbox_public_token_here

# Firebase Authentication web app config (single-line JSON; omit for local dev fake sign-in)
FIREBASE_WEB_CONFIG={"apiKey":"...","authDomain":"...","projectId":"...","appId":"..."}

# Firebase Hosting preview deploy scripts (webApp/scripts/deploy-preview.sh, mobileWebApp/scripts/deploy-preview.sh)
FIREBASE_PROJECT_ID=your-gcp-project-id
FIREBASE_SA_EMAIL=firebase-adminsdk@your-gcp-project-id.iam.gserviceaccount.com

# Optional server integrations (also read from environment variables by server/)
EE_SERVICE_ACCOUNT_FILE=/path/to/earth-engine-service-account.json
EE_PROJECT_ID=your-gcp-project-id
BREVO_API_KEY=xkeysib-...
EMAIL_FROM=noreply@example.org
PUBLIC_WEB_URL=https://collectone.example.org
WHISP_API_KEY=your-whisp-api-key
```

### Reference of Configuration Keys

| Key | Used by | Purpose |
| :--- | :--- | :--- |
| `USER_DATA_SERVICE_URL` | `webApp`, `mobileWebApp`, `androidApp`, `iosApp` | Backend gRPC / gRPC-Web URL (`http://localhost:8080` locally; HTTPS URL in deployed builds). |
| `MOBILE_WEB_URL` | `webApp` | Optional mobile web app URL for non-production (`dev`/`staging`) builds. Shows a **Mobile** link in the web header and automatically redirects mobile browsers (bypass with `?desktop=1`). Defaults to `http://localhost:8093` in local `dev`; set to `none` to disable. |
| `MAPBOX_ACCESS_TOKEN` | `webApp`, `mobileWebApp`, `androidApp`, `iosApp` | Public Mapbox token (`pk.…`) for map rendering, labels, and Places search. |
| `FIREBASE_WEB_CONFIG` | `webApp`, `mobileWebApp` | Single-line Firebase web app JSON config for Google sign-in; omit or set `none` to use local fake sign-in. |
| `DEV_SIGN_IN`, `APP_ENV` | `webApp`, `mobileWebApp` | Optional build toggles: dev role switcher (`true`/`false`) and explicit environment (`dev`/`staging`/`prod`). |
| `PASSLIST` | `server` | Optional comma-separated email/domain allowlist of who can sign in besides administrators, enforced strictly on the server (never bundled into client builds). |
| `FIREBASE_PROJECT_ID`, `FIREBASE_SA_EMAIL` | `webApp/scripts/deploy-preview.sh`, `mobileWebApp/scripts/deploy-preview.sh`, `server` | Target GCP/Firebase project ID (also `--project`) and service account email (also `--sa-email`) for preview deploys; `FIREBASE_PROJECT_ID` also configures Firebase token verification and FCM on `server/`. |
| `AUTH_MODE`, `ADMIN_EMAILS` | `server` | Server auth mode, required at startup with no default (`firebase` requiring Firebase ID tokens, or `dev` for local development and tests only; `./gradlew :server:run` and the launchpad set `dev`) and comma-separated admin emails. `ADMIN_EMAILS` in `local.properties` is compiled into the server build (never into clients); administrators can always sign in, whatever the passlist says. |
| `EE_SERVICE_ACCOUNT_FILE` / `EE_SERVICE_ACCOUNT_JSON`, `EE_PROJECT_ID` | `server` | Google Earth Engine service account key (file path or raw JSON) and GCP project ID for satellite imagery tiles and time-series analytics. |
| `BREVO_API_KEY`, `EMAIL_MODE`, `EMAIL_FROM`, `EMAIL_FROM_NAME`, `PUBLIC_WEB_URL` | `server` | Transactional invitation email delivery (`brevo` when `BREVO_API_KEY` is set, otherwise `log` to `/debug/messages`) and base URL for invite links. |
| `WHISP_API_KEY`, `WHISP_API_URL`, `WHISP_PREFIX` | `server` | Open Foris Whisp API credentials and endpoint for asynchronous geospatial entity enrichment. |
| `AGSTACK_REGISTRY_URL`, `AGSTACK_API_KEY`, `AGSTACK_AUTH_TOKEN` | `server` | Optional AgStack GeoID registry credentials. |
| `SPANNER_PROJECT_ID`, `SPANNER_INSTANCE_ID`, `SPANNER_DATABASE_ID` | `server` | Cloud Spanner target (omit to use the in-memory store, or set `SPANNER_EMULATOR_HOST` for the local emulator; see [`server/README.md`](server/README.md)). |

Platform-specific setup:
- **Android**: place your Firebase `google-services.json` (gitignored) in `androidApp/` if using Firebase Auth; see [`androidApp/README.md`](androidApp/README.md).
- **iOS**: pass `--team-id <APPLE_TEAM_ID>` to `iosApp/scripts/build-ipa.sh` for signed builds; see [`iosApp/README.md`](iosApp/README.md).
- **Server**: see [`server/README.md`](server/README.md) for the full list of runtime environment variables and Cloud Run deployment instructions.

## Building

The repository is a single Gradle build: run `./gradlew` from the repository
root. `./gradlew jvmTest` runs the JVM tests of every module,
`./gradlew detekt` runs detekt in the modules that apply it, and
`./gradlew :<module>:<task>` (for example `./gradlew :server:run`) runs a task
in one module. Shared build configuration lives in the convention plugins in
[`buildLogic/`](buildLogic/).

## Testing

See the [Testing Guide](docs/technical/testing.md) for how to run and write
tests: the JVM unit tests, the Compose Desktop and Playwright golden-screenshot
tests, the server's Spanner tests, the guardrail tests, test coverage, and what
continuous integration runs.
