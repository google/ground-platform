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

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/**
 * Fails when the Android release build can't be signed with the release key, so that the tasks that
 * package it never produce an unsigned or debug-signed release artifact.
 */
@DisableCachingByDefault(because = "Only checks settings")
abstract class ReleaseSigningCheck : DefaultTask() {
  /** Why the release build can't be signed, or absent when the release key is configured. */
  @get:Input @get:Optional abstract val problem: Property<String>

  @TaskAction
  fun check() {
    val reason = problem.orNull ?: return
    throw GradleException(
      "Cannot package the release build: $reason The ANDROID_RELEASE_* settings are Gradle " +
        "properties, environment variables, or local.properties entries (androidApp/README.md, " +
        "\"Signing a Release Build\"). For a build to sideload onto test devices, signed with " +
        "the debug key, run :androidApp:assembleInternal or :androidApp:bundleInternal."
    )
  }
}
