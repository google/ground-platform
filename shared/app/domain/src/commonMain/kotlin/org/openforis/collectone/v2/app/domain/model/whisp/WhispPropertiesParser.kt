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

import org.openforis.collectone.v2.app.domain.model.geometryType

/** Parses the `whisp_*` properties of a map feature into a [WhispAnalysis]. */
internal object WhispPropertiesParser {
  private val YEAR_SUFFIX_REGEX = Regex("""^(.+?)_((?:19|20)\d{2})$""")

  private val BEFORE_2020_REGEX = Regex("""^(.+?)_before_2020$""", RegexOption.IGNORE_CASE)

  private val AFTER_2020_REGEX = Regex("""^(.+?)_after_2020$""", RegexOption.IGNORE_CASE)

  internal val INDICATOR_REGEX = Regex("""^Ind_(\d+)_(.+)$""", RegexOption.IGNORE_CASE)

  private val METADATA_KEYS =
    setOf(
      "plotid",
      "external_id",
      "area",
      "plot_area_ha",
      "geometry_type",
      "country",
      "producercountry",
      "admin_level_1",
      "centroid_lon",
      "centroid_lat",
      "unit",
      "in_waterbody",
      "water_flag",
      "geo",
    )

  private data class ClassifiedMetrics(
    val treeCover: List<WhispMetric>,
    val commodity: List<WhispMetric>,
    val other: List<WhispMetric>,
  )

  /**
   * Parses [properties] into a [WhispAnalysis], or returns `null` when no `whisp_*` keys are
   * present.
   */
  fun parse(properties: Map<String, String>): WhispAnalysis? {
    val stripped =
      properties.entries
        .filter { (key, _) -> key.isWhispPropertyKey() }
        .map { (key, value) -> key.removePrefix(WHISP_PROPERTY_PREFIX) to value.trim() }
        .filter { (key, _) -> key.isNotEmpty() }
    if (stripped.isEmpty()) return null

    val byLower = stripped.associate { (k, v) -> k.lowercase() to v }
    val consumedKeys = mutableSetOf<String>()
    val riskVerdicts = parseRiskVerdicts(stripped, consumedKeys)
    val overallRisk =
      riskVerdicts
        .map { it.level }
        .filter { it != WhispRiskLevel.UNKNOWN }
        .minByOrNull { it.ordinal } ?: WhispRiskLevel.UNKNOWN
    val indicators = parseIndicators(stripped, consumedKeys)
    val yearlySeries = parseYearlySeries(stripped, consumedKeys)
    val beforeAfterComparisons = parseBeforeAfterComparisons(stripped, consumedKeys)
    val metrics = classifyRemainingMetrics(stripped, consumedKeys)

    return WhispAnalysis(
      riskVerdicts = riskVerdicts,
      overallRisk = overallRisk,
      unit = normalizeUnit(byLower["unit"]),
      context = parsePlotContext(byLower),
      yearlySeries = yearlySeries,
      beforeAfterComparisons = beforeAfterComparisons,
      indicators = indicators,
      treeCoverMetrics = metrics.treeCover,
      commodityMetrics = metrics.commodity,
      otherMetrics = metrics.other,
      rawEntries = stripped,
    )
  }

  private fun parsePlotContext(byLower: Map<String, String>): WhispPlotContext =
    WhispPlotContext(
      country = byLower["country"]?.takeIf { it.isNotBlank() },
      producerCountry = byLower["producercountry"]?.takeIf { it.isNotBlank() },
      adminLevel1 = byLower["admin_level_1"]?.takeIf { it.isNotBlank() },
      areaHa = (byLower["area"] ?: byLower["plot_area_ha"])?.takeIf { it.isNotBlank() },
      geometryType = byLower["geometry_type"]?.takeIf { it.isNotBlank() },
      inWaterbody = parseBooleanOrNull(byLower["in_waterbody"] ?: byLower["water_flag"]),
    )

  private fun parseRiskVerdicts(
    stripped: List<Pair<String, String>>,
    consumedKeys: MutableSet<String>,
  ): List<WhispRiskVerdict> {
    val riskVerdicts = mutableListOf<WhispRiskVerdict>()
    stripped.forEach { (key, value) ->
      val lower = key.lowercase()
      if (lower.startsWith("risk_") && lower != "risk_inputs_unavailable") {
        consumedKeys += key
        riskVerdicts +=
          WhispRiskVerdict(
            key = key,
            label = WhispKeyLabels.riskLabel(key),
            level = WhispAnalysis.parseRiskLevel(value),
            rawValue = value,
          )
      }
    }
    return riskVerdicts
  }

  private fun parseIndicators(
    stripped: List<Pair<String, String>>,
    consumedKeys: MutableSet<String>,
  ): List<WhispIndicator> {
    val indicators = mutableListOf<WhispIndicator>()
    stripped.forEach { (key, value) ->
      if (INDICATOR_REGEX.matches(key)) {
        consumedKeys += key
        indicators +=
          WhispIndicator(
            key = key,
            label = WhispKeyLabels.indicatorLabel(key),
            rawValue = value,
            isFlagged = parseIndicatorFlag(value),
          )
      }
    }
    return indicators
  }

