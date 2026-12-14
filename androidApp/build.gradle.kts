/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License
 * is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express
 * or implied. See the License for the specific language governing permissions and limitations under
 * the License.
 */
// Placeholder Android application build script wrapping `:shared:mobile`.
import java.util.Properties
import org.openforis.collectone.buildlogic.ReleaseSigningCheck
import org.openforis.collectone.buildlogic.appBuildNumber

plugins {
  id("collectone.android.app")
  id("collectone.detekt")
}

// Apply Google Services and Crashlytics Gradle plugins (for ProGuard/R8 mapping uploads) only when
// a local or CI-supplied google-services.json is present, keeping the public repository buildable
// without committed Firebase credentials.
if (file("google-services.json").exists()) {
  apply(plugin = "com.google.gms.google-services")
  apply(plugin = "com.google.firebase.crashlytics")
}

kotlin {
  sourceSets {
    val androidMain by getting {
      dependencies {
        implementation(libs.androidx.activity.compose)
        implementation(libs.androidx.credentials)
        implementation(libs.androidx.credentials.play.services.auth)
        implementation(libs.androidx.lifecycle.process)
        implementation(libs.androidx.work.runtime.ktx)
        implementation(libs.firebase.auth)
        implementation(libs.firebase.crashlytics)
        implementation(libs.firebase.messaging)
        implementation(libs.google.identity.googleid)
        implementation(libs.kotlinx.coroutines.play.services)
        implementation(libs.mapbox.android)
      }
    }
    // JVM unit tests of the app's own logic (./gradlew :androidApp:testDebugUnitTest).
    val androidUnitTest by getting { dependencies { implementation(kotlin("test")) } }
    val commonMain by getting {
      dependencies {
        implementation(projects.shared.mobile)
        implementation(libs.compose.runtime)
        implementation(libs.compose.foundation)
        implementation(libs.compose.material3)
        implementation(libs.compose.ui)
      }
    }
  }
}

// The repository root's local.properties, then this module's own (whose values win).
val localProperties =
  Properties().apply {
    for (dir in listOf(layout.settingsDirectory, layout.projectDirectory)) {
      providers.fileContents(dir.file("local.properties")).asText.orNull?.let { load(it.reader()) }
    }
  }

val mapboxAccessToken =
  (providers.gradleProperty("MAPBOX_ACCESS_TOKEN").orNull
      ?: providers.gradleProperty("mapbox.access.token").orNull
      ?: providers.environmentVariable("MAPBOX_ACCESS_TOKEN").orNull
      ?: localProperties.getProperty("MAPBOX_ACCESS_TOKEN")
      ?: localProperties.getProperty("mapbox.access.token")
      ?: "")
    .trim()

// Base URL of the Collect One server (server/) the app syncs from, e.g.
// http://10.0.2.2:8080 for a service running on the emulator's host. A Gradle property or the
// environment overrides local.properties. Empty: the app shows setup instructions instead of
// starting.
val userDataServiceUrl =
  (providers.gradleProperty("USER_DATA_SERVICE_URL").orNull
      ?: providers.environmentVariable("USER_DATA_SERVICE_URL").orNull
      ?: localProperties.getProperty("USER_DATA_SERVICE_URL")
      ?: "")
    .trim()

// Firebase web app config JSON (`FIREBASE_WEB_CONFIG`), read from Gradle properties, the
// environment, or `local.properties` so no `google-services.json` or API keys are committed to the
// repository. When present, `MobileSyncRuntime` initializes `FirebaseApp` at startup so FCM topic
// subscriptions (`survey_<id>_def`, `survey_<id>_entities`) are active; when absent or `"none"`,
// the app falls back to foreground polling.
val firebaseWebConfig =
  (providers.gradleProperty("FIREBASE_WEB_CONFIG").orNull
      ?: providers.environmentVariable("FIREBASE_WEB_CONFIG").orNull
      ?: localProperties.getProperty("FIREBASE_WEB_CONFIG")
      ?: "")
    .trim()
    .let { if (it == "none") "" else it }

