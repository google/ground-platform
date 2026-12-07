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
package org.openforis.collectone.core.forms.ui.choice

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.math.max
import kotlin.math.min
import openforis.collectone.v1.forms.FormDef
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.openforis.collectone.core.forms.media.ChoiceImages
import org.openforis.collectone.core.forms.model.ResolvedChoiceOption

/**
 * Accessible color styling tokens computed for a multiple-choice option that has an associated
 * option color, for both unselected and selected states across light and dark themes.
 */
@Immutable
data class ChoiceOptionColorStyle(
  val choiceColor: Color,
  val containerColor: Color,
  val borderColor: Color,
  val borderWidth: Dp,
  val accentStripeColor: Color,
  val swatchColor: Color,
  val onSwatchColor: Color,
  val swatchBorderColor: Color,
  val contentColor: Color,
  val secondaryContentColor: Color,
)

/**
 * A resolved option color for displaying a collected multiple-choice answer in summary, receipt,
 * submission detail, or entity detail views.
 */
@Immutable
data class ResolvedChoiceAnswerColor(
  val label: String,
  val color: Color,
  val colorHex: String,
)

/**
 * Compose helpers for choice option images and colors of multiple-choice questions (`select1` and
 * `select`). Built-in icon payloads live in [ChoiceImages]; authored inline choice images travel in
 * the choice itemset's `collectone_image` property (`[inlineImageDataUri]`).
 */
object ChoiceImageRegistry {
  /**
   * Decodes the choice image for [inlineImageDataUri] (if present) or [imageUri] into an
   * [ImageBitmap], or `null` if unavailable.
   */
  @OptIn(ExperimentalResourceApi::class, ExperimentalEncodingApi::class)
  @Composable
  fun rememberChoiceImageBitmap(
    imageUri: String?,
    inlineImageDataUri: String? = null,
  ): ImageBitmap? {
    val media =
      ChoiceImages.lookup(inlineImageDataUri) ?: ChoiceImages.lookup(imageUri) ?: return null
    return remember(media.base64) {
      runCatching { Base64.decode(media.base64).decodeToImageBitmap() }.getOrNull()
    }
  }

  private val HEX_6_COLOR_REGEX = Regex("^#?[0-9A-Fa-f]{6}$")

  private val HEX_8_COLOR_REGEX = Regex("^#?[0-9A-Fa-f]{8}$")

  private val HEX_3_COLOR_REGEX = Regex("^#?[0-9A-Fa-f]{3}$")

  /**
   * Parses a `#RRGGBB`, `#AARRGGBB`, or `#RGB` choice color string into a Compose [Color], or
   * `null` if absent/invalid.
   */
  fun parseChoiceColor(hex: String?): Color? {
    val clean = hex?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val digits = clean.removePrefix("#")
    return when {
      HEX_6_COLOR_REGEX.matches(clean) -> digits.toLongOrNull(16)?.let { Color(0xFF000000L or it) }
      HEX_8_COLOR_REGEX.matches(clean) -> digits.toLongOrNull(16)?.let { Color(it) }
      HEX_3_COLOR_REGEX.matches(clean) -> {
        val expanded = "${digits[0]}${digits[0]}${digits[1]}${digits[1]}${digits[2]}${digits[2]}"
        expanded.toLongOrNull(16)?.let { Color(0xFF000000L or it) }
      }
      else -> null
    }
  }

  /**
   * Computes high-visibility, WCAG-accessible surface, border, accent stripe, swatch, and text
   * colors for a choice option with [choiceColor] in [isSelected] or unselected state.
   *
   * @param tintContainer whether the container takes a tint of [choiceColor]. Answer option cards
   *   pass `false`: they sit on the plain [surfaceColor] and show the color as a uniform border
   *   (heavier when selected) and their swatch, so a list of options stays calm.
   */
  fun choiceOptionColorStyle(
    choiceColor: Color,
    isSelected: Boolean,
    surfaceColor: Color,
    onSurfaceColor: Color,
    tintContainer: Boolean = true,
  ): ChoiceOptionColorStyle {
    val opaqueChoice = choiceColor.copy(alpha = 1f)
    val isDarkSurface = surfaceColor.luminance() < 0.5f
    val containerTintFraction =
      when {
        isSelected && isDarkSurface -> 0.34f
        isSelected -> 0.24f
        isDarkSurface -> 0.18f
        else -> 0.13f
      }
    val containerColor =
      if (tintContainer) lerp(surfaceColor, opaqueChoice, containerTintFraction) else surfaceColor
    val borderColor =
      if (isSelected) {
        opaqueChoice
      } else {
        lerp(surfaceColor, opaqueChoice, if (isDarkSurface) 0.68f else 0.58f)
      }
    val borderWidth = if (isSelected) 2.5.dp else 1.5.dp
    val onSwatchColor =
      if (contrastRatio(Color.Black, opaqueChoice) >= contrastRatio(Color.White, opaqueChoice)) {
        Color.Black
      } else {
        Color.White
      }
    val swatchBorderColor =
      when {
        opaqueChoice.luminance() > 0.68f && !isDarkSurface -> Color.Black.copy(alpha = 0.28f)
        opaqueChoice.luminance() < 0.16f && isDarkSurface -> Color.White.copy(alpha = 0.35f)
        else -> opaqueChoice
      }
    val highContrastInk = if (containerColor.luminance() > 0.5f) Color.Black else Color.White
    val contentColor =
      if (tintContainer) {
        lerp(onSurfaceColor, highContrastInk, if (isSelected) 0.45f else 0.22f)
      } else {
        onSurfaceColor
      }
    val secondaryContentColor = contentColor.copy(alpha = 0.78f)
    return ChoiceOptionColorStyle(
      choiceColor = opaqueChoice,
      containerColor = containerColor,
      borderColor = borderColor,
      borderWidth = borderWidth,
      accentStripeColor = opaqueChoice,
      swatchColor = opaqueChoice,
      onSwatchColor = onSwatchColor,
      swatchBorderColor = swatchBorderColor,
      contentColor = contentColor,
      secondaryContentColor = secondaryContentColor,
    )
  }

