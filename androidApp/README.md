<!--
  Copyright 2026 The Collect One Authors.

  Licensed under the Apache License, Version 2.0 (the 'License');
  you may not use this file except in compliance with the License.
  You may obtain a copy of the License at

      https://www.apache.org/licenses/LICENSE-2.0

  Unless required by applicable law or agreed to in writing, software
  distributed under the License is distributed on an 'AS IS' BASIS,
  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
  See the License for the specific language governing permissions and
  limitations under the License.
-->

# Collect One Android Application

This directory is the runnable Android application entry point (`APK` / `AAB`)
for Collect One.

## Architecture

`androidApp` is intentionally a thin platform wrapper. All application UI,
screens, navigation, ViewModels, and offline data collection logic live in shared
KMP modules ([`../shared/mobile/`](../shared/mobile/),
[`../shared/app/`](../shared/app/), and [`../shared/map/`](../shared/map/)) so
that `androidApp` and [`../iosApp/`](../iosApp/) deliver consistent behavior.

## Contents

-   **`src/androidMain/AndroidManifest.xml`**: Android application manifest,
    permissions (`INTERNET`, location, `CAMERA`, `RECORD_AUDIO`), theme
    (`Theme.Material.Light.NoActionBar`), adaptive launcher icon
    configuration, and the `FileProvider` (`res/xml/media_capture_paths.xml`)
    that shares the temporary capture file with the camera app.
-   **`src/androidMain/kotlin/org/openforis/collectone/android/MainActivity.kt`**:
    Android `ComponentActivity` that enables edge-to-edge rendering, wires
    system back navigation, and mounts `MobileScreenHost` inside `AppTheme`.
-   **`src/androidMain/kotlin/org/openforis/collectone/android/AndroidGeoLocationSource.kt`**:
    the device location for location questions, from the platform
    `LocationManager` without Google Play Services: GPS for precise fixes and
    the network provider for a quick rough fix, keeping the better and fresher
    one (`LocationFixSelector`). It listens only while a location question is
    on screen and the app is visible. `MainActivity` asks for the location
    permission when the first location question opens, not at launch, and
    explains why first (`LocationPermissionRationaleDialog` in `shared/mobile`)
    if the user denied it before. Google's fused location provider would be
    faster but needs Play Services; it could be added later as an optional
    build variant behind the same `GeoLocationSource` interface.
