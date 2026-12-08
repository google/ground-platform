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
package org.openforis.collectone.app

import com.lemonappdev.konsist.api.Konsist
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Enforces a dedicated `LongParameterList` threshold for `@Composable` functions across all
 * production source sets. Detekt's `LongParameterList` ignores `@Composable` because its default
 * threshold (8) is tuned for plain functions; this guardrail caps `@Composable` functions at
 * [MAX_REQUIRED_PARAMETERS] non-default parameters so screens and panels group state and callbacks
 * into state-holder and actions types instead of accumulating flat parameter lists.
 */
class ComposableParameterCountGuardrailTest {
  @Test
  fun composablesHaveAtMostTwelveRequiredParameters() {
    val root = repoRoot()
    val mainDirs = SCAN_ROOTS.flatMap { top ->
      val dir = File(root, top)
      if (!dir.isDirectory) {
        emptyList()
      } else {
        dir
          .walkTopDown()
          .filter { it.isDirectory && it.name == "kotlin" }
          .filter { it.parentFile?.name?.endsWith("Main") == true }
          .filter { "build" !in it.relativeTo(root).path.split(File.separatorChar) }
          .map { it.relativeTo(root).path }
          .toList()
      }
    }

    assertTrue(mainDirs.isNotEmpty(), "Expected at least one production Kotlin source directory")

    val violations =
      mainDirs
        .flatMap { relDir ->
          val composableFiles =
            File(root, relDir)
              .walkTopDown()
              .filter { it.isFile && it.extension == "kt" && "@Composable" in it.readText() }
              .map { it.relativeTo(root).path }
              .toList()
          if (composableFiles.isEmpty()) {
            emptyList()
          } else {
            Konsist.scopeFromFiles(composableFiles)
              .functions(includeNested = true, includeLocal = false)
              .filter { fn -> fn.hasAnnotationWithName("Composable") }
              .mapNotNull { fn ->
                val requiredParams = fn.parameters.count { !it.hasDefaultValue() }
                if (requiredParams > MAX_REQUIRED_PARAMETERS) {
                  val relPath = File(fn.path).relativeTo(root).path
                  "$relPath: ${fn.name} has $requiredParams non-default parameters (max $MAX_REQUIRED_PARAMETERS)"
                } else {
                  null
                }
              }
          }
        }
        .sorted()

    assertTrue(
      violations.isEmpty(),
      "Found @Composable function(s) exceeding $MAX_REQUIRED_PARAMETERS non-default parameters. " +
        "Group related state/callbacks into state-holder or actions classes:\n" +
        violations.joinToString("\n"),
    )
  }

  private fun repoRoot(): File {
    var dir: File? = File(System.getProperty("user.dir")).absoluteFile
    while (dir != null) {
      if (File(dir, "settings.gradle.kts").isFile) return dir
      dir = dir.parentFile
    }
    error("Could not locate repository root from ${System.getProperty("user.dir")}")
  }

  private companion object {
    private const val MAX_REQUIRED_PARAMETERS = 12
    private val SCAN_ROOTS =
      listOf("shared", "webApp", "mobileWebApp", "androidApp", "balloonFormApp")
  }
}
