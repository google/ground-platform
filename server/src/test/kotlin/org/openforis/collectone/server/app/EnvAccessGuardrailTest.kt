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
package org.openforis.collectone.server.app

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Ensures server production code reads process environment variables (`System.getenv`) only in
 * approved configuration entrypoints so collaborators stay injectable and deterministic in tests.
 *
 * Complements `style.ForbiddenMethodCall` in `buildLogic/detekt.yml`, which requires type
 * resolution and is skipped by syntax-only `./gradlew detekt`.
 *
 * The allowlist is shrink-only: removing `System.getenv` from a file must also remove its entry so
 * direct environment reads cannot quietly return.
 */
class EnvAccessGuardrailTest {
  private val projectRoot: File =
    generateSequence(File("").absoluteFile) { it.parentFile }
      .first { File(it, "settings.gradle.kts").exists() }

  private val serverMainDir: File = File(projectRoot, "server/src/main/kotlin")

  private fun serverMainFiles(): List<File> =
    serverMainDir
      .walkTopDown()
      .filter { it.isFile && it.extension == "kt" }
      .sortedBy { it.invariantSeparatorsPath }
      .toList()

  private fun filesCallingSystemGetenv(): Set<String> =
    serverMainFiles()
      .filter { file ->
        val code = stripComments(file.readText())
        SYSTEM_GETENV.containsMatchIn(code) || STATIC_GETENV_IMPORT.containsMatchIn(code)
      }
      .map { it.relativeTo(projectRoot).invariantSeparatorsPath }
      .toSet()

  @Test
  fun scopeFindsServerSources() {
    assertTrue(serverMainDir.isDirectory, "Missing server main directory: $serverMainDir")
    assertTrue(serverMainFiles().isNotEmpty(), "No Kotlin files found in $serverMainDir")
  }

  @Test
  fun serverCodeCallsSystemGetenvOnlyInApprovedFiles() {
    val unexpected = (filesCallingSystemGetenv() - allowlist).sorted()
    assertEquals(
      emptyList(),
      unexpected,
      "Read environment variables via ServerInputs/ServerConfig and inject values instead of " +
        "calling System.getenv directly:\n" +
        unexpected.joinToString("\n"),
    )
  }

  @Test
  fun allowlistHasNoStaleEntries() {
    val stale = (allowlist - filesCallingSystemGetenv()).sorted()
    assertEquals(
      emptyList(),
      stale,
      "Remove these entries from EnvAccessGuardrailTest allowlist:\n" + stale.joinToString("\n"),
    )
  }

  /** Approved configuration entrypoints allowed to default-read `System.getenv`. Shrink-only. */
  private val allowlist: Set<String> =
    setOf(
      "server/src/main/kotlin/org/openforis/collectone/server/app/ServerInputs.kt",
      "server/src/main/kotlin/org/openforis/collectone/server/data/SpannerConnection.kt",
    )

  private companion object {
    val SYSTEM_GETENV = Regex("""\bSystem\s*\.\s*getenv\b""")

    val STATIC_GETENV_IMPORT = Regex("""\bimport\s+java\.lang\.System\.getenv\b""")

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
