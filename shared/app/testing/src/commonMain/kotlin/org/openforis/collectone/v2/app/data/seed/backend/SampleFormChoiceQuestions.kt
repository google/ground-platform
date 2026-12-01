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
package org.openforis.collectone.v2.app.data.seed.backend

/**
 * The choice questions (with their options) that the generated sample forms add, per sample form.
 */
internal object SampleFormChoiceQuestions {
  internal data class ChoiceOptionSpec(
    val value: String,
    val label: String,
    val colorHex: String,
    val imageUri: String,
  )

  internal data class ChoiceQuestionSpec(
    val name: String,
    val label: String,
    val hint: String,
    val isMultiSelect: Boolean,
    val defaultValue: String = "",
    val options: List<ChoiceOptionSpec>,
  )

  internal fun choiceQuestionsForForm(formId: String): List<ChoiceQuestionSpec> =
    when (formId) {
      "form-eudr-baseline" ->
        listOf(
          ChoiceQuestionSpec(
            name = "commodity_type",
            label = "Primary Regulated Commodity Crop",
            hint = "Select the EUDR Annex I commodity produced on this parcel.",
            isMultiSelect = false,
            defaultValue = "",
            options =
              listOf(
                ChoiceOptionSpec(
                  value = "coffee",
                  label = "Coffee (Coffea arabica / canephora)",
                  colorHex = "",
                  imageUri = "jr://images/commodity_type-coffee.png",
                ),
                ChoiceOptionSpec(
                  value = "cocoa",
                  label = "Cocoa (Theobroma cacao)",
                  colorHex = "",
                  imageUri = "jr://images/commodity_type-cocoa.png",
                ),
                ChoiceOptionSpec(
                  value = "timber",
                  label = "Timber / Agroforestry Wood",
                  colorHex = "",
                  imageUri = "jr://images/commodity_type-timber.png",
                ),
              ),
          ),
          ChoiceQuestionSpec(
            name = "certification_schemes",
            label = "Active Sustainability Certifications",
            hint = "Select all sustainability standards verified for this parcel.",
            isMultiSelect = true,
            defaultValue = "",
            options =
              listOf(
                ChoiceOptionSpec(
                  value = "rainforest_alliance",
                  label = "Rainforest Alliance / UTZ",
                  colorHex = "#2E7D32",
                  imageUri = "",
                ),
                ChoiceOptionSpec(
                  value = "organic_eu",
                  label = "EU / USDA Certified Organic",
                  colorHex = "#689F38",
                  imageUri = "",
                ),
                ChoiceOptionSpec(
                  value = "fairtrade",
                  label = "Fairtrade International",
                  colorHex = "#0288D1",
                  imageUri = "",
                ),
                ChoiceOptionSpec(
                  value = "carbon_verified",
                  label = "Plan Vivo / Gold Standard Carbon",
                  colorHex = "#00897B",
                  imageUri = "",
                ),
              ),
          ),
        )
      "form-household-interview" ->
        listOf(
          ChoiceQuestionSpec(
            name = "clean_cooking_energy",
            label = "Primary Household Cooking Fuel / Stove Type",
            hint = "Select the main stove technology used by the household.",
            isMultiSelect = false,
            defaultValue = "",
            options =
              listOf(
                ChoiceOptionSpec(
                  value = "improved_cookstove",
                  label = "Improved Fuelwood Rocket / Clay Cookstove",
                  colorHex = "",
                  imageUri = "jr://images/clean_cooking_energy-improved_cookstove.png",
                ),
                ChoiceOptionSpec(
                  value = "lpg_biogas",
                  label = "LPG / Biogas / Electric Clean Stove",
                  colorHex = "",
                  imageUri = "jr://images/clean_cooking_energy-lpg_biogas.png",
                ),
                ChoiceOptionSpec(
                  value = "three_stone_fire",
                  label = "Traditional Three-Stone Firewood Hearth",
                  colorHex = "",
                  imageUri = "jr://images/clean_cooking_energy-three_stone_fire.png",
                ),
              ),
          ),
          ChoiceQuestionSpec(
            name = "primary_livelihood_sources",
            label = "Household Livelihood & Income Sources",
            hint = "Select all income sources contributing to the household.",
            isMultiSelect = true,
            defaultValue = "",
            options =
              listOf(
                ChoiceOptionSpec(
                  value = "agroforestry_cocoa",
                  label = "Shade Coffee / Cocoa Agroforestry",
                  colorHex = "#388E3C",
                  imageUri = "",
                ),
                ChoiceOptionSpec(
                  value = "annual_food_crops",
                  label = "Food Crops (Maize, Beans, Cassava)",
                  colorHex = "#FBC02D",
                  imageUri = "",
                ),
                ChoiceOptionSpec(
                  value = "beekeeping",
                  label = "Apiculture / Forest Honey & Non-Timber Products",
                  colorHex = "#FFA000",
                  imageUri = "",
                ),
                ChoiceOptionSpec(
                  value = "tree_nursery_pes",
                  label = "Tree Seedling Nursery / Restoration Payments (PES)",
                  colorHex = "#00897B",
                  imageUri = "",
                ),
              ),
          ),
        )
      "form-shade-canopy-audit" ->
        listOf(
          ChoiceQuestionSpec(
            name = "canopy_stratum",
            label = "Dominant Shade Canopy Stratum",
            hint = "Select the vertical canopy stratum of the audited shade stand.",
            isMultiSelect = false,
            defaultValue = "",
            options =
              listOf(
                ChoiceOptionSpec(
                  value = "emergent",
                  label = "Emergent Native Overstory (> 18m)",
                  colorHex = "",
                  imageUri = "jr://images/canopy_stratum-emergent.png",
                ),
                ChoiceOptionSpec(
                  value = "mid_canopy",
                  label = "Mid-Canopy Shade Stratum (8-18m)",
                  colorHex = "",
                  imageUri = "jr://images/canopy_stratum-mid_canopy.png",
                ),
                ChoiceOptionSpec(
                  value = "understory",
                  label = "Understory Coffee & Shrub Stratum (< 8m)",
                  colorHex = "",
                  imageUri = "jr://images/canopy_stratum-understory.png",
                ),
              ),
          ),
          ChoiceQuestionSpec(
            name = "soil_moisture_class",
            label = "Topsoil Moisture Regime",
            hint = "Assess soil moisture beneath the leaf-litter layer.",
            isMultiSelect = false,
            defaultValue = "",
            options =
              listOf(
                ChoiceOptionSpec(
                  value = "dry",
                  label = "Dry / Cracked Surface",
                  colorHex = "#D84315",
                  imageUri = "",
                ),
                ChoiceOptionSpec(
                  value = "moist_well_drained",
                  label = "Moist & Well-Drained Loam",
                  colorHex = "#2E7D32",
                  imageUri = "",
                ),
                ChoiceOptionSpec(
                  value = "saturated",
                  label = "Waterlogged / Hydric",
                  colorHex = "#0277BD",
                  imageUri = "",
                ),
              ),
          ),
        )
      "form-deforestation-alert" ->
        listOf(
          ChoiceQuestionSpec(
            name = "alert_cause",
            label = "Verified Canopy Disturbance Cause",
            hint = "Select the primary ground-truthed driver of the GLAD alert.",
            isMultiSelect = false,
            defaultValue = "",
            options =
              listOf(
                ChoiceOptionSpec(
                  value = "windthrow",
                  label = "Natural Windthrow / Storm Branch Fall",
                  colorHex = "#0288D1",
                  imageUri = "",
                ),
                ChoiceOptionSpec(
                  value = "pruning",
                  label = "Scheduled Shade Tree Pollarding / Pruning",
                  colorHex = "#689F38",
                  imageUri = "",
                ),
                ChoiceOptionSpec(
                  value = "clearing",
                  label = "Unauthorized Canopy Clearing / Encroachment",
                  colorHex = "#C62828",
                  imageUri = "",
                ),
              ),
          ),
          ChoiceQuestionSpec(
            name = "disturbance_indicators",
            label = "Observed Forest Disturbance Signs",
            hint = "Select all disturbance indicators observed within the alert footprint.",
            isMultiSelect = true,
            defaultValue = "",
            options =
              listOf(
                ChoiceOptionSpec(
                  value = "none",
                  label = "None — Undisturbed Stand",
                  colorHex = "",
                  imageUri = "jr://images/disturbance_indicators-none.png",
                ),
                ChoiceOptionSpec(
                  value = "selective_logging",
                  label = "Selective Pole / Timber Cutting",
                  colorHex = "",
                  imageUri = "jr://images/disturbance_indicators-selective_logging.png",
                ),
                ChoiceOptionSpec(
                  value = "fire_charcoal",
                  label = "Charcoal Kiln / Fire Scars",
                  colorHex = "",
                  imageUri = "jr://images/disturbance_indicators-fire_charcoal.png",
                ),
              ),
          ),
        )
      "form-water-quality" ->
        listOf(
          ChoiceQuestionSpec(
            name = "effluent_treatment",
            label = "Active Effluent Treatment Stage",
            hint = "Select the primary wastewater treatment system operating today.",
            isMultiSelect = false,
            defaultValue = "",
            options =
              listOf(
                ChoiceOptionSpec(
                  value = "vetiver_wetland",
                  label = "Constructed Vetiver Grass Wetland",
                  colorHex = "",
                  imageUri = "jr://images/effluent_treatment-vetiver_wetland.png",
                ),
                ChoiceOptionSpec(
                  value = "settling_pond",
                  label = "Anaerobic Settling & Neutralization Lagoons",
                  colorHex = "",
                  imageUri = "jr://images/effluent_treatment-settling_pond.png",
                ),
                ChoiceOptionSpec(
                  value = "untreated",
                  label = "Direct Discharge / Overflow Observed",
                  colorHex = "",
                  imageUri = "jr://images/effluent_treatment-untreated.png",
                ),
              ),
          )
        )
      else ->
        listOf(
          ChoiceQuestionSpec(
            name = "pest_or_disease",
            label = "Observed Pest or Disease Category",
            hint = "Select the primary biological observation at this point.",
            isMultiSelect = false,
            defaultValue = "",
            options =
              listOf(
                ChoiceOptionSpec(
                  value = "berry_borer",
                  label = "Coffee Berry Borer (Hypothenemus hampei)",
                  colorHex = "",
                  imageUri = "jr://images/pest_or_disease-berry_borer.png",
                ),
                ChoiceOptionSpec(
                  value = "leaf_rust",
                  label = "Coffee Leaf Rust (Hemileia vastatrix)",
                  colorHex = "",
                  imageUri = "jr://images/pest_or_disease-leaf_rust.png",
                ),
                ChoiceOptionSpec(
                  value = "healthy",
                  label = "Beneficial Pollinators / Healthy Foliage",
                  colorHex = "",
                  imageUri = "jr://images/pest_or_disease-healthy.png",
                ),
              ),
          ),
          ChoiceQuestionSpec(
            name = "land_use",
            label = "Surrounding Land Cover Type",
            hint = "Select the land cover class immediately surrounding the sighting.",
            isMultiSelect = false,
            defaultValue = "",
            options =
              listOf(
                ChoiceOptionSpec(
                  value = "agroforestry_shade",
                  label = "Agroforestry / Shade-Grown Tree Crop",
                  colorHex = "#689F38",
                  imageUri = "",
                ),
                ChoiceOptionSpec(
                  value = "primary_forest",
                  label = "Primary / Intact Natural Forest",
                  colorHex = "#1B5E20",
                  imageUri = "",
                ),
                ChoiceOptionSpec(
                  value = "wetland_riparian",
                  label = "Wetland / Riparian Buffer",
                  colorHex = "#0288D1",
                  imageUri = "",
                ),
              ),
          ),
        )
    }
}
