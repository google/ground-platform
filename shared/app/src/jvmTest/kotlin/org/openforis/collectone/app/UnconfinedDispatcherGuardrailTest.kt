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

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Ensures production `src/commonMain/kotlin/` source files across the repository do not use
 * `Dispatchers.Unconfined` outside the tracked legacy allowlist. Platform-specific `actual`
 * implementations (`AppDispatcher` and `ViewModelScope` in `jvmMain`/`wasmJsMain`) are outside
 * `commonMain` scope by design.
 *
 * Complements `style.ForbiddenMethodCall` in `buildLogic/detekt.yml`, which requires type
 * resolution and is skipped by syntax-only `./gradlew detekt`.
 *
 * The allowlist is shrink-only: migrating a legacy site must also remove its entry so
 * `Dispatchers.Unconfined` cannot quietly return.
 */
class UnconfinedDispatcherGuardrailTest {
  private val projectRoot: File =
    generateSequence(File("").absoluteFile) { it.parentFile }
      .first { File(it, "settings.gradle.kts").exists() }

  private fun commonMainFiles(): List<File> =
    projectRoot
      .walkTopDown()
      .onEnter { dir -> dir.name !in IGNORED_DIRS && dir.name !in TEST_SUPPORT_MODULES }
      .filter { file ->
        if (!file.isFile || file.extension != "kt") return@filter false
        if (file.name.contains("Test")) return@filter false
        val rel = file.relativeTo(projectRoot).invariantSeparatorsPath
        COMMON_MAIN_PATH.containsMatchIn(rel)
      }
      .sortedBy { it.invariantSeparatorsPath }
      .toList()

  private fun filesUsingUnconfined(): Set<String> =
    commonMainFiles()
      .filter { file -> UNCONFINED_DISPATCHER.containsMatchIn(stripComments(file.readText())) }
      .map { it.relativeTo(projectRoot).invariantSeparatorsPath }
      .toSet()

  @Test
  fun scopeFindsCommonMainSources() {
    val files = commonMainFiles()
    assertTrue(files.isNotEmpty(), "No commonMain Kotlin files found under $projectRoot")
    val paths = files.map { it.relativeTo(projectRoot).invariantSeparatorsPath }
    assertTrue(
      paths.any { it.startsWith("shared/app/") },
      "Expected shared/app commonMain files in scope",
    )
    assertTrue(
      paths.any { it.startsWith("shared/web/") },
      "Expected shared/web commonMain files in scope",
    )
    assertTrue(
      paths.any { it.startsWith("balloonFormApp/") },
      "Expected balloonFormApp commonMain files in scope",
    )
  }

  @Test
  fun commonMainDoesNotUseUnconfinedDispatcher() {
    val unexpected = (filesUsingUnconfined() - allowlist).sorted()
    assertEquals(
      emptyList(),
      unexpected,
      "Do not introduce Dispatchers.Unconfined in commonMain; inject AppDispatcher or " +
        "ViewModelDispatcher instead:\n" +
        unexpected.joinToString("\n"),
    )
  }

  @Test
  fun allowlistHasNoStaleEntries() {
    val stale = (allowlist - filesUsingUnconfined()).sorted()
    assertEquals(
      emptyList(),
      stale,
      "Remove migrated entries from UnconfinedDispatcherGuardrailTest allowlist:\n" +
        stale.joinToString("\n"),
    )
  }

  /** Legacy `commonMain` sites still defaulting to `Dispatchers.Unconfined`. Shrink-only. */
  private val allowlist: Set<String> =
    setOf(
      "balloonFormApp/src/commonMain/kotlin/org/openforis/collectone/balloon/BalloonFormViewModel.kt",
      "shared/web/domain/src/commonMain/kotlin/org/openforis/collectone/web/domain/usecase/DraftSamplePlotGenerator.kt",
      "shared/web/organization/src/commonMain/kotlin/org/openforis/collectone/web/data/repository/InMemoryOpenOrganizationRepository.kt",
      "shared/web/surveyeditor/src/commonMain/kotlin/org/openforis/collectone/web/data/repository/InMemorySurveyDraftEditingRepository.kt",
    )

  private companion object {
    val IGNORED_DIRS = setOf(".git", ".gradle", ".idea", ".kotlin", "build", "node_modules")

    val TEST_SUPPORT_MODULES = setOf("testing", "ui-testing")

    val COMMON_MAIN_PATH = Regex("""(^|/)src/commonMain/kotlin/""")

    val UNCONFINED_DISPATCHER = Regex("""\bDispatchers\s*\.\s*Unconfined\b""")

    fun stripComments(source: String): String {
      val out = StringBuilder(source.length)
      var i = 0
      while (i < source.length) {
        when {
          source.startsWith("\"\"\"", i) -> i = copyRawString(source, i, out)
          source[i] == '"' -> i = copyQuotedString(source, i, out)
          source[i] == '\'' -> i = copyCharLiteral(source, i, out)
          source.startsWith("//", i) -> i = skipLineComment(source, i)
          source.startsWith("/*", i) -> {
            out.append(' ')
            i = skipBlockComment(source, i)
          }
          else -> {
            out.append(source[i])
            i++
          }
        }
      }
      return out.toString()
    }

    private fun skipLineComment(source: String, start: Int): Int {
      val newline = source.indexOf('\n', start + 2)
      return if (newline == -1) source.length else newline
    }

    private fun skipBlockComment(source: String, start: Int): Int {
      var depth = 1
      var i = start + 2
      while (i < source.length && depth > 0) {
        when {
          source.startsWith("/*", i) -> {
            depth++
            i += 2
          }
          source.startsWith("*/", i) -> {
            depth--
            i += 2
          }
          else -> i++
        }
      }
      return i
    }

    private fun copyQuotedString(source: String, start: Int, out: StringBuilder): Int {
      out.append('"')
      var i = start + 1
      while (i < source.length) {
        val ch = source[i]
        out.append(ch)
        if (ch == '\\' && i + 1 < source.length) {
          out.append(source[i + 1])
          i += 2
        } else {
          i++
          if (ch == '"') break
        }
      }
      return i
    }

    private fun copyCharLiteral(source: String, start: Int, out: StringBuilder): Int {
      val end =
        if (start + 1 < source.length) {
          val close = if (source[start + 1] == '\\') start + 3 else start + 2
          if (close < source.length && source[close] == '\'') close + 1 else start + 1
        } else {
          source.length
        }
      out.append(source, start, end)
      return end
    }

    private fun copyRawString(source: String, start: Int, out: StringBuilder): Int {
      var end = source.indexOf("\"\"\"", start + 3)
      if (end == -1) {
        out.append(source, start, source.length)
        return source.length
      }
      while (end + 3 < source.length && source[end + 3] == '"') end++
      out.append(source, start, end + 3)
      return end + 3
    }
  }
}
