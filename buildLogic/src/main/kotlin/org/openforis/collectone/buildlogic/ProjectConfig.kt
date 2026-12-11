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

import org.gradle.api.JavaVersion
import org.gradle.api.Project
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

/**
 * Sets the module's Maven group from its parent's path (`org.openforis.collectone.shared.ui` for
 * `:shared:ui:testing`). Gradle and Kotlin identify a module by group and name, so the modules that
 * share a name (the `testing` fixtures of shared/ui, shared/app, and shared/web) need distinct
 * groups.
 */
internal fun Project.useModuleGroup() {
  group = "org.openforis.collectone" + path.substringBeforeLast(':').replace(':', '.')
}

/** The Android SDK levels and Java version of every Android module. */
internal object AndroidConfig {
  const val COMPILE_SDK = 35
  const val MIN_SDK = 24
  const val TARGET_SDK = 35
  val javaVersion: JavaVersion = JavaVersion.VERSION_17
  val jvmTarget: JvmTarget = JvmTarget.JVM_17
}

/** The JDK the server compiles and runs on. */
internal const val SERVER_JDK_VERSION = 21

/**
 * True when `-Pcollectone.serverOnly=true` (or `collectone.serverOnly=true` in `local.properties`)
 * restricts the build to `:shared:core` (JVM only) and `:server`.
 */
fun Project.isServerOnly(): Boolean = LocalSettings(this).get("collectone.serverOnly") == "true"

/**
 * True when `-Pcollectone.ios=true` enables the iOS Kotlin/Native targets (`iosArm64`,
 * `iosSimulatorArm64`) on mobile KMP modules.
 */
fun Project.isIosEnabled(): Boolean = providers.gradleProperty("collectone.ios").orNull == "true"

/**
 * Build number for client apps (mobile and web): read from `-PAPP_BUILD_NUMBER` / `-PBUILD_NUMBER`,
 * the corresponding environment variables, `GITHUB_RUN_NUMBER`, or the current git commit count
 * (`git rev-list --count HEAD`), falling back to `"1"` outside a git checkout.
 *
 * Passing an explicitly empty property (e.g. `-PAPP_BUILD_NUMBER=`) returns `""` so deterministic
 * screenshot builds can omit the build number.
 */
fun Project.appBuildNumber(): String {
  providers.gradleProperty("APP_BUILD_NUMBER").orNull?.let {
    return it.trim()
  }
  providers.gradleProperty("BUILD_NUMBER").orNull?.let {
    return it.trim()
  }
  providers.environmentVariable("APP_BUILD_NUMBER").orNull?.let {
    return it.trim()
  }
  providers.environmentVariable("BUILD_NUMBER").orNull?.let {
    return it.trim()
  }
  providers.environmentVariable("GITHUB_RUN_NUMBER").orNull?.let {
    return it.trim()
  }
  val gitCount = runCatching {
    providers
      .exec {
        workingDir = layout.settingsDirectory.asFile
        commandLine("git", "rev-list", "--count", "HEAD")
        isIgnoreExitValue = true
      }
      .standardOutput
      .asText
      .orNull
      ?.trim()
  }
    .getOrNull()
  return gitCount?.takeIf { it.isNotEmpty() && it.all(Char::isDigit) } ?: "1"
}

/**
 * Short git commit hash for client apps (used in dev/staging feedback diagnostics): read from
 * `-PAPP_COMMIT_HASH` / `-PGIT_COMMIT`, the corresponding environment variables, `GITHUB_SHA`, or
 * `git rev-parse --short HEAD`, falling back to `""` outside a git checkout.
 *
 * Passing an explicitly empty property (e.g. `-PAPP_COMMIT_HASH=`) returns `""`.
 */
fun Project.appCommitHash(): String {
  providers.gradleProperty("APP_COMMIT_HASH").orNull?.let {
    return normalizeCommitHash(it)
  }
  providers.gradleProperty("GIT_COMMIT").orNull?.let {
    return normalizeCommitHash(it)
  }
  providers.environmentVariable("APP_COMMIT_HASH").orNull?.let {
    return normalizeCommitHash(it)
  }
  providers.environmentVariable("GIT_COMMIT").orNull?.let {
    return normalizeCommitHash(it)
  }
  providers.environmentVariable("GITHUB_SHA").orNull?.let {
    return normalizeCommitHash(it)
  }
  val gitShortHash = runCatching {
    providers
      .exec {
        workingDir = layout.settingsDirectory.asFile
        commandLine("git", "rev-parse", "--short", "HEAD")
        isIgnoreExitValue = true
      }
      .standardOutput
      .asText
      .orNull
      ?.trim()
  }
    .getOrNull()
  return normalizeCommitHash(gitShortHash.orEmpty())
}

private fun normalizeCommitHash(raw: String): String {
  val trimmed = raw.trim()
  if (trimmed.isEmpty()) return ""
  return if (
    trimmed.length > 12 && trimmed.all { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' }
  ) {
    trimmed.take(9).lowercase()
  } else {
    trimmed
  }
}
