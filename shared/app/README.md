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

# Collect One Shared App Module

`shared/app` holds the code that the mobile app and the web
console share: the domain model, the data layer, device and network clients,
and the UI pieces both apps use. It targets Android, JVM, and WasmJS, with
opt-in iOS targets enabled via `-Pcollectone.ios=true`.

It is split into Gradle modules along its layers, and its presentation layer by
feature, so the compiler keeps them apart (see
[`docs/technical/client/modules.md`](../../docs/technical/client/modules.md) for
the enforced dependency graph and boundary rationale):

| Module | Directory | Packages (`org.openforis.collectone.app.…`) & Contents |
| :--- | :--- | :--- |
| `:shared:app:domain` | [`domain/`](domain/) | `domain.*`: models, repository interfaces (`SelectionRepository`, `NavigationRepository`, …), use cases, `DomainError`, `DomainMessage`, editor models and XForms generation. Pure Kotlin (no Compose). |
| `:shared:app:data` | [`data/`](data/) | `data.*` (repository implementations, `LocalStore` and SQLDelight database, sync engine, gRPC remote, mappers), `client.*` (device and platform clients), `logging` (`configureAppLogging`), data-layer Koin graph in `di/` (`AppConfig`, `platformModule`, `dataModule`, `UserDataSynchronizer`, `BackendErrorMonitor`), and browser SQLite worker (`web/sqlite-worker/`). No Compose. |
| `:shared:app:resources` | [`resources/`](resources/) | UI strings of all 9 locales (`src/commonMain/composeResources`) and their generated `Res` accessors (`resources`); no Kotlin code. |
| `:shared:app:ui-common` | [`ui-common/`](ui-common/) | `ui.text` (domain text mappers, `UiText`, `DeviceCoordinatesFormat.kt`), `ui.common` (shared composables, foreground platform bridges, media capture JS bridge, `PlatformMediaPlayback.kt`, `ScreenshotCodec.kt`), `ui.navigation` (navigation models and labels), `ui.viewmodel` (saved state and scope helpers). |
| `:shared:app:map` | [`map/`](map/) | `ui.map`: `SurveyMapViewModel` (`SurveyMapSession`, `SurveyMapData`, `SurveyMapUiStateBuilder`), `SurveyMapWayfindingViewModel`, `SurveyMapImageryViewModel` (`OverlayTileUrlRefresher`), action interfaces, UI states, map views/content builders, `WayfindingBadges`; `di.mapModule`. |
| `:shared:app:datacollection` | [`datacollection/`](datacollection/) | `ui.datacollection`: `DataCollectionViewModel` (`DataCollectionSession`, `DataCollectionUiStateBuilder.kt`), `RecordSharingViewModel` (`RecordShareActions`), form (`form`), record details (`entity`, `submissions`, `whisp`), media previews (`media`: `MediaFieldPreview.kt`, `MediaFieldRef.kt`), searchable list (`searchablelist`), and form-overlay map views; `client.pdf` (`RecordPdfReportExporter`, `RecordPdfReports`, `PdfReportLayout`, `PdfReportStrings`, `PdfDocumentWriter`); `di.dataCollectionModule`. |
| `:shared:app:dashboard` | [`dashboard/`](dashboard/) | `ui.dashboard`: `DashboardViewModel` (`DashboardSession`), `DashboardSurveysViewModel`, `DashboardExportsViewModel`, `UploadsViewModel`, and their UI states; `di.dashboardModule` (no views). |
| `:shared:app:onboarding` | [`onboarding/`](onboarding/) | `ui.onboarding`: `OnboardingViewModel` (`SurveyDirectorySearch`, `OnboardingSurveyFilter.kt`) and `OnboardingUiState`; `di.onboardingModule` (no views). |
| `:shared:app:settings` | [`settings/`](settings/) | `ui.settings`: `SettingsViewModel`, `SettingsUiState`, `LanguageSelection.kt`; `di.settingsModule` (no views). |
| `:shared:app:listsearch` | [`listsearch/`](listsearch/) | `ui.listsearch`: `ListSearchViewModel`, `ListSearchUiState`; `di.listSearchModule` (no views). |
| `:shared:app` | this directory | Session shell (`ui.session`: `SessionCoordinator`, `SurveyRecordsUiStates`, backend/sync banners, developer sign-in dialog), `ui.AppViewModels`, and the rest of `di` (`domainModule`, `appModules`, `AppDataHolder`). |
| `:shared:app:testing` | [`testing/`](testing/) | Data-level test fixtures: sample stores, `SeedUserDataService`, sample data, seeds (`data/seed/`), editor samples, and fakes. |
| `:shared:app:ui-testing` | [`ui-testing/`](ui-testing/) | App-level test fixtures: `sampleDataHolder`, `TestAppSession`, ViewModel builders/fakes, and Koin graph assertions. |

Packages are the same in every module, so imports don't say which module a
class is in.

