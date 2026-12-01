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

/** Deforestation risk verdict ordered from highest to lowest severity. */
enum class WhispRiskLevel {
  HIGH,
  MORE_INFO_NEEDED,
  LOW,
  UNKNOWN,
}

/**
 * One commodity/land-use risk verdict from Whisp (e.g. `risk_pcrop`, `risk_acrop`, `risk_timber`).
 */
data class WhispRiskVerdict(
  val key: String,
  val label: String,
  val level: WhispRiskLevel,
  val rawValue: String,
)

/** Plot-level context and administrative metadata returned by Whisp. */
data class WhispPlotContext(
  val country: String? = null,
  val producerCountry: String? = null,
  val adminLevel1: String? = null,
  val areaHa: String? = null,
  val geometryType: String? = null,
  val inWaterbody: Boolean? = null,
) {
  val isEmpty: Boolean
    get() =
      country == null &&
        producerCountry == null &&
        adminLevel1 == null &&
        areaHa == null &&
        geometryType == null &&
        inWaterbody == null
}

/** One decision-tree indicator (`Ind_01_*`..`Ind_17_*`) returned by Whisp. */
data class WhispIndicator(
  val key: String,
  val label: String,
  val rawValue: String,
  val isFlagged: Boolean?,
)

/** Broad thematic category for a yearly disturbance/loss/fire series. */
enum class WhispYearlyCategory {
  FOREST_LOSS,
  DEGRADATION_AND_ALERTS,
  FIRE,
  OTHER,
}

/** Multi-year disturbance, loss, or fire time series extracted from Whisp annual columns. */
data class WhispYearlySeries(
  val key: String,
  val label: String,
  val category: WhispYearlyCategory,
  val points: List<Pair<Int, Double>>,
) {
  val hasNonZeroValues: Boolean
    get() = points.any { (_, v) -> v > 0.0 }

  val maxValue: Double
    get() = points.maxOfOrNull { (_, v) -> v } ?: 0.0
}

/** Paired pre-2020 vs. post-2020 disturbance summary for a single Whisp monitoring source. */
data class WhispBeforeAfterComparison(
  val key: String,
  val label: String,
  val before2020: Double?,
  val after2020: Double?,
) {
  val hasNonZeroValues: Boolean
    get() = (before2020 ?: 0.0) > 0.0 || (after2020 ?: 0.0) > 0.0
}

/** Single scalar dataset metric (tree cover, commodity overlap, or other contextual layer). */
data class WhispMetric(
  val key: String,
  val label: String,
  val rawValue: String,
  val numericValue: Double?,
)
