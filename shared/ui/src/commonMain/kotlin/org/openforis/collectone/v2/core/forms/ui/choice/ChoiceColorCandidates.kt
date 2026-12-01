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
package org.openforis.collectone.v2.core.forms.ui.choice

import androidx.compose.ui.graphics.Color
import openforis.collectone.v1.forms.ControlDef
import openforis.collectone.v1.forms.FormDef
import openforis.collectone.v1.forms.ViewComponent

/**
 * The colors known for the answers of a form's choice questions: candidates collected from the form
 * definition, built-in fallbacks by question, and the match of an answer to one of them.
 */
internal object ChoiceColorCandidates {
  internal data class ChoiceColorCandidate(
    val value: String,
    val label: String,
    val colorHex: String,
    val color: Color,
  )

  internal fun matchSingleAnswer(
    rawAnswer: String,
    candidates: Map<String, ChoiceColorCandidate>,
  ): ResolvedChoiceAnswerColor? {
    val clean = rawAnswer.trim()
    if (clean.isEmpty()) return null
    val byValue = candidates[clean.lowercase()]
    if (byValue != null) {
      return ResolvedChoiceAnswerColor(
        label = clean,
        color = byValue.color,
        colorHex = byValue.colorHex,
      )
    }
    val beforeParen = clean.substringBefore(" (").trim()
    if (beforeParen != clean) {
      val byPrefix = candidates[beforeParen.lowercase()]
      if (byPrefix != null) {
        return ResolvedChoiceAnswerColor(
          label = clean,
          color = byPrefix.color,
          colorHex = byPrefix.colorHex,
        )
      }
    }
    val byLabel =
      candidates.values.firstOrNull {
        it.label.isNotBlank() && it.label.equals(clean, ignoreCase = true)
      }
    if (byLabel != null) {
      return ResolvedChoiceAnswerColor(
        label = clean,
        color = byLabel.color,
        colorHex = byLabel.colorHex,
      )
    }
    return null
  }

  internal fun collectCandidatesFromFormDef(
    formDef: FormDef,
    targetLeafName: String?,
  ): List<ChoiceColorCandidate> {
    val result = mutableListOf<ChoiceColorCandidate>()
    val model = formDef.model
    val defaultTranslations =
      model?.translations?.languages?.firstOrNull { it.is_default }?.strings
        ?: model?.translations?.languages?.firstOrNull()?.strings
        ?: emptyMap()

    val saveToFieldByProperty =
      model
        ?.bindings
        .orEmpty()
        .filter { it.entity_saveto.isNotBlank() }
        .associate {
          it.entity_saveto.trim().lowercase() to
            it.field_path.trim().substringAfterLast('/').lowercase()
        }
    val effectiveLeaf = targetLeafName?.let { saveToFieldByProperty[it] ?: it }

    val controls = mutableListOf<ControlDef>()
    fun walkComponents(components: List<ViewComponent>) {
      for (comp in components) {
        comp.control?.let { controls.add(it) }
        comp.group?.let { walkComponents(it.components) }
        comp.repeat?.let { walkComponents(it.components) }
      }
    }
    walkComponents(formDef.view?.components.orEmpty())

    val matchingInstanceIds = mutableSetOf<String>()
    for (control in controls) {
      val controlLeaf = control.field_ref.trim().substringAfterLast('/').lowercase()
      if (effectiveLeaf != null && controlLeaf != effectiveLeaf) continue
      for (choice in control.choices) {
        val hex = choice.properties["color"]?.trim()?.takeIf { it.isNotEmpty() } ?: continue
        val color = ChoiceImageRegistry.parseChoiceColor(hex) ?: continue
        val label =
          choice.label?.text?.takeIf { it.isNotBlank() }
            ?: choice.label?.text_id?.let { defaultTranslations[it]?.value_ }
            ?: choice.value_
        result.add(
          ChoiceColorCandidate(
            value = choice.value_,
            label = label,
            colorHex = hex,
            color = color,
          )
        )
      }
      control.itemset?.instance_id?.takeIf { it.isNotBlank() }?.let { matchingInstanceIds.add(it) }
    }

    for (instance in model?.secondary_instances.orEmpty()) {
      val instanceLeaf = instance.id.trim().lowercase()
      val matches =
        effectiveLeaf == null || instanceLeaf == effectiveLeaf || instance.id in matchingInstanceIds
      if (!matches) continue
      for (row in instance.rows) {
        val hex =
          row.fields["color"]?.scalar_value?.string_value?.trim()?.takeIf { it.isNotEmpty() }
            ?: continue
        val color = ChoiceImageRegistry.parseChoiceColor(hex) ?: continue
        val name =
          row.fields["name"]?.scalar_value?.string_value?.trim()?.takeIf { it.isNotEmpty() }
            ?: continue
        val itextId = row.fields["itextId"]?.scalar_value?.string_value?.trim()
        val label =
          row.fields["label"]?.scalar_value?.string_value?.trim()?.takeIf { it.isNotEmpty() }
            ?: itextId?.let { defaultTranslations[it]?.value_ }?.takeIf { it.isNotBlank() }
            ?: name
        result.add(
          ChoiceColorCandidate(
            value = name,
            label = label,
            colorHex = hex,
            color = color,
          )
        )
      }
    }
    return result
  }

  private fun candidate(value: String, label: String, colorHex: String): ChoiceColorCandidate =
    ChoiceColorCandidate(
      value = value,
      label = label,
      colorHex = colorHex,
      color = requireNotNull(ChoiceImageRegistry.parseChoiceColor(colorHex)),
    )