Only code both apps use belongs here. Web-only domain models, use cases, and
UI live in [`../web/`](../web/) and mobile-only state in
[`../mobile/`](../mobile/) (or the [workbench](../../mobileWebApp/workbench/)
when only the mobile workbench uses it), so each app's build includes only
what it uses. The exceptions are the data layer (one local store shared by
both apps, which only this module may import) and the small hooks the
workbench sets on any session (`InitialSyncRepository`, `SyncStatusSimulator`).

## Package Structure (`org.openforis.collectone.app`)

-   **`domain/`** (`:shared:app:domain`): Domain models, repository
    interfaces, and use cases. Pure Kotlin with no Compose, data, or platform
    imports.
-   **`data/`** (`:shared:app:data`): Repository implementations, data sources
    (local store, remote, device), the SQLDelight database, mappers, and sync
    engine (sample data and seeds live in `:shared:app:testing`, enforced by
    `SampleDataGuardrailTest`). Only `data/` and `di/` may import `data.*`.
-   **`client/`** (`:shared:app:data`): Platform clients (auth, location,
    network, PDF export, places search), with `expect`/`actual` implementations
    in `src/<platform>Main/`. The PDF report rendering (`client/pdf/`
    `PdfReportLayout` and friends) formats localized text, so it is
    presentation, in `:shared:app:datacollection`.
-   **`di/`**: The composition root. `:shared:app:data` holds `AppConfig`,
    `platformModule(...)`, `dataModule(config)`, and the classes they build
    (`UserDataSynchronizer`, `BackendErrorMonitor`); the feature modules hold
    the Koin modules of their ViewModels (`mapModule`, `dataCollectionModule`,
    `dashboardModule`, `onboardingModule`, `settingsModule`,
    `listSearchModule`); `:shared:app` holds `domainModule`, `appModules(...)`,
    and the `AppDataHolder` facade. Each app adds its own modules (`webModules` in
    `shared/web`).
