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

val crashlyticsEnabled =
  (providers.gradleProperty("CRASHLYTICS_ENABLED").orNull
      ?: providers.environmentVariable("CRASHLYTICS_ENABLED").orNull
      ?: localProperties.getProperty("CRASHLYTICS_ENABLED")
      ?: "")
    .trim()

android {
  namespace = "org.openforis.collectone.android"
  defaultConfig {
    applicationId = "org.openforis.collectone.android"
    versionCode = appBuildNumberValue.toIntOrNull()?.takeIf { it > 0 } ?: 1
    versionName = appVersionName
    resValue("string", "mapbox_access_token", mapboxAccessToken)
    resValue("string", "user_data_service_url", userDataServiceUrl)
    resValue("string", "app_environment", appEnvironment)
    resValue("string", "app_version_name", appVersionName)
    resValue("string", "crashlytics_enabled", crashlyticsEnabled)
    resValue("string", "google_web_client_id", googleWebClientId)
    resValue(
      "string",
      "firebase_web_config",
      firebaseWebConfig.replace("\\", "\\\\").replace("\"", "\\\""),
    )
  }
  buildTypes {
    debug {
      // Lets debug builds reach a local user data service over plain HTTP.
      manifestPlaceholders["usesCleartextTraffic"] = "true"
    }
    release {
      manifestPlaceholders["usesCleartextTraffic"] = "false"
      // Sign release bundles with the standard debug key, until there's a production keystore, so
      // the .aab can be
      // installed via bundletool or shared internally without a production keystore.
      signingConfig = signingConfigs.getByName("debug")
    }
  }
}