-   **Media capture** (`AndroidMediaCaptureHost` in
    `shared/app/ui-common/src/androidMain`, attached by `MainActivity`): photo,
    video, and audio questions capture real media. Photos and video use the
    system camera app, writing into a capture file in the app's files
    directory (`media_capture/`);
    audio uses an in-app recorder (`MediaRecorder`, AAC in MPEG-4) with a
    recording dialog; **Choose from device** opens the system photo picker for
    images and video and the document picker for everything else. The camera
    or microphone permission is asked for when the first such capture starts,
    with a rationale after a denial, and a permission that is turned off for
    good is reported with a pointer to the device settings. Photos larger than
    the question's `max-pixels` are downscaled and re-encoded as upright JPEG;
    others are attached as captured. Media is never loaded into memory
    whole: a capture file is the attachment's content
    (`FileMediaContent`), and a picked file is copied into one. A capture
    file is deleted when its answer is replaced or removed or its form is
    closed without submitting, and leftovers when the app next starts; on
    submission it moves into the device's submission media store (see
    [Local Data Store Design](../docs/technical/client/local-data-store.md#submission-media)),
    which keeps it across restarts. Nothing uploads media to the server
    yet. The front or rear
    camera is requested from the camera app with the extras common camera
    apps honor; Android has no documented way to choose another app's camera,
    so some camera apps open on their own default. See
    [Verifying media capture on a device](#verifying-media-capture-on-a-device).
-   **`src/androidMain/kotlin/org/openforis/collectone/android/MobileSyncRuntime.kt`**,
    **`CollectOneFirebaseMessagingService.kt`**, and **`ScopedSyncWorker.kt`**:
    Process-wide `AppDataHolder` wiring, Firebase Cloud Messaging (FCM) topic
    subscription delegate (`survey_<survey_id>_def` and
    `survey_<survey_id>_entities`), and WorkManager background catch-up worker.
-   **`src/androidMain/res/`**: Collect One Cloud-Acacia adaptive launcher icon
    vector drawables and mipmap resources.

## Configuring the Mapbox Access Token

Maps in the mobile UI are rendered by `AppMap` from
[`../shared/map/`](../shared/map/) using the Mapbox Maps SDK for Android, and
place search uses the Mapbox Geocoding API when a public access token (`pk.…`)
is present. Without a token, `AppMap` falls back to its built-in preview
renderer (`PreviewMap`).

Keep your Mapbox token in a local `local.properties` file (either
`androidApp/local.properties` or `../local.properties`), which is listed in
[`.gitignore`](../.gitignore) and never committed to source control:

```properties
sdk.dir=/path/to/Android/Sdk
MAPBOX_ACCESS_TOKEN=pk.your_mapbox_public_token_here
```

`build.gradle.kts` resolves the token in the following order and injects it as
`@string/mapbox_access_token` at build time:

-   `MAPBOX_ACCESS_TOKEN` or `mapbox.access.token` in `local.properties` (or
    `../local.properties`)
-   `-PMAPBOX_ACCESS_TOKEN=pk.…` or `-Pmapbox.access.token=pk.…` Gradle
    project property
-   `MAPBOX_ACCESS_TOKEN` environment variable

## Connecting to the Server

The app loads surveys, organizations, and data from the
[Collect One server](../server/README.md) and doesn't start
without one: it shows setup instructions instead. Set the service URL at build
time (first match wins):

-   `-PUSER_DATA_SERVICE_URL=…` Gradle project property
-   `USER_DATA_SERVICE_URL` environment variable
-   `USER_DATA_SERVICE_URL` in `local.properties` (or `../local.properties`)

For a service running on your machine (`./gradlew :server:run` from
the repository root), the Android emulator reaches the host at
`10.0.2.2`:

```properties
USER_DATA_SERVICE_URL=http://10.0.2.2:8080
```

On a physical device, use your machine's LAN address, or forward the port with
`adb reverse tcp:8080 tcp:8080` and use `http://localhost:8080`. Debug builds
allow plain `http://` URLs; release builds require `https://`, such as a Cloud
Run deployment.

## Configuring Google Sign-In

The app signs in with Google accounts through Firebase Authentication, and sends
the signed-in user's Firebase ID token with every call to the server.

Register an Android app in the Firebase project with the application ID
`org.openforis.collectone.android` and the SHA-1 fingerprint of the key that
signs the build: Sign in with Google rejects builds whose application ID and
signing key aren't registered. Then give the build that app's configuration in
one of two ways:

-   **`androidApp/google-services.json`** (simplest): download it from the
    Firebase console and place it there. It is gitignored, and provides both
    the Firebase configuration and the OAuth web client ID.
-   **Build properties**: `FIREBASE_WEB_CONFIG` (see
    [Configuring Firebase Cloud Messaging](#configuring-firebase-cloud-messaging-optional))
    with the Android app's `appId` and `apiKey`, plus `GOOGLE_WEB_CLIENT_ID`,
    the OAuth 2.0 web client ID of the same project (Google Cloud console →
    APIs & Services → Credentials → "Web client (auto created by Google
    Service)"), the audience of the Google ID tokens. Set it like the service
    URL: a `-PGOOGLE_WEB_CLIENT_ID=…` Gradle property, the
    `GOOGLE_WEB_CLIENT_ID` environment variable, or `local.properties`. When
    set, it takes precedence over the one in `google-services.json`.

```properties
GOOGLE_WEB_CLIENT_ID=1234567890-abcdefghijklmnop.apps.googleusercontent.com
```

To print the SHA-1 fingerprint of the debug key, which also signs release
bundles until there's a production keystore:

```sh
./gradlew :androidApp:signingReport
```

Without either, the app simulates sign-in as a sample user and sends no ID
token. That only works against a server that
doesn't require accounts (`AUTH_MODE=dev` without a passlist); any other server
rejects the calls and the app reports "Your session has expired. Sign in
again."

## Configuring Firebase Cloud Messaging (Optional)

When Firebase is configured, the mobile app subscribes to two FCM topics per
downloaded survey (`survey_<survey_id>_def` and `survey_<survey_id>_entities`)
and suppresses idle 3-second foreground polling, relying on silent FCM data
tickles (plus foreground resume and connectivity-restore catch-up) to fetch
scoped deltas. When Firebase is not configured, the app automatically falls back
to foreground polling.

To keep the repository free of committed `google-services.json` files or API
keys, pass `FIREBASE_WEB_CONFIG` (the same JSON object used by `webApp` and
`mobileWebApp`, containing `projectId`, `appId`, `apiKey`, and
`messagingSenderId`) via `local.properties`, a `-PFIREBASE_WEB_CONFIG=…` Gradle
property, or the `FIREBASE_WEB_CONFIG` environment variable:

```properties
FIREBASE_WEB_CONFIG={"projectId":"your-firebase-project","appId":"1:1234567890:android:abcdef","apiKey":"your-api-key","messagingSenderId":"1234567890"}
```

`MobileSyncRuntime` initializes `FirebaseApp` at startup from this configuration
whenever no default `FirebaseApp` is already initialized.

## Firebase Crashlytics (Optional)

`androidApp` includes the Firebase Crashlytics SDK and wires `FirebaseCrashlyticsReporter` into
Kermit (`configureAppLogging`) so `Info`/`Warn` logs become secret-redacted breadcrumbs and
`Error`/`Assert` logs are reported as non-fatal exceptions alongside fatal crashes:

-   Collection is enabled automatically in release builds when Firebase is configured (either via
    `FIREBASE_WEB_CONFIG` or a local, gitignored `androidApp/google-services.json`), and disabled
    in debuggable builds unless overridden with `-PCRASHLYTICS_ENABLED=true` (or
    `CRASHLYTICS_ENABLED=true` in `local.properties`).
-   When a local or CI-supplied `androidApp/google-services.json` is present,
    `androidApp/build.gradle.kts` automatically applies `com.google.gms.google-services` and
    `com.google.firebase.crashlytics` so ProGuard/R8 mapping files are uploaded on release builds.

## Building and Installing

Run Gradle commands from the repository root:

### Build a Debug APK

```sh
./gradlew :androidApp:assembleDebug
```

Output: `androidApp/build/outputs/apk/debug/androidApp-debug.apk`

To install directly onto a connected Android device or running emulator:

```sh
./gradlew :androidApp:installDebug
```

### Build Android App Bundles (`.aab`)

```sh
# Debug app bundle
./gradlew :androidApp:bundleDebug

# Release app bundle (signed with debug key for internal testing)
./gradlew :androidApp:bundleRelease
```

Outputs:

-   `build/outputs/bundle/debug/androidApp-debug.aab`
-   `build/outputs/bundle/release/androidApp-release.aab`

## Verifying media capture on a device

Media capture depends on the device's camera app, pickers, and permission
dialogs, which unit tests can't exercise. After changing it, check on a real
device (the same list applies to the iOS app):

-   **Photo**: capture with the rear camera; a `new-front` question opens the
    front camera; a question with `max-pixels` attaches a photo whose long
    edge is at most that, upright, whichever way the device was held.
-   **Video**: record a clip; the attachment shows its duration and size.
-   **Audio**: record, watch the timer run, **Stop**; the attachment plays.
    **Cancel** and the Back button attach nothing.
-   **Choose from device**: pick a photo, a video, an audio file, and a
    generic file (for a `file` question); a file of the wrong type is
    rejected with a message.
-   **Cancel**: back out of the camera and of each picker; the question keeps
    its previous answer and shows no error.
-   **Permissions**: deny the camera, then the microphone; the question shows
    why it can't capture. Capture again and accept the rationale. Deny for
    good and confirm the message points to the device settings; grant the
    permission there and capture again.
-   **Rotation**: rotate the device while the camera is open; the photo is
    still attached on return.
-   **Kept on the device**: capture a photo and a long video, submit, and
    confirm with the device file explorer that
    `files/submission_media/<submission ID>/` holds both files and a
    `manifest.json`, and that `files/media_capture/` is empty. Restart the
    app and confirm they are still there. Capture, then close the form
    without submitting: `files/media_capture/` is empty again. Media isn't
    uploaded yet, so it doesn't appear in the web console.
-   **Long video**: record several minutes of video and submit; the app
    stays responsive and doesn't run out of memory.
