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

/** Classifies Whisp keys by what they measure: disturbances, commodities, tree cover. */
internal object WhispMetricKinds {
  internal fun yearlySeriesCategory(prefix: String): WhispYearlyCategory {
    val lower = prefix.lowercase()
    return when {
      lower.startsWith("gfc_loss") || lower.startsWith("tmf_def") || "deforestation" in lower ->
        WhispYearlyCategory.FOREST_LOSS
      lower.startsWith("tmf_deg") ||
        lower.startsWith("radd") ||
        lower.startsWith("glad") ||
        lower.startsWith("dist") -> WhispYearlyCategory.DEGRADATION_AND_ALERTS
      "fire" in lower -> WhispYearlyCategory.FIRE
      else -> WhispYearlyCategory.OTHER
    }
  }

  internal fun isDisturbanceKey(prefix: String): Boolean {
    val lower = prefix.lowercase()
    return lower.startsWith("gfc_loss") ||
      lower.startsWith("tmf_def") ||
      lower.startsWith("tmf_deg") ||
      lower.startsWith("radd") ||
      lower.startsWith("glad-l") ||
      lower.startsWith("glad-s2") ||
      lower.startsWith("dist") ||
      "fire" in lower ||
      "prodes" in lower ||
      "deter" in lower ||
      "logging" in lower
  }

  internal fun isCommodityKey(key: String): Boolean {
    val lower = key.lowercase()
    return "cocoa" in lower ||
      "coffee" in lower ||
      "oil_palm" in lower ||
      "palmoil" in lower ||
      "rubber" in lower ||
      "soy" in lower ||
      "crop" in lower ||
      "pasture" in lower ||
      "tmf_plant" in lower ||
      "perennial" in lower ||
      "annual" in lower ||
      "ag_gain" in lower ||
      "mining" in lower
  }

  internal fun isTreeCoverKey(key: String): Boolean {
    val lower = key.lowercase()
    return lower.startsWith("eufo") ||
      "treecover" in lower ||
      "_tc_" in lower ||
      lower.endsWith("_tc") ||
      "forest" in lower ||
      "primary" in lower ||
      "tmf_undist" in lower ||
      "tmf_regrowth" in lower ||
      "nat_reg" in lower ||
      "silviculture" in lower ||
      "planted" in lower ||
      "plantation" in lower ||
      lower.startsWith("ifl_") ||
      lower.startsWith("sbtn_natural")
  }
}