-   **`ui/session/`**: What wires one client session together without holding UI
    state: `SessionCoordinator` (routes the feature ViewModels' events and tells
    the client's `SessionShell`), `NoticeRepository`, `ActiveSurveyAccess`,
    `SurveyRecordsUiStates` (the record surfaces built from several features'
    states), the list and details intents over the ViewModels, and the session's
    banners and developer sign-in dialog.
-   **`ui/<feature>/`**: One package per shared feature, each in its own
    module (`ui/map/`, `ui/datacollection/`, `ui/dashboard/`, `ui/onboarding/`,
    `ui/settings/`, `ui/listsearch/`), holding its ViewModel and `*Actions`, its
    UI state and events, and its views.
-   **`ui/common/`, `ui/text/`, `ui/navigation/`, `ui/viewmodel/`**
    (`:shared:app:ui-common`): Shared composables and platform bridges, the
    domain text mappers, the navigation models, and the ViewModel helpers.

The module graph enforces most layer rules. `ModuleGraphTest`,
`LayerDependencyArchitectureTest`, and `SampleDataGuardrailTest` (in this
module's `jvmTest`) check the module graph and the rules the compiler can't.

## Local Data Store

How the store, repositories, sample data, and feature view models fit
together is described in
[`docs/technical/client/local-data-store.md`](../../docs/technical/client/local-data-store.md).

## PDF Reports

Map features and submissions can be exported as PDF reports. The PDFs are
generated on the device, in shared Kotlin (`client/pdf/`), so they work offline
and look the same on web and mobile.

-   **Mobile**: **Share PDF** (entity actions row, QR code dialog, and the
    submission view) opens a sheet with the generated file (page count and
    size). Tap the file to preview it. **Share** opens the system share sheet
    (WhatsApp, Gmail, Drive, Bluetooth, and others) through the Web Share API.
    Where the browser can't share files, the sheet offers **Download** instead.
-   **Web dashboard**: **Download PDF** saves the file right away, with no
    share sheet. It's in the overflow menu (⋮) of the map feature card and of an
    opened submission, and in the QR code dialog. A snackbar confirms the
    download.
-   **Map feature report**: Workflow status chip (`marker-symbol` drawn as a
    vector shape on the `marker-color`), details, a location figure with a north arrow,
    scale bar, and vertex coordinates, properties (references show the related
    record's label), and every submission with its responses.
-   **Submission report**: Map feature or coordinates, data collector, time,
    form version, and every response, grouped by XForms group. Reports leave
    out upload (sync) status and submission counts.
-   **Implementation**: `PdfDocumentWriter` is a small PDF 1.4 writer with no
    dependencies. It uses the standard Helvetica and Courier fonts, which don't
    need embedding. `PdfReportLayout` handles text wrapping, page breaks, and
    `Page n of N` footers. `RecordPdfReports` builds the two reports.
    Data collection asks for them through the domain's
    `RecordReportExporter` port (`domain/exporter/`). Its implementation,
    `RecordPdfReportExporter` (`client/pdf/`), builds them and hands them to
    `PdfExportClient` (`client/pdf/`), the only platform-specific code:
    `pdf-export-bridge.js` on web and the temp directory on the JVM.
-   **Receipt activity**: Each generated report records a **Receipt created**
    activity record, and sharing or saving it records **Receipt shared**
    ([impact measurement](../../docs/product/impact-measurement.md), "Data Was
    Used" events). A record holds the survey, its organization and Purpose
    Packs, and the map feature count and area (1 feature for a map feature
    report or a submission on one; 0 for a standalone submission). It holds no
    geometry or personal details. Records made offline stay on the device and
    upload with the next **Sync all** on the `Uploads` screen, which shows
    `N activity records waiting to sync` (and **Sync all**) while any are
    pending, even with an empty outbox. Previewing a PDF records nothing.
-   **Limitation**: The standard fonts only cover Windows-1252 (Western European)
    characters. Common symbols are replaced with ASCII (`≤` → `<=`, `📷` →
    `[photo]`); other scripts render as `?`. Embedding a Unicode font (for
    example Noto Sans) is the next step.

## Server Connection

The app syncs `LocalStore` from the
[Collect One server](../../server/README.md) through
`GrpcSyncDataSource`, over gRPC-Web (`client/grpc/GrpcWebTransport.kt` and
`services/RemoteUserDataServices.kt`) on every platform. `AppDataHolder` takes the
service's base URL as `userDataServiceUrl`; when it's null, nothing is synced
(tests seed stores directly). The app entry points wrap the app in
`RequireUserDataService`, which shows setup instructions instead of starting
when `platformUserDataServiceUrl()` (`di/UserDataServiceConfig.kt`) finds no
URL. Sync failures appear in `AppDataHolder.userDataSyncState` and are shown
with `UserDataSyncErrorBanner`, whose Retry calls `retryUserDataSync()`.
The URL comes from:

-   **WasmJS:** `window.COLLECT_ONE_USER_DATA_SERVICE_URL` from
    `user-data-service-config.js`. In development it's the page's own origin,
    because the dev server proxies the service set by `USER_DATA_SERVICE_URL`;
    production bundles bake in an absolute URL. It can't be set from the page
    URL.
-   **JVM:** the `collectone.userDataServiceUrl` system property or the
    `USER_DATA_SERVICE_URL` environment variable.
-   **Android:** the `collectone.userDataServiceUrl` system property, which
    `androidApp` sets from its `USER_DATA_SERVICE_URL` build setting.

## Test Fixtures (`testing/`)

The `:shared:app:testing` subproject contains
fixtures shared by this module's tests and by the tests of modules built on it:
the sample data (`data/seed/Sample*Data`, `GlobalLibrarySeedData`), seeded
in-memory stores (`seededStore()`, `sampleDataHolder()`, `runNow`), the
read-only `SeedUserDataService` fake with `sampleSyncDataSource()`, survey and
form editor samples, `DataCollectionFixture`, and `testScope()`.
Depend on it from `commonTest` only.

`UserDataSeedGenerator` builds the server's sample seed from the same
fixtures. After changing them, rewrite the service's seed snapshot with
`./gradlew :shared:app:data:jvmTest -PregenerateUserDataSeed`.

## Web Hosts

The WasmJS clients call JavaScript bridges in
`ui-common/src/wasmJsMain/resources/` (`media-capture-bridge.js`) and `data/src/wasmJsMain/resources/`
(`firebase-auth-bridge.js`, `pdf-export-bridge.js`). Each web host copies them
into its bundle and loads them from its `index.html`. The browser's local
database runs in the worker in `data/web/sqlite-worker/`.

## Building and Testing

Run these from the repository root (the repository is a single Gradle build):

```bash
# JVM unit and Compose UI tests of the shared/app modules:
./gradlew :shared:app:domain:jvmTest :shared:app:data:jvmTest :shared:app:ui-common:jvmTest \
  :shared:app:map:jvmTest :shared:app:datacollection:jvmTest :shared:app:dashboard:jvmTest \
  :shared:app:onboarding:jvmTest :shared:app:settings:jvmTest :shared:app:listsearch:jvmTest \
  :shared:app:jvmTest

# Compile every target:
./gradlew :shared:app:compileKotlinJvm :shared:app:compileKotlinWasmJs :shared:app:compileDebugKotlinAndroid
```

Rewrite the global library seed files (`shared/assets/library/*.textproto`)
from the Kotlin copy with `./gradlew :shared:app:data:jvmTest -PregenerateLibrarySeed`.

## Dependencies

-   [`../core/`](../core/) (`:shared:core`): `:shared:app:domain` and up
-   [`../map/geometry/`](../map/geometry/) (`:shared:map:geometry`):
    `:shared:app:domain` (geometry types, no Compose) and up
-   [`../map/`](../map/) (`:shared:map`): `:shared:app:map` and up
-   [`../ui/`](../ui/) (`:shared:ui`): `:shared:app:ui-common` and up
