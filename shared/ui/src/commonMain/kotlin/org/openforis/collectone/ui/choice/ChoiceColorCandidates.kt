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
package org.openforis.collectone.ui.choice

import androidx.compose.ui.graphics.Color
import org.openforis.collectone.proto.forms.ControlDef
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.ViewComponent
import org.openforis.collectone.ui.AppAccentColors
import org.openforis.collectone.ui.AppStaticColors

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
    val beforeParen = clean.substringBefore(" (").trim().takeIf { it != clean }
    val matched =
      candidates[clean.lowercase()]
        ?: beforeParen?.let { candidates[it.lowercase()] }
        ?: candidates.values.firstOrNull {
          it.label.isNotBlank() && it.label.equals(clean, ignoreCase = true)
        }
    return matched?.let {
      ResolvedChoiceAnswerColor(label = clean, color = it.color, colorHex = it.colorHex)
    }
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
    val effectiveLeaf = resolveEffectiveLeaf(model, targetLeafName)
    val controls = collectControls(formDef.view?.components.orEmpty())
    val matchingInstanceIds =
      collectControlChoiceCandidates(controls, effectiveLeaf, defaultTranslations, result)
    collectSecondaryInstanceCandidates(
      model?.secondary_instances.orEmpty(),
      effectiveLeaf,
      matchingInstanceIds,
      defaultTranslations,
      result,
    )
    return result
  }

  private fun resolveEffectiveLeaf(
    model: org.openforis.collectone.proto.forms.ModelDef?,
    targetLeafName: String?,
  ): String? {
    if (targetLeafName == null) return null
    val saveToFieldByProperty =
      model
        ?.bindings
        .orEmpty()
        .filter { it.entity_saveto.isNotBlank() }
        .associate {
          it.entity_saveto.trim().lowercase() to
            it.field_path.trim().substringAfterLast('/').lowercase()
        }
    return saveToFieldByProperty[targetLeafName] ?: targetLeafName
  }

  private fun collectControls(components: List<ViewComponent>): List<ControlDef> {
    val controls = mutableListOf<ControlDef>()
    fun walk(list: List<ViewComponent>) {
      for (comp in list) {
        comp.control?.let { controls.add(it) }
        comp.group?.let { walk(it.components) }
        comp.repeat?.let { walk(it.components) }
      }
    }
    walk(components)
    return controls
  }

  private fun collectControlChoiceCandidates(
    controls: List<ControlDef>,
    effectiveLeaf: String?,
    defaultTranslations: Map<String, org.openforis.collectone.proto.forms.LocalizedString>,
    result: MutableList<ChoiceColorCandidate>,
  ): Set<String> {
    val matchingInstanceIds = mutableSetOf<String>()
    for (control in controls) {
      val controlLeaf = control.field_ref.trim().substringAfterLast('/').lowercase()
      if (effectiveLeaf != null && controlLeaf != effectiveLeaf) continue
      control.choices.mapNotNullTo(result) { choice ->
        choiceToCandidate(choice, defaultTranslations)
      }
      control.itemset?.instance_id?.takeIf { it.isNotBlank() }?.let { matchingInstanceIds.add(it) }
    }
    return matchingInstanceIds
  }

  private fun choiceToCandidate(
    choice: org.openforis.collectone.proto.forms.ChoiceItem,
    defaultTranslations: Map<String, org.openforis.collectone.proto.forms.LocalizedString>,
  ): ChoiceColorCandidate? {
    val hex = choice.properties["color"]?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val color = ChoiceImageRegistry.parseChoiceColor(hex) ?: return null
    val label =
      choice.label?.text?.takeIf { it.isNotBlank() }
        ?: choice.label?.text_id?.let { defaultTranslations[it]?.value_ }
        ?: choice.value_
    return ChoiceColorCandidate(value = choice.value_, label = label, colorHex = hex, color = color)
  }

  private fun collectSecondaryInstanceCandidates(
    instances: List<org.openforis.collectone.proto.forms.SecondaryInstance>,
    effectiveLeaf: String?,
    matchingInstanceIds: Set<String>,
    defaultTranslations: Map<String, org.openforis.collectone.proto.forms.LocalizedString>,
    result: MutableList<ChoiceColorCandidate>,
  ) {
    for (instance in instances) {
      val instanceLeaf = instance.id.trim().lowercase()
      val matches =
        effectiveLeaf == null || instanceLeaf == effectiveLeaf || instance.id in matchingInstanceIds
      if (!matches) continue
      instance.rows.mapNotNullTo(result) { row ->
        secondaryRowToCandidate(row, defaultTranslations)
      }
    }
  }

  private fun secondaryRowToCandidate(
    row: org.openforis.collectone.proto.forms.RecordNode,
    defaultTranslations: Map<String, org.openforis.collectone.proto.forms.LocalizedString>,
  ): ChoiceColorCandidate? {
    val hex =
      row.fields["color"]?.scalar_value?.string_value?.trim()?.takeIf { it.isNotEmpty() }
        ?: return null
    val color = ChoiceImageRegistry.parseChoiceColor(hex) ?: return null
    val name =
      row.fields["name"]?.scalar_value?.string_value?.trim()?.takeIf { it.isNotEmpty() }
        ?: return null
    val itextId = row.fields["itextId"]?.scalar_value?.string_value?.trim()
    val label =
      row.fields["label"]?.scalar_value?.string_value?.trim()?.takeIf { it.isNotEmpty() }
        ?: itextId?.let { defaultTranslations[it]?.value_ }?.takeIf { it.isNotBlank() }
        ?: name
    return ChoiceColorCandidate(value = name, label = label, colorHex = hex, color = color)
  }

  private fun candidate(value: String, label: String, color: Color): ChoiceColorCandidate =
    ChoiceColorCandidate(
      value = value,
      label = label,
      colorHex = AppAccentColors.toHexRgb(color),
      color = color,
    )

  private val LAND_USE_CANDIDATES =
    listOf(
      candidate(
        "primary_forest",
        "Primary / Intact Natural Forest",
        AppAccentColors.DeepForestGreen,
      ),
      candidate("secondary_forest", "Secondary / Regenerating Forest", AppAccentColors.CanopyGreen),
      candidate(
        "agroforestry_shade",
        "Agroforestry / Shade-Grown Tree Crop",
        AppAccentColors.AgroforestryGreen,
      ),
      candidate("annual_cropland", "Annual Cropland", AppAccentColors.CroplandYellow),
      candidate("pasture_grassland", "Pasture / Managed Grassland", AppAccentColors.PastureGreen),
      candidate("wetland_riparian", "Wetland / Riparian Buffer", AppAccentColors.SkyBlue),
      candidate(
        "settlement",
        "Settlement / Built-up Infrastructure",
        AppAccentColors.SettlementOrange,
      ),
      candidate("forest_land", "Forest land", AppStaticColors.Green),
      candidate("forest", "Forest land (≥10% canopy)", AppAccentColors.DeepForestGreen),
      candidate(
        "agroforestry",
        "Shade agroforestry / perennial crop",
        AppAccentColors.AgroforestryGreen,
      ),
      candidate("cropland", "Cropland", AppStaticColors.Yellow),
      candidate("grassland", "Grassland", AppStaticColors.Orange),
      candidate("wetlands", "Wetlands", AppStaticColors.Blue),
      candidate("wetland", "Wetland / riparian", AppAccentColors.SkyBlue),
      candidate("settlements", "Settlements", AppStaticColors.Red),
      candidate("other_land", "Other land", AppAccentColors.TimberBrown),
      candidate("non_forest", "Non-forest", AppStaticColors.Orange),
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
          candidate("none", "None — Undisturbed Stand", AppAccentColors.ForestGreen),
          candidate(
            "selective_logging",
            "Selective Pole / Timber Cutting",
            AppAccentColors.TimberBrown,
          ),
          candidate("fire_charcoal", "Charcoal Kiln / Fire Scars", AppAccentColors.FireOrange),
          candidate(
            "livestock_grazing",
            "Livestock Browsing / Trampling",
            AppAccentColors.AmberYellow,
          ),
          candidate(
            "invasive_species",
            "Invasive Understory Shrubs (e.g., Lantana)",
            AppAccentColors.DeepPurple,
          ),
        ),
      "disturbance_drivers" to
        listOf(
          candidate(
            "agricultural_expansion",
            "Agricultural expansion",
            AppAccentColors.AmberYellow,
          ),
          candidate("selective_logging", "Selective logging", AppAccentColors.TimberBrown),
          candidate("fire", "Fire / burn scar", AppAccentColors.FireOrange),
          candidate("road_access", "New road or track", AppAccentColors.SoftIndigo),
        ),
      "deforestation_free" to
        listOf(
          candidate(
            "yes",
            "Yes — intact or established prior to 2020",
            AppAccentColors.ForestGreen,
          ),
          candidate("no", "No — clearing detected after 2020", AppAccentColors.CrimsonRed),
          candidate(
            "uncertain",
            "Uncertain — cloud cover / needs field check",
            AppAccentColors.AmberYellow,
          ),
          candidate("unknown", "Unknown", AppStaticColors.Yellow),
        ),
      "soil_moisture_class" to
        listOf(
          candidate("dry", "Dry / Cracked Surface", AppAccentColors.FireOrange),
          candidate("moist_well_drained", "Moist & Well-Drained Loam", AppAccentColors.ForestGreen),
          candidate("saturated", "Waterlogged / Hydric", AppAccentColors.DeepWaterBlue),
        ),
      "canopy_health_rating" to
        listOf(
          candidate("very_poor", "1 - Severe Dieback", AppAccentColors.CrimsonRed),
          candidate("poor", "2 - Moderate Stress", AppAccentColors.DegradationOrange),
          candidate("fair", "3 - Acceptable", AppAccentColors.AmberYellow),
          candidate("good", "4 - Vigorous Crown", AppAccentColors.AgroforestryGreen),
          candidate("excellent", "5 - Optimal Closed Canopy", AppAccentColors.DeepForestGreen),
        ),
      "respondent_residency_status" to
        listOf(
          candidate(
            "resident_full_time",
            "Full-Time Resident (Present >= 9 months/year)",
            AppAccentColors.ForestGreen,
          ),
          candidate(
            "seasonal_migrant",
            "Seasonal Labor Migrant (Present 3-8 months/year)",
            AppAccentColors.AmberYellow,
          ),
          candidate(
            "relocated",
            "Relocated to Another Village / Urban Center",
            AppAccentColors.CobaltBlue,
          ),
        ),
      "primary_livelihood_sources" to
        listOf(
          candidate(
            "agroforestry_cocoa",
            "Shade Coffee / Cocoa Agroforestry",
            AppAccentColors.CanopyGreen,
          ),
          candidate(
            "annual_food_crops",
            "Food Crops (Maize, Beans, Cassava)",
            AppAccentColors.CroplandYellow,
          ),
          candidate(
            "beekeeping",
            "Apiculture / Forest Honey & Non-Timber Products",
            AppAccentColors.HoneyAmber,
          ),
          candidate(
            "tree_nursery_pes",
            "Tree Seedling Nursery / Restoration Payments (PES)",
            AppAccentColors.Teal,
          ),
          candidate(
            "off_farm_wage",
            "Local Off-Farm Wage Labor / Trade",
            AppAccentColors.SoftIndigo,
          ),
        ),
      "certification_schemes" to
        listOf(
          candidate(
            "rainforest_alliance",
            "Rainforest Alliance / UTZ",
            AppAccentColors.ForestGreen,
          ),
          candidate(
            "organic_eu",
            "EU / USDA Certified Organic",
            AppAccentColors.AgroforestryGreen,
          ),
          candidate("fairtrade", "Fairtrade International", AppAccentColors.SkyBlue),
          candidate(
            "carbon_verified",
            "Plan Vivo / Gold Standard Carbon",
            AppAccentColors.Teal,
          ),
        ),
      "alert_cause" to
        listOf(
          candidate("windthrow", "Natural Windthrow / Storm Branch Fall", AppAccentColors.SkyBlue),
          candidate(
            "pruning",
            "Scheduled Shade Tree Pollarding / Pruning",
            AppAccentColors.AgroforestryGreen,
          ),
          candidate(
            "clearing",
            "Unauthorized Canopy Clearing / Encroachment",
            AppAccentColors.CrimsonRed,
          ),
        ),
    )
}
