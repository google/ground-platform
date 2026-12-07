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
package org.openforis.collectone.core.forms.ui

import java.io.File
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertTrue

/**
 * Guardrail ensuring rounded chips, pills, badges, and surfaces clip interactive modifiers
 * (`.clickable`, `.hoverable`, `.selectable`, `.toggleable`, `.combinedClickable`) to their rounded
 * contour before applying the interactive modifier.
 *
 * In Material 3's non-`onClick` `Surface(shape = ..., modifier = ...)`, `modifier` is applied
 * *before* `Surface`'s internal `.clip(shape)`, and `Modifier.background(color, shape)` draws a
 * shaped fill without clipping the graphics layer. An unclipped interactive modifier in either
 * position paints a sharp rectangular hover/focus/ripple overlay extending past the rounded
 * corners.
 */
class RoundedSurfaceClickableClipGuardrailTest {
  private val repoRoot = File("../..")
  private val scannedBuilds =
    listOf(
      "shared/ui",
      "shared/app",
      "shared/web",
      "shared/mobile",
      "shared/map",
      "webApp",
      "mobileWebApp",
    )
  private val skippedDirectories = setOf("build", ".gradle", ".kotlin", "node_modules")
  private val interactiveCall =
    Regex("""\.\s*(?:clickable|hoverable|selectable|toggleable|combinedClickable)\b""")

  @Test
  fun roundedSurfacesAndBackgroundsClipInteractiveModifiers() {
    assertTrue(
      File(repoRoot, "shared/ui/build.gradle.kts").isFile,
      "Run from the shared/ui project directory",
    )
    val violations =
      sourceFiles().flatMap { (path, file) -> findViolationsInSource(path, file.readText()) }
    assertTrue(
      violations.isEmpty(),
      "Clip interactive modifiers (.clip(shape)) before .clickable / .hoverable on rounded " +
        "surfaces and shaped backgrounds so hover and ripple overlays follow the rounded " +
        "contour:\n" +
        violations.joinToString("\n"),
    )
  }

  @Test
  fun detectorFlagsUnclippedRoundedSurfaceClickable() {
    val sample =
      """
      Surface(
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.clickable { onSelect() },
      ) { Text("Overview") }
      """
        .trimIndent()
    val violations = findViolationsInSource("Sample.kt", sample)
    assertTrue(violations.isNotEmpty())
    assertContains(violations.single(), "Sample.kt:1")
  }

  @Test
  fun detectorAllowsClippedRoundedSurfaceClickable() {
    val sample =
      """
      val stepChipShape = RoundedCornerShape(18.dp)
      Surface(
        shape = stepChipShape,
        modifier = Modifier.clip(stepChipShape).clickable { onSelect() },
      ) { Text("Overview") }
      """
        .trimIndent()
    assertTrue(findViolationsInSource("Sample.kt", sample).isEmpty())
  }

  @Test
  fun detectorFlagsUnclippedShapedBackgroundClickable() {
    val sample =
      """
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .background(color, MaterialTheme.shapes.small)
            .clickable { onSelect() }
      )
      """
        .trimIndent()
    val violations = findViolationsInSource("Sample.kt", sample)
    assertTrue(violations.isNotEmpty())
    assertContains(violations.single(), "Sample.kt")
  }

  @Test
  fun detectorAllowsClippedShapedBackgroundClickable() {
    val sample =
      """
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(color, MaterialTheme.shapes.small)
            .clickable { onSelect() }
      )
      """
        .trimIndent()
    assertTrue(findViolationsInSource("Sample.kt", sample).isEmpty())
  }

  internal fun findViolationsInSource(path: String, source: String): List<String> {
    val surfaceOrBadgeHead = Regex("""\b(Surface|TonalBadge)\s*\(""")
    val backgroundHead = Regex("""\.\s*background\s*\(""")
    val surfaceViolations =
      surfaceOrBadgeHead.findAll(source).mapNotNull { checkSurfaceOrBadgeCall(path, source, it) }
    val backgroundViolations =
      backgroundHead.findAll(source).mapNotNull { checkShapedBackgroundCall(path, source, it) }
    return (surfaceViolations + backgroundViolations).toList()
  }

