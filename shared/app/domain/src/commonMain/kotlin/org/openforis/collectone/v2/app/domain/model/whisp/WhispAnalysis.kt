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
package org.openforis.collectone.v2.app.domain.model.whisp

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Structured view of an entity's `whisp_*` properties, breaking noisy flat columns into logical
 * risk verdicts, plot context, multi-year disturbance charts, pre/post-2020 summaries, indicators,
 * baseline tree cover, commodities, and raw fields.
 */
data class WhispAnalysis(
  val riskVerdicts: List<WhispRiskVerdict>,
  val overallRisk: WhispRiskLevel,
  val unit: String,
  val context: WhispPlotContext,
  val yearlySeries: List<WhispYearlySeries>,
  val beforeAfterComparisons: List<WhispBeforeAfterComparison>,
  val indicators: List<WhispIndicator>,
  val treeCoverMetrics: List<WhispMetric>,
  val commodityMetrics: List<WhispMetric>,
  val otherMetrics: List<WhispMetric>,
  val rawEntries: List<Pair<String, String>>,
) {
  /** True when the underlying Whisp values are percentages (`0..100`). */
  val isPercentUnit: Boolean
    get() = unit == "%"

  /**
   * Series to plot on the yearly disturbance chart: all series with non-zero activity, or the first
   * few series as a zero-baseline reference when no disturbance was detected.
   */
  val chartSeries: List<WhispYearlySeries>
    get() {
      val nonZero = yearlySeries.filter { it.hasNonZeroValues }
      return if (nonZero.isNotEmpty()) nonZero else yearlySeries.take(4)
    }

  /** True when at least one yearly series has a non-zero disturbance/loss/fire measurement. */
  val hasYearlyActivity: Boolean
    get() = yearlySeries.any { it.hasNonZeroValues }

  /** Formats a numeric Whisp metric value with its unit (`%` or `ha`), trimming trailing zeros. */
  fun formatMetricValue(value: Double): String {
    val number = formatCompactDecimal(value)
    return when (unit) {
      "%" -> "$number%"
      "" -> number
      else -> "$number $unit"
    }
  }

  companion object {
    /**
     * Parses [properties] into a [WhispAnalysis], or returns `null` when no `whisp_*` keys are
     * present.
     */
    fun parse(properties: Map<String, String>): WhispAnalysis? =
      WhispPropertiesParser.parse(properties)

    internal fun parseRiskLevel(raw: String): WhispRiskLevel =
      when (raw.trim().lowercase().replace('_', ' ').replace('-', ' ')) {
        "high",
        "high risk" -> WhispRiskLevel.HIGH
        "more info needed",
        "more info",
        "more information needed",
        "medium",
        "medium risk" -> WhispRiskLevel.MORE_INFO_NEEDED
        "low",
        "low risk" -> WhispRiskLevel.LOW
        else -> WhispRiskLevel.UNKNOWN
      }

    /** Formats a Whisp key like `"EUFO_2020"` or `"GFC_TC_2020"` into a readable label. */
    fun humanizeWhispKey(key: String): String {
      val cleaned = key.removePrefix(WHISP_PROPERTY_PREFIX).trim()
      if (cleaned.isEmpty()) return key
      return cleaned
        .split('_')
        .filter { it.isNotEmpty() }
        .joinToString(" ") { token ->
          when {
            token.all { it.isUpperCase() || it.isDigit() || it == '-' } && token.length <= 6 ->
              token
            token.equals("fdap", ignoreCase = true) -> "FDaP"
            token.equals("ha", ignoreCase = true) -> "ha"
            else -> token.replaceFirstChar { it.uppercaseChar() }
          }
        }
    }

    /** Formats [value] cleanly without JVM-only formatters (e.g. `0`, `1.2`, `12.5`). */
    fun formatCompactDecimal(value: Double): String {
      if (!value.isFinite()) return "0"
      val rounded = (value * 10.0).roundToInt() / 10.0
      return if (abs(rounded - rounded.toInt()) < 1e-6) {
        rounded.toInt().toString()
      } else {
        rounded.toString()
      }
    }
  }
}
