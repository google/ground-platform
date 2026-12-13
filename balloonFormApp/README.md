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

# Collect One Balloon Form App (`balloonFormApp/`)

`:balloonFormApp` is a standalone, lightweight Kotlin/Wasm form runner embedded
inside KML placemark balloons (such as Google Earth Web's sandboxed iframe
balloons).

## Architecture and Dependency Boundary

`balloonFormApp` depends **only** on [`../shared/core/`](../shared/core/README.md)
(`:shared:core`) and [`../shared/ui/`](../shared/ui/README.md) (`:shared:ui`,
using `CompactFormRunner` and `AppTheme`). Keeping SQLDelight, Mapbox GL,
Koin, and browser OAuth popups out of its binary ensures fast startup inside
restricted iframes. `ModuleGraphTest` enforces this boundary.

Inside `org.openforis.collectone.balloon`, the app follows the same MVVM split
as the main clients: `BalloonFormViewModel` exposes
`StateFlow<BalloonFormUiState>` and `BalloonFormActions` over a `BalloonClient`
interface (`WasmBalloonClient` on WasmJS).

The [`../webApp/`](../webApp/README.md) production build bundles this app under
`/balloon/` (see
[`docs/technical/client/content-security-policy.md`](../docs/technical/client/content-security-policy.md)
for its Content-Security-Policy and
[`server/README.md`](../server/README.md#google-earth-kml-links) for KML
NetworkLink and balloon state details).

## Contents

-   **`src/commonMain/kotlin/org/openforis/collectone/balloon/`**: Form runner
    screen (`BalloonFormScreen`), ViewModel and UI state
    (`BalloonFormViewModel`, `BalloonFormUiState`), form selection and auth
    handoff UI (`BalloonFormChooser`, `BalloonAuthHandoffCard`,
    `BalloonUploadErrorCard`), payload/URL encoding (`BalloonPayload`,
    `BalloonUrlEncoding`), submission handling (`BalloonSubmission`,
    `BalloonSubmissionReceipt`, `BalloonClient`), and demo fallback form
    (`DefaultDemoBalloonForm`).
-   **`src/wasmJsMain/kotlin/org/openforis/collectone/balloon/`**: Browser entry
    point (`Main.wasmJs.kt`) and gRPC-Web client (`WasmBalloonClient.kt`).
-   **`src/wasmJsMain/resources/`**: HTML hosts (`balloon-form.html`,
    `balloon-auth.html`) and browser bridge scripts (`balloon-bridge.js`,
    `balloon-auth-redirect.js`, `balloon-caches-guard.js`).
-   **`src/commonTest/` & `src/jvmTest/`**: Unit tests and headless Compose UI
    tests (`BalloonFormScreenUiTest`).

## Building and Testing

Run commands from the repository root:

```bash
# Run JVM unit and Compose UI tests:
./gradlew :balloonFormApp:jvmTest

# Start the local dev server (default port 8096):
./gradlew :balloonFormApp:wasmJsBrowserDevelopmentRun

# Build the production Wasm bundle:
./gradlew :balloonFormApp:wasmJsBrowserDistribution
```
