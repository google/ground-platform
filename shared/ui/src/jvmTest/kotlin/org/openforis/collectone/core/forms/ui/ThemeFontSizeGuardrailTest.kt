/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.core.forms.ui

import java.io.File
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * Fails when UI code specifies a raw `fontSize = <number>.sp` literal instead of using a
 * `MaterialTheme.typography` role.
 *
 * Scans the production source sets of every UI build (`shared/ui`, `shared/app`, `shared/web`,
 * `shared/mobile`, `shared/map`, and `mobileWebApp/workbench`) outside [themeFiles]. Sub-M3
 * micro-typography literals (map marker badges, wordmarks, and map attribution) that intentionally
 * sit below `labelSmall` (11sp) are listed in [allowlist]. The allowlist may only shrink: the test
 * also fails when an entry no longer matches, so migrating a literal to a typography role means
 * deleting its entry.
 */
class ThemeFontSizeGuardrailTest {
  private val repoRoot = File("../..")
  private val scannedBuilds =
    listOf(
      "shared/ui",
      "shared/app",
      "shared/web",
      "shared/mobile",
      "shared/map",
      "mobileWebApp/workbench",
    )
  private val themeDirectory =
    "shared/ui/src/commonMain/kotlin/org/openforis/collectone/core/forms/ui"

  /** Theme typography definition files where raw `.sp` font sizes belong. */
  private val themeFiles = setOf("$themeDirectory/AppTypography.kt")
  private val skippedDirectories = setOf("build", ".gradle", ".kotlin", "node_modules")
  private val fontSizeLiteral = Regex("""fontSize\s*=\s*(\d+(?:\.\d+)?\.sp)\b""")

  /**
   * Existing sub-M3 micro-typography literals (map markers, wordmarks, dev-tools footer, and map
   * attribution), keyed `path: <size>.sp`. This list may only shrink.
   */
  private val allowlist =
    setOf(
      "shared/app/map/src/commonMain/kotlin/org/openforis/collectone/app/ui/map/MapOverlays.kt: 8.5.sp",
      "shared/app/map/src/commonMain/kotlin/org/openforis/collectone/app/ui/map/SurveyMapMarkers.kt: 8.5.sp",
      "shared/app/map/src/commonMain/kotlin/org/openforis/collectone/app/ui/map/SurveyMapMarkers.kt: 9.sp",
      "shared/app/map/src/commonMain/kotlin/org/openforis/collectone/app/ui/map/SurveyMapThumbnail.kt: 9.5.sp",
      "shared/app/ui-common/src/commonMain/kotlin/org/openforis/collectone/app/ui/common/Branding.kt: 9.sp",
      "shared/app/ui-common/src/commonMain/kotlin/org/openforis/collectone/app/ui/common/Branding.kt: 10.sp",
      "shared/web/src/commonMain/kotlin/org/openforis/collectone/web/WebConsoleApp.kt: 10.sp",
      "shared/web/src/commonMain/kotlin/org/openforis/collectone/web/ui/header/WebAppHeader.kt: 9.sp",
      "shared/map/src/commonMain/kotlin/org/openforis/collectone/map/AppMap.kt: 10.sp",
      "shared/map/src/commonMain/kotlin/org/openforis/collectone/map/PreviewMap.kt: 11.sp",
    )

  @Test
  fun fontSizesUseMaterialTypographyRoles() {
    assertTrue(
      themeFiles.all { File(repoRoot, it).isFile },
      "Run from the shared/ui project directory",
    )
    val violations =
      sourceFiles().flatMap { (path, file) ->
        fontSizeLiteral
          .findAll(file.readText())
          .map { match -> Violation(path, match.groupValues[1]) }
          .toList()
      }
    assertOnlyAllowlistedOffenders(violations.distinct(), allowlist)
  }

  @Test
  fun allowlistCheckFailsOnNewOffenders() {
    val failure =
      assertFailsWith<AssertionError> {
        assertOnlyAllowlistedOffenders(
          listOf(Violation("shared/app/New.kt", "14.sp")),
          allowlist = emptySet(),
        )
      }
    assertContains(failure.message.orEmpty(), "shared/app/New.kt: 14.sp")
  }

  @Test
  fun allowlistCheckFailsOnStaleEntries() {
    val failure =
      assertFailsWith<AssertionError> {
        assertOnlyAllowlistedOffenders(
          emptyList(),
          allowlist = setOf("shared/app/Old.kt: 14.sp"),
        )
      }
    assertContains(failure.message.orEmpty(), "shared/app/Old.kt: 14.sp")
  }

  @Test
  fun allowlistCheckPassesWhenEveryEntryStillOffends() {
    assertOnlyAllowlistedOffenders(
      listOf(Violation("shared/app/Old.kt", "9.sp")),
      allowlist = setOf("shared/app/Old.kt: 9.sp"),
    )
  }

  private fun sourceFiles(): List<Pair<String, File>> = scannedBuilds.flatMap { build ->
    File(repoRoot, build)
      .walkTopDown()
      .onEnter { it.name !in skippedDirectories }
      .filter { it.isFile && it.extension == "kt" }
      .map { it.relativeTo(repoRoot).invariantSeparatorsPath to it }
      .filter { (path, _) -> path !in themeFiles && isProductionSource(path) }
      .toList()
  }

  private fun isProductionSource(path: String): Boolean =
    path.split('/').let { segments ->
      val sourceSet = segments.getOrNull(segments.indexOf("src") + 1).orEmpty()
      "src" in segments && sourceSet.endsWith("Main")
    }

  private data class Violation(val path: String, val literal: String) {
    val key = "$path: $literal"

    override fun toString() = key
  }

  private fun assertOnlyAllowlistedOffenders(violations: List<Violation>, allowlist: Set<String>) {
    val unexpected = violations.filterNot { it.key in allowlist }
    assertTrue(
      unexpected.isEmpty(),
      "Use a MaterialTheme.typography role instead of a hardcoded fontSize literal:\n" +
        unexpected.joinToString("\n"),
    )
    val stale = allowlist - violations.map { it.key }.toSet()
    assertTrue(
      stale.isEmpty(),
      "These allowlisted fontSize literals are no longer present; remove them from the allowlist:\n" +
        stale.joinToString("\n"),
    )
  }
}
