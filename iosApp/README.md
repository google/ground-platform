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

# Collect One iOS Application (`iosApp`)

> [!WARNING]
> **Status: Not yet runnable.** The committed `iosApp.xcodeproj/project.pbxproj`
> only references `iOSApp.swift` and `ContentView.swift`; it does **not** yet
> include the bridge Swift sources (`AppMapboxView.swift`,
> `IosFirebaseAuthBridge.swift`, `IosFirebaseCrashlyticsBridge.swift`,
> `IosMapboxOfflineRegionBridge.swift`) or the Swift Package Manager dependencies
> declared in `project.yml` (`MapboxMaps`, `Firebase`, `GoogleSignIn`). The Swift
> host has not yet been compiled or run on macOS. Regenerate `iosApp.xcodeproj`
> with `xcodegen generate` on macOS and verify the build in Xcode before relying
> on `iosApp`.

This directory is the iOS application entry point (`Xcode` project) for Collect
One (not yet runnable; see status note above).

## Architecture

Like [`../androidApp/`](../androidApp/), `iosApp` is a thin native host. It
embeds the `AppMobile` framework compiled from [`../shared/mobile/`](../shared/mobile/)
and mounts `MainViewController()` inside a SwiftUI `UIViewControllerRepresentable`
view (`ContentView.swift`).

## Contents

-   **`iosApp/iOSApp.swift`**: `@main` SwiftUI application lifecycle entry
    point and `UIApplicationDelegate` adapter for silent APNs/FCM remote
    notifications and `BGAppRefreshTask` catch-up sync.
-   **`iosApp/ContentView.swift`**: SwiftUI host view wrapping
    `MainViewController()` from `AppMobile.framework`.
-   **`iosApp/AppMapboxView.swift`**: the Mapbox map behind `AppMap`
    (`shared/map`). Implements the Kotlin `MapboxIosView` interface on the
    Mapbox Maps SDK for iOS; registered in `iOSApp.swift`.
-   **`iosApp/IosFirebaseAuthBridge.swift`**: Google sign-in. Implements the
    Kotlin `IosAuthBridge` interface on Google Sign-In and Firebase
    Authentication; registered in `iOSApp.swift`.
-   **`iosApp/IosFirebaseCrashlyticsBridge.swift`**: Crash and non-fatal error
    reporting. Implements the Kotlin `IosCrashReporterBridge` interface on
    Firebase Crashlytics; registered in `iOSApp.swift`.
-   **`iosApp/IosMapboxOfflineRegionBridge.swift`**: Offline basemap tile-pack
    downloads. Implements the Kotlin `IosOfflineRegionBridge` interface on the
    Mapbox Maps SDK `TileStore`; registered in `iOSApp.swift`.
-   **`iosApp/Info.plist`**: iOS bundle metadata, background modes
    (`remote-notification`, `fetch`), `BGTaskSchedulerPermittedIdentifiers`,
    `USER_DATA_SERVICE_URL`, the Mapbox access token (`MBXAccessToken`), and
    the usage descriptions iOS shows when asking for the location, camera,
    microphone, and photo library.