// OAuth 2.0 web client ID of the Firebase project (`GOOGLE_WEB_CLIENT_ID`), the audience of the
// Google ID tokens Sign in with Google issues. With it and `FIREBASE_WEB_CONFIG`, or with a local
// `google-services.json` (which provides both), the app signs in with Firebase Authentication;
// otherwise it simulates sign-in as a sample user.
val googleWebClientId =
  (providers.gradleProperty("GOOGLE_WEB_CLIENT_ID").orNull
      ?: providers.environmentVariable("GOOGLE_WEB_CLIENT_ID").orNull
      ?: localProperties.getProperty("GOOGLE_WEB_CLIENT_ID")
      ?: "")
    .trim()

val appEnvironment =
  (providers.gradleProperty("APP_ENV").orNull
      ?: providers.gradleProperty("COLLECT_ONE_ENV").orNull
      ?: providers.environmentVariable("APP_ENV").orNull
      ?: providers.environmentVariable("COLLECT_ONE_ENV").orNull
      ?: localProperties.getProperty("APP_ENV")
      ?: localProperties.getProperty("COLLECT_ONE_ENV")
      ?: "")
    .trim()

val appVersionName =
  (providers.gradleProperty("APP_VERSION").orNull
      ?: providers.environmentVariable("APP_VERSION").orNull
      ?: project.version.toString())
    .trim()

val appBuildNumberValue = appBuildNumber()

val appVersionCodeValue =
  (providers.gradleProperty("ANDROID_VERSION_CODE").orNull
      ?: providers.environmentVariable("ANDROID_VERSION_CODE").orNull
      ?: appBuildNumberValue)
    .trim()
    .toIntOrNull()
    ?.takeIf { it > 0 } ?: 1

val debugKeystoreFile =
  (providers.gradleProperty("ANDROID_DEBUG_KEYSTORE_FILE").orNull
      ?: providers.environmentVariable("ANDROID_DEBUG_KEYSTORE_FILE").orNull
      ?: "")
    .trim()
    .takeIf { it.isNotEmpty() }
    ?.let { layout.settingsDirectory.file(it).asFile }

val crashlyticsEnabled =
  (providers.gradleProperty("CRASHLYTICS_ENABLED").orNull
      ?: providers.environmentVariable("CRASHLYTICS_ENABLED").orNull
      ?: localProperties.getProperty("CRASHLYTICS_ENABLED")
      ?: "")
    .trim()

// Signing settings of the release build: a Gradle property or the environment overrides
// local.properties. The keystore and its passwords are never committed.
class ReleaseSigningSettings(
  val storeFile: File,
  val storePassword: String,
  val keyAlias: String,
  val keyPassword: String,
)

class ReleaseSigning(val config: ReleaseSigningSettings?, val problem: String?)

fun releaseSigningSetting(name: String): String =
  (providers.gradleProperty(name).orNull
      ?: providers.environmentVariable(name).orNull
      ?: localProperties.getProperty(name)
      ?: "")
    .trim()

