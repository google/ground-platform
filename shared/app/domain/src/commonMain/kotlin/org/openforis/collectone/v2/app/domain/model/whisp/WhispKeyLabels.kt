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

/** Display labels of Whisp risk, indicator, and yearly series keys. */
internal object WhispKeyLabels {
  internal fun riskLabel(key: String): String =
    when (key.lowercase()) {
      "risk_pcrop" -> "Perennial crops"
      "risk_acrop" -> "Annual crops"
      "risk_timber" -> "Timber"
      else -> WhispAnalysis.humanizeWhispKey(key.removePrefix("risk_").removePrefix("RISK_"))
    }

  internal fun indicatorLabel(key: String): String {
    val stripped =
      WhispPropertiesParser.INDICATOR_REGEX.matchEntire(key)?.groupValues?.get(2) ?: key
    return when (stripped.lowercase()) {
      "treecover" -> "Tree cover (2020)"
      "commodities" -> "Commodities"
      "disturbance_before_2020" -> "Disturbance before 2020"
      "disturbance_after_2020" -> "Disturbance after 2020"
      "primary_2020" -> "Primary forest (2020)"
      "nat_reg_forest_2020" -> "Naturally regenerating forest (2020)"
      "planted_plantations_2020" -> "Planted / plantations (2020)"
      "planted_plantations_after_2020" -> "Planted / plantations after 2020"
      "treecover_after_2020" -> "Tree cover after 2020"
      "agri_after_2020" -> "Agriculture after 2020"
      "logging_concession_before_2020" -> "Logging concession before 2020"
      "other_land_2020" -> "Other land (2020)"
      "other_land_gain_after_2020" -> "Other land gain after 2020"
      "planted_forest_2020" -> "Planted forest (2020)"
      "cropland_2020" -> "Cropland (2020)"
      "plantation_forest_2020" -> "Plantation forest (2020)"
      "plantation_forest_gain_after_2020" -> "Plantation forest gain after 2020"
      else -> WhispAnalysis.humanizeWhispKey(stripped)
    }
  }

  internal fun yearlySeriesLabel(prefix: String): String =
    when (prefix.lowercase()) {
      "gfc_loss_year",
      "gfc_loss" -> "GFC tree cover loss"
      "tmf_def" -> "TMF deforestation"
      "tmf_deg" -> "TMF degradation"
      "radd_year",
      "radd" -> "RADD radar alerts"
      "glad-l_year",
      "glad-l" -> "GLAD-L alerts"
      "glad-s2_year",
      "glad-s2" -> "GLAD-S2 alerts"
      "dist_year",
      "dist" -> "DIST alerts"
      "modis_fire" -> "MODIS fire"
      "esa_fire" -> "ESA burned area"
      else -> WhispAnalysis.humanizeWhispKey(prefix.removeSuffix("_year"))
    }
}