-   **Media capture** needs no Swift code: `IosMediaCapture` in
    `shared/app/ui-common/src/iosMain` presents the system camera
    (`UIImagePickerController`) for photos and video, records audio in app
    (`AVAudioRecorder`, AAC in MPEG-4), and opens the photo picker
    (`PHPickerViewController`) or the document picker for existing files.
    Photos are attached as upright JPEG, downscaled to the question's
    `max-pixels`. Captures are files in `Application Support/media_capture/`
    that move into `Application Support/submission_media/` when their form
    is submitted, so media is never loaded into memory whole and stays on
    the device across restarts; nothing uploads it yet. Verify it on a device with the checklist in
    [`androidApp/README.md`](../androidApp/README.md#verifying-media-capture-on-a-device);
    the simulator has no camera.
-   **`project.yml`**: XcodeGen configuration for generating `iosApp.xcodeproj`.

## How to Build and Run (macOS only)

1.  **Build the Kotlin native framework**:
    Compile the Kotlin multiplatform code into an iOS framework first (`-Pcollectone.ios=true` enables the iOS targets in `shared/app` and `shared/mobile`):
    ```sh
    # From the repository root:
    ./gradlew -Pcollectone.ios=true :shared:mobile:linkDebugFrameworkIosSimulatorArm64
    ```
2.  **Generate the Xcode project**:
    Use [XcodeGen](https://github.com/yonaskolb/XcodeGen) to generate the project file.
    ```sh
    cd iosApp
    xcodegen generate
    ```
3.  **Open in Xcode**:
    ```sh
    open iosApp.xcodeproj
    ```
    Set `USER_DATA_SERVICE_URL` (e.g., `http://localhost:8080`) in the scheme's environment variables or Xcode build settings, select a simulator (e.g., iPhone 15 Pro), and run (Cmd+R).

### Build a Development `.ipa` for the Mobile Web Workbench

To package a development `.ipa` (and optional Apple OTA manifest `collect-one-ios.plist` served at `/collect-one-ios.html` in the mobile web workbench):

```sh
# Ad-hoc signed build for one-tap Safari install over HTTPS:
./iosApp/scripts/build-ipa.sh \
  --method ad-hoc \
  --team-id <APPLE_TEAM_ID> \
  --stage-base-url https://mobile.example.org

# Unsigned build (no Apple Developer certificate; sideload via AltStore, SideStore, Sideloadly, or Xcode):
./iosApp/scripts/build-ipa.sh --method unsigned
```

Output: `iosApp/build/outputs/ipa/collect-one.ipa` (staged automatically by the Firebase deploy scripts when present).

### Trigger and Download a CI Device `.ipa` (from Linux or macOS)

To build an unsigned real-device `.ipa` in GitHub Actions (`.github/workflows/ios-device-ipa.yml`) by pushing an `ios-device-*` tag, then watch and download the artifact:

```sh
# 1. Tag origin/wip/baobab (or --ref <git-ref>) and push to trigger CI:
./iosApp/scripts/trigger-device-ipa-build.sh

# 2. Watch the latest run (or pass a specific run ID / --tag) and download to iosApp/build/outputs/ipa/:
./iosApp/scripts/download-device-ipa.sh
```

## Push Notifications & Background Sync

`AppMobileSyncIos` (`shared/mobile/src/iosMain/`) bridges iOS push notifications and background tasks into the shared `SyncCoordinator`:

-   **Topic subscriptions (`IosPushTopicBridge`)**: When `FirebaseMessaging` is configured in the host app, assign an `IosPushTopicBridge` implementation to `AppMobileSyncIos.shared.topicBridge` at startup. `SurveyTopicSubscriptionManager` automatically subscribes downloaded surveys to `survey_<survey_id>_def` and `survey_<survey_id>_entities` and suppresses idle 3-second foreground polling. Without a bridge, the app automatically falls back to foreground polling.
-   **Silent push wakeups (`content-available: 1`)**: `AppDelegate.application(_:didReceiveRemoteNotification:fetchCompletionHandler:)` forwards the data payload (`survey_id`, `scope`, `record_version`) to `AppMobileSyncIos.shared.handleRemoteNotification`, which runs a scoped delta sync before invoking the UIKit completion handler.
-   **Opportunistic background refresh (`BGAppRefreshTask`)**: Registered for `org.openforis.collectone.sync.refresh` and forwarded to `AppMobileSyncIos.shared.runBackgroundCatchUp`.

## Google Sign-In

The app signs in with Google accounts through Firebase Authentication and sends
the signed-in user's Firebase ID token with every call to the server.

-   **Kotlin** (`shared/app/data/src/iosMain/`, `IosAuthBridge.kt`):
    `IosBridgedAuthClient` is the app's sign-in client. It calls the small
    `IosAuthBridge` interface, because the Firebase and Google Sign-In SDKs are
    Swift packages that Kotlin/Native can't call directly.
-   **Swift** (`iosApp/IosFirebaseAuthBridge.swift`): implements that interface
    with `GoogleSignIn` (the account picker) and `FirebaseAuth` (the session,
    kept between launches, and its ID tokens). `iOSApp.swift` registers it on
    `AppMobileSyncIos.shared.authBridge` at launch and passes the URL Google
    Sign-In returns through to it.

To turn it on:

1.  Register an iOS app in the Firebase project with the bundle ID
    `org.openforis.collectone.ios` and enable the Google sign-in provider.
2.  Supply its `GoogleService-Info.plist` as a local, gitignored
    `iosApp/iosApp/GoogleService-Info.plist`, and run `xcodegen generate` so
    the file is bundled with the app.
3.  Set the `GOOGLE_REVERSED_CLIENT_ID` build setting to the plist's
    `REVERSED_CLIENT_ID`, the URL scheme Google Sign-In returns to the app
    through. `scripts/build-ipa.sh` reads it from the plist; in Xcode, set it
    under the target's Build Settings or pass it to `xcodebuild` like the
    Mapbox token. Never commit it.

Without the plist, the app simulates sign-in as a sample user and sends no ID
token. That only works against a server that doesn't require accounts
(`AUTH_MODE=dev` without a passlist); any other server rejects the calls and
the app reports "Your session has expired. Sign in again."

The Kotlin side compiles for both iOS targets (see
[Checking the Kotlin side on Linux](#checking-the-kotlin-side-on-linux)).
`IosFirebaseAuthBridge.swift` hasn't been built yet: compile it on a Mac and
test a sign-in on a device or simulator before relying on it.

## Firebase Crashlytics (Optional)

`project.yml` adds `FirebaseCrashlytics` from `firebase-ios-sdk` and configures a conditional
`Upload Crashlytics dSYMs` post-build script. At launch, `iOSApp.swift` registers
`IosFirebaseCrashlyticsBridge` on `AppMobileSyncIos.shared.crashReporterBridge` and calls
`AppMobileSyncIos.shared.configureLogging`:

-   Supply a local, gitignored `iosApp/iosApp/GoogleService-Info.plist` (and regenerate
    `iosApp.xcodeproj` with `xcodegen generate` on macOS) to enable Crashlytics and dSYM uploads.
-   Collection is enabled in non-`DEBUG` builds when `GoogleService-Info.plist` is bundled, and
    degrades to a no-op when the plist is absent.

## Mapbox

Maps in the shared UI are drawn by `AppMap` from
[`../shared/map/`](../shared/map/). On iOS it renders with the Mapbox Maps SDK
for iOS, which XcodeGen adds as a Swift package (`project.yml`, pinned to the
same version as the Android SDK in `shared/map`).

### How it fits together

The SDK is a Swift API, and Kotlin/Native can only call C and Objective-C, so
the work is split:

-   **Kotlin** (`shared/map/src/iosMain/`): `PlatformMap.ios.kt` turns
    `MapContent` into Mapbox Style Specification JSON, applies changes as a
    diff, follows `MapCameraState`, and handles all gestures in Compose. It
    hosts the native view in a non-interactive `UIKitView`, so touches always
    go to Compose. SVG icons are rasterized to PNG with Skia.
-   **Swift** (`iosApp/AppMapboxView.swift`): implements the small Kotlin
    `MapboxIosView` interface (`MapboxIos.kt`). Each method passes JSON straight
    to one Mapbox call (`loadStyle`, `addSource`, `addLayer`, `addImage`,
    `setCamera`, `queryRenderedFeatures`) and logs failures instead of
    throwing. It also forwards taps on Mapbox's attribution button, which the
    Compose gesture layer would otherwise swallow.
-   **Registration**: `iOSApp.swift` sets
    `AppMapIos.shared.viewFactory = AppMapboxViewFactory()` at launch.
    The `AppMobile` framework exports `shared/map` so Swift can see these
    types (`shared/mobile/build.gradle.kts`).

If no factory is registered, or the factory returns `nil` because there is no
token, `AppMap` falls back to its preview renderer: the app still runs, just
without basemap imagery.

### Access token

The SDK needs a public access token (`pk.…`). `Info.plist` reads it into
`MBXAccessToken` from the `MAPBOX_ACCESS_TOKEN` build setting, which is empty in
`project.yml`. Supply it locally and never commit it, e.g.:

```sh
xcodebuild -scheme iosApp MAPBOX_ACCESS_TOKEN=pk.… build
```

or set `MAPBOX_ACCESS_TOKEN` under the target's Build Settings in Xcode.

### Checking the Kotlin side on Linux

Kotlin/Native can compile iOS klibs on Linux, which type-checks the Kotlin
renderer and its UIKit and Skia calls (it can't link the framework):

```sh
# From the repository root:
./gradlew :shared:map:compileKotlinIosSimulatorArm64 :shared:map:compileKotlinIosArm64
./gradlew -Pcollectone.ios=true :shared:app:compileKotlinIosSimulatorArm64 :shared:app:compileKotlinIosArm64
./gradlew -Pcollectone.ios=true :shared:mobile:compileKotlinIosSimulatorArm64 :shared:mobile:compileKotlinIosArm64
```

### Status and first run on a Mac

The Kotlin renderer compiles for both iOS targets. Nothing below has been run
yet:

1.  **Regenerate the Xcode project.** The committed
    `iosApp.xcodeproj/project.pbxproj` predates the Mapbox package and
    `AppMapboxView.swift`; run `xcodegen generate` and commit the result.
2.  **Compile the Swift.** `AppMapboxView.swift` targets the Mapbox Maps SDK
    for iOS v11 but hasn't been built. The APIs most likely to need small fixes
    are `MapboxMap.loadStyle(_:completion:)` (URL and JSON overloads),
    `QueriedRenderedFeature.layers`, and `ornaments.attributionButton`.
3.  **Link the framework.** `linkDebugFrameworkIosSimulatorArm64` should now
    export `shared/map`; check that Swift sees `AppMapIos`,
    `MapboxIosViewFactory`, and `MapboxIosView`. The first build after this
    change may need network access, so drop `--offline` if it fails.
4.  **See a map.** No screen in `MobileApp` uses `AppMap` yet, so a
    map only appears once one does. When it does, check that the basemap
    loads, Compose markers stay aligned while panning and zooming, feature
    taps are reported, and the attribution button opens Mapbox's dialog.