fun readReleaseSigning(): ReleaseSigning {
  val names =
    listOf(
      "ANDROID_RELEASE_KEYSTORE_FILE",
      "ANDROID_RELEASE_KEYSTORE_PASSWORD",
      "ANDROID_RELEASE_KEY_ALIAS",
      "ANDROID_RELEASE_KEY_PASSWORD",
    )
  val values = names.associateWith(::releaseSigningSetting)
  val missing = names.filter { values.getValue(it).isEmpty() }
  if (missing.isNotEmpty()) {
    return ReleaseSigning(
      config = null,
      problem = "release signing is not configured (missing ${missing.joinToString()}).",
    )
  }
  // A relative keystore path is resolved against the repository root.
  val storeFile = layout.settingsDirectory.file(values.getValue(names[0])).asFile
  val debugStoreFile = android.signingConfigs.getByName("debug").storeFile
  val problem =
    when {
      !storeFile.isFile -> "the keystore ANDROID_RELEASE_KEYSTORE_FILE names does not exist."
      storeFile.canonicalFile == debugStoreFile?.canonicalFile ->
        "ANDROID_RELEASE_KEYSTORE_FILE names the Android debug keystore."
      else -> null
    }
  val config =
    ReleaseSigningSettings(
      storeFile = storeFile,
      storePassword = values.getValue(names[1]),
      keyAlias = values.getValue(names[2]),
      keyPassword = values.getValue(names[3]),
    )
  return ReleaseSigning(config = config.takeIf { problem == null }, problem = problem)
}

val releaseSigning = readReleaseSigning()

android {
  namespace = "org.openforis.collectone.android"
  defaultConfig {
    applicationId = "org.openforis.collectone.android"
    versionCode = appVersionCodeValue
    versionName = appVersionName
    manifestPlaceholders["appLabel"] = "Open Foris Ground"
    resValue("string", "mapbox_access_token", mapboxAccessToken)
    resValue("string", "user_data_service_url", userDataServiceUrl)
    resValue("string", "app_environment", appEnvironment)
    resValue("string", "app_version_name", appVersionName)
    resValue("string", "app_version_code", appVersionCodeValue.toString())
    resValue("string", "crashlytics_enabled", crashlyticsEnabled)
    resValue("string", "google_web_client_id", googleWebClientId)
    resValue(
      "string",
      "firebase_web_config",
      firebaseWebConfig.replace("\\", "\\\\").replace("\"", "\\\""),
    )
  }
  signingConfigs {
    getByName("debug") { debugKeystoreFile?.let { storeFile = it } }
    // Only exists when all four ANDROID_RELEASE_* settings are present; there is no default.
    releaseSigning.config?.let { settings ->
      create("release") {
        storeFile = settings.storeFile
        storePassword = settings.storePassword
        keyAlias = settings.keyAlias
        keyPassword = settings.keyPassword
      }
    }
  }
  buildTypes {
    debug {
      // Lets debug builds reach a local user data service over plain HTTP.
      manifestPlaceholders["usesCleartextTraffic"] = "true"
    }
    release {
      manifestPlaceholders["usesCleartextTraffic"] = "false"
      // The release key, or none: release artifacts are never signed with the debug key. Without
      // the ANDROID_RELEASE_* settings the release packaging tasks fail (see the check below).
      signingConfig = signingConfigs.findByName("release")
    }
    // The release build signed with the debug key, to sideload onto test devices: not for an app
    // store. It keeps the release application ID, because Sign in with Google and the Firebase
    // configuration are registered for that ID and the debug key's fingerprint, so it replaces an
    // installed debug build and can't be installed next to a release build.
    create("internal") {
      initWith(getByName("release"))
      signingConfig = signingConfigs.getByName("debug")
      versionNameSuffix = "-internal"
      manifestPlaceholders["appLabel"] = "Open Foris Ground (internal)"
      // Library modules have only debug and release variants.
      matchingFallbacks += "release"
    }
  }
}

// Fails a build that would package a release artifact without the release key. Compiling and
// unit-testing the release variant need no key.
val checkReleaseSigning by
  tasks.registering(ReleaseSigningCheck::class) {
    description = "Fails unless the release signing settings are present."
    releaseSigning.problem?.let { problem.set(it) }
  }
val releasePackagingTasks =
  setOf(
    "assembleRelease",
    "bundleRelease",
    "installRelease",
    "packageRelease",
    "packageReleaseBundle",
    "packageReleaseUniversalApk",
    "signReleaseBundle",
  )

tasks.matching { it.name in releasePackagingTasks }.configureEach { dependsOn(checkReleaseSigning) }