  private val LAND_USE_CANDIDATES =
    listOf(
      candidate("primary_forest", "Primary / Intact Natural Forest", "#1B5E20"),
      candidate("secondary_forest", "Secondary / Regenerating Forest", "#388E3C"),
      candidate("agroforestry_shade", "Agroforestry / Shade-Grown Tree Crop", "#689F38"),
      candidate("annual_cropland", "Annual Cropland", "#FBC02D"),
      candidate("pasture_grassland", "Pasture / Managed Grassland", "#AED581"),
      candidate("wetland_riparian", "Wetland / Riparian Buffer", "#0288D1"),
      candidate("settlement", "Settlement / Built-up Infrastructure", "#E64A19"),
      candidate("forest_land", "Forest land", "#3C8D40"),
      candidate("forest", "Forest land (≥10% canopy)", "#1B5E20"),
      candidate("agroforestry", "Shade agroforestry / perennial crop", "#689F38"),
      candidate("cropland", "Cropland", "#F9BF40"),
      candidate("grassland", "Grassland", "#F37C22"),
      candidate("wetlands", "Wetlands", "#2278CF"),
      candidate("wetland", "Wetland / riparian", "#0288D1"),
      candidate("settlements", "Settlements", "#D13135"),
      candidate("other_land", "Other land", "#8D6E63"),
      candidate("non_forest", "Non-forest", "#F37C22"),
    )

  internal val FALLBACK_CHOICE_COLORS_BY_QUESTION: Map<String, List<ChoiceColorCandidate>> =
    mapOf(
      "land_use" to LAND_USE_CANDIDATES,
      "land_use_class" to LAND_USE_CANDIDATES,
      "ipcc_land_use" to LAND_USE_CANDIDATES,
      "baseline_land_use_ipcc" to LAND_USE_CANDIDATES,
      "current_land_use_ipcc" to LAND_USE_CANDIDATES,
      "desk_land_cover" to LAND_USE_CANDIDATES,
      "field_land_cover" to LAND_USE_CANDIDATES,
      "land_cover" to LAND_USE_CANDIDATES,
      "disturbance_indicators" to
        listOf(
          candidate("none", "None — Undisturbed Stand", "#2E7D32"),
          candidate("selective_logging", "Selective Pole / Timber Cutting", "#8D6E63"),
          candidate("fire_charcoal", "Charcoal Kiln / Fire Scars", "#D84315"),
          candidate("livestock_grazing", "Livestock Browsing / Trampling", "#F9A825"),
          candidate("invasive_species", "Invasive Understory Shrubs (e.g., Lantana)", "#7B1FA2"),
        ),
      "disturbance_drivers" to
        listOf(
          candidate("agricultural_expansion", "Agricultural expansion", "#F9A825"),
          candidate("selective_logging", "Selective logging", "#8D6E63"),
          candidate("fire", "Fire / burn scar", "#D84315"),
          candidate("road_access", "New road or track", "#5C6BC0"),
        ),
      "deforestation_free" to
        listOf(
          candidate("yes", "Yes — intact or established prior to 2020", "#2E7D32"),
          candidate("no", "No — clearing detected after 2020", "#C62828"),
          candidate("uncertain", "Uncertain — cloud cover / needs field check", "#F9A825"),
          candidate("unknown", "Unknown", "#F9BF40"),
        ),
      "soil_moisture_class" to
        listOf(
          candidate("dry", "Dry / Cracked Surface", "#D84315"),
          candidate("moist_well_drained", "Moist & Well-Drained Loam", "#2E7D32"),
          candidate("saturated", "Waterlogged / Hydric", "#0277BD"),
        ),
      "canopy_health_rating" to
        listOf(
          candidate("very_poor", "1 - Severe Dieback", "#C62828"),
          candidate("poor", "2 - Moderate Stress", "#EF6C00"),
          candidate("fair", "3 - Acceptable", "#F9A825"),
          candidate("good", "4 - Vigorous Crown", "#689F38"),
          candidate("excellent", "5 - Optimal Closed Canopy", "#1B5E20"),
        ),
      "respondent_residency_status" to
        listOf(
          candidate(
            "resident_full_time",
            "Full-Time Resident (Present >= 9 months/year)",
            "#2E7D32",
          ),
          candidate(
            "seasonal_migrant",
            "Seasonal Labor Migrant (Present 3-8 months/year)",
            "#F9A825",
          ),
          candidate("relocated", "Relocated to Another Village / Urban Center", "#1565C0"),
        ),
      "primary_livelihood_sources" to
        listOf(
          candidate("agroforestry_cocoa", "Shade Coffee / Cocoa Agroforestry", "#388E3C"),
          candidate("annual_food_crops", "Food Crops (Maize, Beans, Cassava)", "#FBC02D"),
          candidate("beekeeping", "Apiculture / Forest Honey & Non-Timber Products", "#FFA000"),
          candidate(
            "tree_nursery_pes",
            "Tree Seedling Nursery / Restoration Payments (PES)",
            "#00897B",
          ),
          candidate("off_farm_wage", "Local Off-Farm Wage Labor / Trade", "#5C6BC0"),
        ),
      "certification_schemes" to
        listOf(
          candidate("rainforest_alliance", "Rainforest Alliance / UTZ", "#2E7D32"),
          candidate("organic_eu", "EU / USDA Certified Organic", "#689F38"),
          candidate("fairtrade", "Fairtrade International", "#0288D1"),
          candidate("carbon_verified", "Plan Vivo / Gold Standard Carbon", "#00897B"),
        ),
      "alert_cause" to
        listOf(
          candidate("windthrow", "Natural Windthrow / Storm Branch Fall", "#0288D1"),
          candidate("pruning", "Scheduled Shade Tree Pollarding / Pruning", "#689F38"),
          candidate("clearing", "Unauthorized Canopy Clearing / Encroachment", "#C62828"),
        ),
    )
}
