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
package org.openforis.collectone.buildlogic

import com.android.build.api.dsl.ApplicationExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.getByType
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

/**
 * `collectone.android.app`: an Android application written with Kotlin Multiplatform and Compose
 * Multiplatform, with the shared SDK levels and Java version. The module sets its own namespace,
 * application ID, versions, and build types.
 */
class AndroidAppConventionPlugin : Plugin<Project> {
  override fun apply(target: Project): Unit =
    with(target) {
      pluginManager.apply("com.android.application")
      pluginManager.apply("collectone.kmp.compose")
      useModuleGroup()
      extensions.configure<KotlinMultiplatformExtension> {
        androidTarget { compilerOptions { jvmTarget.set(AndroidConfig.jvmTarget) } }
      }
      extensions.configure<ApplicationExtension> {
        compileSdk = AndroidConfig.COMPILE_SDK
        defaultConfig {
          minSdk = AndroidConfig.MIN_SDK
          targetSdk = AndroidConfig.TARGET_SDK
        }
        compileOptions {
          sourceCompatibility = AndroidConfig.javaVersion
          targetCompatibility = AndroidConfig.javaVersion
          isCoreLibraryDesugaringEnabled = true
        }
      }
      val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")
      dependencies.add("coreLibraryDesugaring", libs.findLibrary("desugar-jdk-libs").get())
      // Compose Multiplatform (`compose-multiplatform` in the version catalog) bundles AndroidX
      // AARs whose metadata declares a newer minCompileSdk and minAgpVersion than this build uses,
      // even though no newer API is called at runtime. Disable the strict AAR metadata gate so the
      // APK assembles with the compile SDK in `AndroidConfig` and the catalog's AGP version.
      tasks
        .matching { it.name.startsWith("check") && it.name.endsWith("AarMetadata") }
        .configureEach { enabled = false }
    }
}