  private fun checkSurfaceOrBadgeCall(
    path: String,
    source: String,
    match: MatchResult,
  ): String? {
    val callName = match.groupValues[1]
    val argsStart = match.range.last
    val argsEnd = findMatchingParen(source, argsStart) ?: return null
    val topArgs = splitTopLevelArgs(source.substring(argsStart + 1, argsEnd))
    val shapeArg =
      if (callName == "TonalBadge") {
        "CircleShape"
      } else {
        topArgs.firstOrNull { it.trimStart().startsWith("shape") && '=' in it }?.substringAfter('=')
      }
    val modifierArg =
      topArgs
        .firstOrNull { it.trimStart().startsWith("modifier") && '=' in it }
        ?.substringAfter('=')
    val interactiveMatch = modifierArg?.let { interactiveCall.find(it) }
    val hasRoundedShape = shapeArg != null && "RectangleShape" !in shapeArg
    val isClipped =
      modifierArg != null &&
        interactiveMatch != null &&
        Regex("""\.\s*clip\s*\(""")
          .containsMatchIn(modifierArg.substring(0, interactiveMatch.range.first))
    if (!hasRoundedShape || interactiveMatch == null || isClipped) return null
    val line = 1 + source.substring(0, match.range.first).count { it == '\n' }
    return "$path:$line: $callName with shape=${shapeArg.trim()} has unclipped interactive modifier"
  }

  private fun checkShapedBackgroundCall(
    path: String,
    source: String,
    match: MatchResult,
  ): String? {
    val argsStart = match.range.last
    val argsEnd = findMatchingParen(source, argsStart) ?: return null
    val bgArgs = splitTopLevelArgs(source.substring(argsStart + 1, argsEnd))
    val hasRoundedShape =
      (bgArgs.size >= 2 || bgArgs.any { it.trimStart().startsWith("shape") && '=' in it }) &&
        bgArgs.none { "RectangleShape" in it }
    val chainTail = if (hasRoundedShape) extractModifierChainTail(source, argsEnd + 1) else ""
    val interactiveMatch = if (hasRoundedShape) interactiveCall.find(chainTail) else null
    if (interactiveMatch == null) return null
    val chainStart =
      source.lastIndexOf("Modifier", match.range.first).takeIf { it >= 0 } ?: match.range.first
    val fullChainBeforeInteractive =
      source.substring(chainStart, argsEnd + 1) +
        chainTail.substring(0, interactiveMatch.range.first)
    return if (Regex("""\.\s*clip\s*\(""").containsMatchIn(fullChainBeforeInteractive)) {
      null
    } else {
      val line = 1 + source.substring(0, match.range.first).count { it == '\n' }
      "$path:$line: .background(..., shape) followed by unclipped interactive modifier"
    }
  }

  private fun findMatchingParen(text: String, openIndex: Int): Int? {
    var depth = 0
    var i = openIndex
    while (i < text.length) {
      when (text[i]) {
        '(' -> depth++
        ')' -> {
          depth--
          if (depth == 0) return i
        }
      }
      i++
    }
    return null
  }

  private fun splitTopLevelArgs(argsBlock: String): List<String> {
    val result = mutableListOf<String>()
    var depth = 0
    var start = 0
    for (i in argsBlock.indices) {
      when (argsBlock[i]) {
        '(',
        '{',
        '[' -> depth++
        ')',
        '}',
        ']' -> if (depth > 0) depth--
        ',' ->
          if (depth == 0) {
            result += argsBlock.substring(start, i)
            start = i + 1
          }
      }
    }
    if (start <= argsBlock.length) {
      val tail = argsBlock.substring(start)
      if (tail.isNotBlank()) result += tail
    }
    return result
  }

  private fun extractModifierChainTail(text: String, startIndex: Int): String {
    val sb = StringBuilder()
    var i = startIndex
    var depth = 0
    var done = false
    while (i < text.length && !done) {
      val c = text[i]
      when {
        c == '(' || c == '{' -> {
          depth++
          sb.append(c)
        }
        c == ')' || c == '}' -> {
          if (depth == 0) {
            done = true
          } else {
            depth--
            sb.append(c)
          }
        }
        c == ',' && depth == 0 -> done = true
        else -> sb.append(c)
      }
      i++
    }
    return sb.toString()
  }

  private fun sourceFiles(): List<Pair<String, File>> = scannedBuilds.flatMap { build ->
    val root = File(repoRoot, build)
    if (!root.exists()) return@flatMap emptyList()
    root
      .walkTopDown()
      .onEnter { it.name !in skippedDirectories }
      .filter { it.isFile && it.extension == "kt" }
      .map { it.relativeTo(repoRoot).invariantSeparatorsPath to it }
      .filter { (path, _) -> isProductionSource(path) }
      .toList()
  }

  private fun isProductionSource(path: String): Boolean =
    path.split('/').let { segments ->
      val sourceSet = segments.getOrNull(segments.indexOf("src") + 1).orEmpty()
      "src" in segments && sourceSet.endsWith("Main")
    }
}