  private fun parseYearlySeries(
    stripped: List<Pair<String, String>>,
    consumedKeys: MutableSet<String>,
  ): List<WhispYearlySeries> {
    val yearCandidates = linkedMapOf<String, MutableList<Triple<String, Int, Double>>>()
    stripped.forEach { (key, value) ->
      if (key in consumedKeys || key.lowercase() in METADATA_KEYS) return@forEach
      if (BEFORE_2020_REGEX.matches(key) || AFTER_2020_REGEX.matches(key)) return@forEach
      val match = YEAR_SUFFIX_REGEX.matchEntire(key) ?: return@forEach
      val prefix = match.groupValues[1]
      val year = match.groupValues[2].toIntOrNull() ?: return@forEach
      val numeric = value.toDoubleOrNull() ?: return@forEach
      yearCandidates.getOrPut(prefix) { mutableListOf() } += Triple(key, year, numeric)
    }
    return yearCandidates
      .filter { (_, entries) -> entries.map { it.second }.distinct().size >= 2 }
      .map { (prefix, entries) ->
        entries.forEach { (originalKey, _, _) -> consumedKeys += originalKey }
        val sortedPoints = entries.sortedBy { it.second }.map { (_, year, value) -> year to value }
        WhispYearlySeries(
          key = prefix,
          label = WhispKeyLabels.yearlySeriesLabel(prefix),
          category = WhispMetricKinds.yearlySeriesCategory(prefix),
          points = sortedPoints,
        )
      }
      .sortedWith(compareBy({ it.category.ordinal }, { it.label }))
  }

  private fun parseBeforeAfterComparisons(
    stripped: List<Pair<String, String>>,
    consumedKeys: MutableSet<String>,
  ): List<WhispBeforeAfterComparison> {
    val beforeMap = linkedMapOf<String, Pair<String, Double>>()
    val afterMap = linkedMapOf<String, Pair<String, Double>>()
    stripped.forEach { (key, value) ->
      if (key in consumedKeys) return@forEach
      val numeric = value.toDoubleOrNull() ?: return@forEach
      BEFORE_2020_REGEX.matchEntire(key)?.let { match ->
        beforeMap[match.groupValues[1]] = key to numeric
      }
      AFTER_2020_REGEX.matchEntire(key)?.let { match ->
        afterMap[match.groupValues[1]] = key to numeric
      }
    }
    val comparisonPrefixes = (beforeMap.keys + afterMap.keys).distinct()
    return comparisonPrefixes.mapNotNull { prefix ->
      val beforeEntry = beforeMap[prefix]
      val afterEntry = afterMap[prefix]
      val shouldInclude =
        (beforeEntry != null || afterEntry != null) &&
          (beforeEntry != null || WhispMetricKinds.isDisturbanceKey(prefix))
      if (!shouldInclude) return@mapNotNull null
      beforeEntry?.let { consumedKeys += it.first }
      afterEntry?.let { consumedKeys += it.first }
      WhispBeforeAfterComparison(
        key = prefix,
        label = WhispKeyLabels.yearlySeriesLabel(prefix),
        before2020 = beforeEntry?.second,
        after2020 = afterEntry?.second,
      )
    }
  }

  private fun classifyRemainingMetrics(
    stripped: List<Pair<String, String>>,
    consumedKeys: Set<String>,
  ): ClassifiedMetrics {
    val treeCoverMetrics = mutableListOf<WhispMetric>()
    val commodityMetrics = mutableListOf<WhispMetric>()
    val otherMetrics = mutableListOf<WhispMetric>()
    stripped.forEach { (key, value) ->
      if (key in consumedKeys || key.lowercase() in METADATA_KEYS || value.isBlank()) {
        return@forEach
      }
      val metric =
        WhispMetric(
          key = key,
          label = WhispAnalysis.humanizeWhispKey(key),
          rawValue = value,
          numericValue = value.toDoubleOrNull(),
        )
      when {
        WhispMetricKinds.isCommodityKey(key) -> commodityMetrics += metric
        WhispMetricKinds.isTreeCoverKey(key) -> treeCoverMetrics += metric
        else -> otherMetrics += metric
      }
    }
    return ClassifiedMetrics(
      treeCover = treeCoverMetrics,
      commodity = commodityMetrics,
      other = otherMetrics,
    )
  }

  private fun normalizeUnit(raw: String?): String =
    when (raw?.trim()?.lowercase()) {
      "percent",
      "percentage",
      "%" -> "%"
      "ha",
      "hectare",
      "hectares" -> "ha"
      null,
      "" -> ""
      else -> raw.trim()
    }

  private fun parseBooleanOrNull(raw: String?): Boolean? =
    when (raw?.trim()?.lowercase()) {
      "true",
      "yes",
      "1" -> true
      "false",
      "no",
      "0" -> false
      else -> null
    }

  private fun parseIndicatorFlag(raw: String): Boolean? =
    when (raw.trim().lowercase()) {
      "yes",
      "true",
      "1",
      "high" -> true
      "no",
      "false",
      "0",
      "low" -> false
      else -> null
    }
}