  /** WCAG 2.1 relative luminance contrast ratio (1.0 to 21.0) between [a] and [b]. */
  fun contrastRatio(a: Color, b: Color): Float {
    val lumA = a.luminance()
    val lumB = b.luminance()
    val lighter = max(lumA, lumB)
    val darker = min(lumA, lumB)
    return (lighter + 0.05f) / (darker + 0.05f)
  }

  /**
   * Resolves the selected [ResolvedChoiceOption]s that have a valid `color` property for a runtime
   * control with [options] and [selectedValues].
   */
  fun resolveSelectedOptionColors(
    options: List<ResolvedChoiceOption>,
    selectedValues: Collection<String>,
  ): List<ResolvedChoiceAnswerColor> {
    if (selectedValues.isEmpty() || options.isEmpty()) return emptyList()
    val byValue = options.associateBy { it.value }
    val resolved = selectedValues.mapNotNull { value ->
      val opt = byValue[value] ?: return@mapNotNull null
      val hex = opt.properties["color"]?.trim()?.takeIf { it.isNotEmpty() }
      val color = parseChoiceColor(hex)
      val label = opt.label.text.ifBlank { opt.value }
      if (color != null && hex != null) {
        ResolvedChoiceAnswerColor(label = label, color = color, colorHex = hex)
      } else {
        null
      }
    }
    return resolved
  }

  /**
   * Resolves choice option color(s) for a collected [answerValue] of [questionName] (a field path,
   * question name, or entity property key), consulting [formDefs] first and falling back to
   * built-in Collect One choice color definitions.
   */
  fun resolveChoiceAnswerColors(
    questionName: String,
    answerValue: String,
    formDefs: Iterable<FormDef> = emptyList(),
  ): List<ResolvedChoiceAnswerColor> {
    val trimmedAnswer = answerValue.trim()
    if (trimmedAnswer.isEmpty()) return emptyList()
    val leafName = questionName.trim().substringAfterLast('/').substringBefore('[').lowercase()
    val candidates = collectAnswerColorCandidates(leafName, formDefs)
    if (candidates.isEmpty()) return emptyList()
    return ChoiceColorCandidates.matchSingleAnswer(trimmedAnswer, candidates)?.let(::listOf)
      ?: matchMultiTokenAnswer(trimmedAnswer, candidates)
  }

  private fun collectAnswerColorCandidates(
    leafName: String,
    formDefs: Iterable<FormDef>,
  ): Map<String, ChoiceColorCandidates.ChoiceColorCandidate> {
    val candidates = LinkedHashMap<String, ChoiceColorCandidates.ChoiceColorCandidate>()
    for (formDef in formDefs) {
      ChoiceColorCandidates.collectCandidatesFromFormDef(formDef, leafName).forEach { candidate ->
        candidates.getOrPut(candidate.value.lowercase()) { candidate }
      }
    }
    ChoiceColorCandidates.FALLBACK_CHOICE_COLORS_BY_QUESTION[leafName]?.forEach { candidate ->
      candidates.getOrPut(candidate.value.lowercase()) { candidate }
    }
    if (candidates.isEmpty()) {
      for (formDef in formDefs) {
        ChoiceColorCandidates.collectCandidatesFromFormDef(formDef, targetLeafName = null)
          .forEach { candidate ->
            candidates.getOrPut(candidate.value.lowercase()) { candidate }
          }
      }
    }
    return candidates
  }

  private fun matchMultiTokenAnswer(
    trimmedAnswer: String,
    candidates: Map<String, ChoiceColorCandidates.ChoiceColorCandidate>,
  ): List<ResolvedChoiceAnswerColor> {
    val delimiter = if (',' in trimmedAnswer) ',' else ' '
    val tokens = trimmedAnswer.split(delimiter).map { it.trim() }.filter { it.isNotEmpty() }
    if (tokens.size <= 1) return emptyList()
    val matchedTokens = tokens.mapNotNull { token ->
      ChoiceColorCandidates.matchSingleAnswer(token, candidates)
    }
    return if (matchedTokens.size == tokens.size) matchedTokens else emptyList()
  }
}
