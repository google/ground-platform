/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.ui

import org.openforis.collectone.core.forms.model.FormDefinition
import org.openforis.collectone.core.forms.model.FormRecordInstance
import org.openforis.collectone.core.forms.serialization.TextProtoSerializer

/**
 * Catalog of swappable workbench example forms for the Collect One mobile workbench.
 *
 * Covers the five core field data collection and entity-centric workflows:
 * 1. [SINGLE_POINT_LAND_USE]: Simple single-point collection (pan allowed, <=10m GPS accuracy) +
 *    land use classification.
 * 2. [SAMPLE_PLOTS_FOREST_ASSESSMENT]: Predefined sample plot entities (`sample_plots`) + forest
 *    assessment (entity selection, canopy photo, basal area, canopy cover, regeneration).
 * 3. [COMMODITY_PERIMETER_AND_CENTER]: Forest-risk commodity plot perimeter (`geoshape` with GPS
 *    override / pan allowed while walking) + plot center (`geopoint` with no pan allowed and strict
 *    <=5m GPS accuracy).
 * 4. [HOUSEHOLD_SURVEY_PAST_INDIVIDUALS]: Household longitudinal survey preloaded with an entity
 *    list of past individuals (`past_individuals`) for respondent lookup and roster reconciliation.
 * 5. [ALL_FIELD_TYPES]: Comprehensive showcase of all XForms / ProtoForms field types (`string`,
 *    `multiline`, `int`, `decimal`, `boolean`, `date`, `time`, `dateTime`, `select1`, `likert`,
 *    `select`, `range`, `rank`, `geopoint`, `geotrace`, `geoshape`, photo `upload`, `trigger`, and
 *    `calculate`), ending with species questions built from cascading multi-selects over a made-up
 *    taxonomy (genus, then species, then subspecies), each with an "Other" choice that reveals a
 *    text question.
 */
enum class WorkbenchExampleForm(
  val id: String,
  val shortLabel: String,
  val title: String,
  val subtitle: String,
  val badgeText: String,
  val requiresEntity: Boolean,
  val formTextProto: String,
  val sampleInstanceTextProto: String,
) {
  SINGLE_POINT_LAND_USE(
    id = "single_point_land_use",
    shortLabel = "1. Single Point + Land Use",
    title = "Simple Point & Land Use Observation",
    subtitle =
      "Single geopoint (pan allowed via placement-map, <=10m GPS accuracy required) + IPCC land use.",
    badgeText = "Pan Allowed • <=10m GPS",
    requiresEntity = false,
    formTextProto =
      """
      form_id: "single_point_land_use"
      title: "Simple Point & Land Use Observation"
      version: "2026092401"
      model {
        primary_instance {
          record_schema {
            name: "data"
            title: "Simple Point & Land Use Observation"
            fields { name: "sample_point" type: TYPE_GEOPOINT }
            fields { name: "land_use" type: TYPE_SELECT_ONE }
            fields { name: "observer_note" type: TYPE_STRING }
          }
        }
        secondary_instances {
          id: "land_use"
          rows {
            fields {
              key: "label"
              value { scalar_value { string_value: "Primary / Intact Natural Forest" } }
            }
            fields { key: "name" value { scalar_value { string_value: "primary_forest" } } }
            fields { key: "color" value { scalar_value { string_value: "#1B5E20" } } }
          }
          rows {
            fields {
              key: "label"
              value { scalar_value { string_value: "Secondary / Regenerating Forest" } }
            }
            fields { key: "name" value { scalar_value { string_value: "secondary_forest" } } }
            fields { key: "color" value { scalar_value { string_value: "#388E3C" } } }
          }
          rows {
            fields {
              key: "label"
              value { scalar_value { string_value: "Agroforestry / Shade-Grown Tree Crop" } }
            }
            fields { key: "name" value { scalar_value { string_value: "agroforestry_shade" } } }
            fields { key: "color" value { scalar_value { string_value: "#689F38" } } }
          }
          rows {
            fields {
              key: "label"
              value { scalar_value { string_value: "Annual Cropland / Cultivated Agriculture" } }
            }
            fields { key: "name" value { scalar_value { string_value: "annual_cropland" } } }
            fields { key: "color" value { scalar_value { string_value: "#FBC02D" } } }
          }
          rows {
            fields {
              key: "label"
              value { scalar_value { string_value: "Grazing Pasture / Grassland" } }
            }
            fields { key: "name" value { scalar_value { string_value: "pasture_grassland" } } }
            fields { key: "color" value { scalar_value { string_value: "#AED581" } } }
          }
          rows {
            fields {
              key: "label"
              value { scalar_value { string_value: "Wetland / Riparian Buffer" } }
            }
            fields { key: "name" value { scalar_value { string_value: "wetland_riparian" } } }
            fields { key: "color" value { scalar_value { string_value: "#0288D1" } } }
          }
          rows {
            fields {
              key: "label"
              value { scalar_value { string_value: "Built-Up / Rural Settlement" } }
            }
            fields { key: "name" value { scalar_value { string_value: "settlement" } } }
            fields { key: "color" value { scalar_value { string_value: "#E64A19" } } }
          }
        }
        bindings {
          field_path: "sample_point"
          type: TYPE_GEOPOINT
          constraint_expression: "string-length(.) = 0 or number(selected-at(., 3)) <= 10.0"
          required_expression: "true()"
          constraint_message: "GPS accuracy must be 10.0m or better when capturing GPS coordinates."
          entity_saveto: "geometry"
          foreign_attributes { qualified_name: "accuracyThreshold" value: "10.0" }
        }
        bindings {
          field_path: "land_use"
          type: TYPE_SELECT_ONE
          required_expression: "true()"
          entity_saveto: "land_use"
        }
        bindings { field_path: "observer_note" type: TYPE_STRING entity_saveto: "observer_note" }
        entities {
          dataset: "land_use_observations"
          create_condition: "1"
          property_mappings { entity_property: "geometry" source_field_path: "sample_point" }
          property_mappings { entity_property: "land_use" source_field_path: "land_use" }
          property_mappings { entity_property: "observer_note" source_field_path: "observer_note" }
        }
        entities_version: "2024.1.0"
      }
      view {
        components {
          control {
            field_ref: "sample_point"
            type: CONTROL_INPUT
            label { text: "Observation Point Location" }
            hint {
              text: "Pan map crosshair to adjust position, or capture via GPS (requires <= 10m accuracy when using GPS)."
            }
            appearance: "placement-map"
            geo_config { accuracy_threshold_meters: 10.0 }
          }
        }
        components {
          control {
            field_ref: "land_use"
            type: CONTROL_SELECT_ONE
            label { text: "Primary Land Use Classification" }
            hint {
              text: "Select the dominant land cover / land use within a 20m radius of the point."
            }
            itemset { instance_id: "land_use" value_ref: "name" label_ref: "label" }
          }
        }
        components {
          control {
            field_ref: "observer_note"
            type: CONTROL_INPUT
            label { text: "Brief Field Note (Optional)" }
          }
        }
      }
      """
        .trimIndent(),
    sampleInstanceTextProto =
      """
      form_id: "single_point_land_use"
      form_version: "2026092401"
      data {
        fields {
          key: "sample_point"
          value {
            scalar_value {
              geopoint_value {
                latitude: -1.292066
                longitude: 36.821946
                altitude_meters: 1680.0
                accuracy_meters: 6.4
              }
            }
          }
        }
        fields { key: "land_use" value { scalar_value { string_value: "agroforestry_shade" } } }
        fields {
          key: "observer_note"
          value {
            scalar_value {
              string_value: "Mature Grevillea and Markhamia shade trees bordering terraced coffee plot."
            }
          }
        }
      }
      """
        .trimIndent(),
  ),
  SAMPLE_PLOTS_FOREST_ASSESSMENT(
    id = "sample_plots_forest_assessment",
    shortLabel = "2. Sample Plots & Forest Assessment",
    title = "Sample Plot Entity & Forest Stand Assessment",
    subtitle =
      "Selects from predefined sample plot entities (`sample_plots`), captures canopy photo, canopy cover, basal area, and disturbances.",
    badgeText = "Predefined Plot Entities + Photo",
    requiresEntity = true,
    formTextProto =
      """
      form_id: "sample_plots_forest_assessment"
      title: "Sample Plot Entity & Forest Stand Assessment"
      version: "2026092401"
      model {
        primary_instance {
          record_schema {
            name: "data"
            title: "Sample Plot Entity & Forest Stand Assessment"
            fields { name: "sample_plot_entity" type: TYPE_SELECT_ONE }
            fields { name: "selected_plot_stratum" type: TYPE_STRING }
            fields { name: "selected_plot_elevation" type: TYPE_STRING }
            fields { name: "canopy_photo" type: TYPE_BINARY }
            fields { name: "canopy_stratum" type: TYPE_SELECT_ONE }
            fields { name: "canopy_cover_pct" type: TYPE_INT32 }
            fields { name: "dominant_species" type: TYPE_STRING }
            fields { name: "stand_basal_area_m2_ha" type: TYPE_DOUBLE }
            fields { name: "regenerating_saplings_count" type: TYPE_INT32 }
            fields { name: "disturbance_indicators" type: TYPE_SELECT_MULTIPLE }
            fields { name: "assessment_notes" type: TYPE_STRING }
          }
        }
        secondary_instances {
          id: "sample_plots"
          uri: "jr://file-csv/sample_plots.csv"
          rows {
            fields {
              key: "name"
              value { scalar_value { string_value: "00000016-cc1f-5125-8841-166ab5b5f68f" } }
            }
            fields {
              key: "label"
              value {
                scalar_value {
                  string_value: "Plot SP-01 • Upper Montane Buffer (-1.2889, 36.8194)"
                }
              }
            }
            fields {
              key: "stratum"
              value { scalar_value { string_value: "Montane Moist Indigenous Forest" } }
            }
            fields { key: "elevation_m" value { scalar_value { string_value: "1840m" } } }
          }
          rows {
            fields {
              key: "name"
              value { scalar_value { string_value: "00000017-d1a0-51d3-a686-e6ca450c23b2" } }
            }
            fields {
              key: "label"
              value {
                scalar_value {
                  string_value: "Plot SP-02 • Riparian Gallery Transect (-1.2934, 36.8248)"
                }
              }
            }
            fields {
              key: "stratum"
              value { scalar_value { string_value: "Riparian Corridor Restoration" } }
            }
            fields { key: "elevation_m" value { scalar_value { string_value: "1715m" } } }
          }
          rows {
            fields {
              key: "name"
              value { scalar_value { string_value: "00000018-4d16-5ab7-a57d-7dae5949cb7a" } }
            }
            fields {
              key: "label"
              value {
                scalar_value {
                  string_value: "Plot SP-03 • Shade Agroforestry Core (-1.2961, 36.8172)"
                }
              }
            }
            fields {
              key: "stratum"
              value { scalar_value { string_value: "Multi-Strata Shade Coffee" } }
            }
            fields { key: "elevation_m" value { scalar_value { string_value: "1690m" } } }
          }
          rows {
            fields {
              key: "name"
              value { scalar_value { string_value: "00000019-882d-5830-a254-1fe5abf727e3" } }
            }
            fields {
              key: "label"
              value {
                scalar_value {
                  string_value: "Plot SP-04 • Community Forest Edge (-1.2855, 36.8271)"
                }
              }
            }
            fields {
              key: "stratum"
              value { scalar_value { string_value: "Secondary Enrichment Planting" } }
            }
            fields { key: "elevation_m" value { scalar_value { string_value: "1795m" } } }
          }
          rows {
            fields {
              key: "name"
              value { scalar_value { string_value: "0000001a-f05a-503e-9697-12c420a33cdb" } }
            }
            fields {
              key: "label"
              value {
                scalar_value {
                  string_value: "Plot SP-05 • Ridge Benchmark Control (-1.2908, 36.8130)"
                }
              }
            }
            fields {
              key: "stratum"
              value { scalar_value { string_value: "Intact Reference Stand" } }
            }
            fields { key: "elevation_m" value { scalar_value { string_value: "1910m" } } }
          }
        }
        secondary_instances {
          id: "disturbance_indicators"
          rows {
            fields { key: "name" value { scalar_value { string_value: "none" } } }
            fields {
              key: "label"
              value { scalar_value { string_value: "None — Undisturbed Stand" } }
            }
            fields { key: "color" value { scalar_value { string_value: "#2E7D32" } } }
          }
          rows {
            fields { key: "name" value { scalar_value { string_value: "selective_logging" } } }
            fields {
              key: "label"
              value { scalar_value { string_value: "Selective Pole / Timber Cutting" } }
            }
            fields { key: "color" value { scalar_value { string_value: "#8D6E63" } } }
          }
          rows {
            fields { key: "name" value { scalar_value { string_value: "fire_charcoal" } } }
            fields {
              key: "label"
              value { scalar_value { string_value: "Charcoal Kiln / Fire Scars" } }
            }
            fields { key: "color" value { scalar_value { string_value: "#D84315" } } }
          }
          rows {
            fields { key: "name" value { scalar_value { string_value: "livestock_grazing" } } }
            fields {
              key: "label"
              value { scalar_value { string_value: "Livestock Browsing / Trampling" } }
            }
            fields { key: "color" value { scalar_value { string_value: "#F9A825" } } }
          }
          rows {
            fields { key: "name" value { scalar_value { string_value: "invasive_species" } } }
            fields {
              key: "label"
              value { scalar_value { string_value: "Invasive Understory Shrubs (e.g., Lantana)" } }
            }
            fields { key: "color" value { scalar_value { string_value: "#7B1FA2" } } }
          }
        }
        secondary_instances {
          id: "canopy_stratum"
          rows {
            fields {
              key: "label"
              value { scalar_value { string_value: "Emergent Tree Canopy (> 30m)" } }
            }
            fields {
              key: "collectone_image"
              value { scalar_value { string_value: "jr://images/canopy_stratum-emergent.png" } }
            }
            fields { key: "name" value { scalar_value { string_value: "emergent" } } }
          }
          rows {
            fields {
              key: "label"
              value { scalar_value { string_value: "Dominant Main Canopy (15-30m)" } }
            }
            fields {
              key: "collectone_image"
              value { scalar_value { string_value: "jr://images/canopy_stratum-canopy.png" } }
            }
            fields { key: "name" value { scalar_value { string_value: "canopy" } } }
          }
          rows {
            fields {
              key: "label"
              value { scalar_value { string_value: "Sub-Canopy / Understory (5-15m)" } }
            }
            fields {
              key: "collectone_image"
              value { scalar_value { string_value: "jr://images/canopy_stratum-understory.png" } }
            }
            fields { key: "name" value { scalar_value { string_value: "understory" } } }
          }
          rows {
            fields {
              key: "label"
              value { scalar_value { string_value: "Ground Flora / Shrub Layer (< 5m)" } }
            }
            fields {
              key: "collectone_image"
              value { scalar_value { string_value: "jr://images/canopy_stratum-ground_cover.png" } }
            }
            fields { key: "name" value { scalar_value { string_value: "ground_cover" } } }
          }
        }
        bindings {
          field_path: "sample_plot_entity"
          type: TYPE_SELECT_ONE
          required_expression: "true()"
        }
        bindings {
          field_path: "canopy_stratum"
          type: TYPE_SELECT_ONE
          required_expression: "true()"
        }
        bindings {
          field_path: "selected_plot_stratum"
          type: TYPE_STRING
          read_only: true
          calculate_expression: "instance('sample_plots')/root/item[name = /data/sample_plot_entity]/stratum"
        }
        bindings {
          field_path: "selected_plot_elevation"
          type: TYPE_STRING
          read_only: true
          calculate_expression: "instance('sample_plots')/root/item[name = /data/sample_plot_entity]/elevation_m"
        }
        bindings { field_path: "canopy_photo" type: TYPE_BINARY required_expression: "true()" }
        bindings {
          field_path: "canopy_cover_pct"
          type: TYPE_INT32
          constraint_expression: ". >= 0 and . <= 100"
          required_expression: "true()"
          constraint_message: "Canopy cover must be between 0% and 100%."
          entity_saveto: "canopy_cover_pct"
        }
        bindings {
          field_path: "dominant_species"
          type: TYPE_STRING
          required_expression: "true()"
          entity_saveto: "dominant_species"
        }
        bindings {
          field_path: "stand_basal_area_m2_ha"
          type: TYPE_DOUBLE
          constraint_expression: ". >= 0 and . <= 120"
          required_expression: "true()"
          constraint_message: "Basal area must be between 0 and 120 m2/ha."
        }
        bindings {
          field_path: "regenerating_saplings_count"
          type: TYPE_INT32
          constraint_expression: ". >= 0"
          required_expression: "true()"
        }
        bindings { field_path: "disturbance_indicators" type: TYPE_SELECT_MULTIPLE }
        bindings { field_path: "assessment_notes" type: TYPE_STRING }
        bindings {
          field_path: "orx:meta/entities:entity/@id"
          calculate_expression: "/data/sample_plot_entity"
        }
        entities {
          dataset: "sample_plots"
          update_condition: "1"
          property_mappings {
            entity_property: "canopy_cover_pct"
            source_field_path: "canopy_cover_pct"
          }
          property_mappings {
            entity_property: "dominant_species"
            source_field_path: "dominant_species"
          }
        }
        entities_version: "2024.1.0"
      }
      view {
        components {
          control {
            field_ref: "sample_plot_entity"
            type: CONTROL_SELECT_ONE
            label { text: "Select Predefined Sample Plot Entity" }
            hint {
              text: "Choose a permanent monitoring plot from the preloaded `sample_plots` entity dataset."
            }
            itemset { instance_id: "sample_plots" value_ref: "name" label_ref: "label" }
          }
        }
        components {
          control {
            field_ref: "selected_plot_stratum"
            type: CONTROL_INPUT
            label { text: "Preloaded Plot Forest Stratum (Entity Lookup)" }
            hint { text: "Auto-populated from the selected `sample_plots` entity." }
          }
        }
        components {
          control {
            field_ref: "selected_plot_elevation"
            type: CONTROL_INPUT
            label { text: "Preloaded Plot Benchmark Elevation" }
          }
        }
        components {
          control {
            field_ref: "canopy_photo"
            type: CONTROL_UPLOAD
            label { text: "North-Facing Hemispherical Canopy Photo" }
            hint {
              text: "Stand at the sample plot center stake and capture an upward canopy photo."
            }
            media_type: "image/*"
          }
        }
        components {
          control {
            field_ref: "canopy_stratum"
            type: CONTROL_SELECT_ONE
            label { text: "Dominant Overstory Canopy Stratum" }
            hint { text: "Identify the vertical forest layer with the highest crown density." }
            itemset { instance_id: "canopy_stratum" value_ref: "name" label_ref: "label" }
          }
        }
        components {
          control {
            field_ref: "canopy_cover_pct"
            type: CONTROL_RANGE
            label { text: "Measured Canopy Closure (%)" }
            hint {
              text: "Estimate crown closure using spherical densiometer reading (0% to 100%)."
            }
            range_config { end: 100.0 step: 5.0 }
          }
        }
        components {
          control {
            field_ref: "dominant_species"
            type: CONTROL_INPUT
            label { text: "Dominant Overstory Tree Species" }
            hint {
              text: "Record scientific or local name of the dominant canopy species in the 20m radius plot."
            }
          }
        }
        components {
          control {
            field_ref: "stand_basal_area_m2_ha"
            type: CONTROL_INPUT
            label { text: "Stand Basal Area (m²/ha)" }
            hint {
              text: "Bitterlich wedge prism or DBH tally conversion across stems >= 10cm DBH."
            }
          }
        }
        components {
          control {
            field_ref: "regenerating_saplings_count"
            type: CONTROL_INPUT
            label { text: "Natural Regeneration Count (Saplings > 50cm height)" }
            hint {
              text: "Count surviving indigenous tree saplings inside the 5m regeneration subplot."
            }
          }
        }
        components {
          control {
            field_ref: "disturbance_indicators"
            type: CONTROL_SELECT_MULTIPLE
            label { text: "Observed Forest Disturbance Signs" }
            hint {
              text: "Select all disturbance indicators observed within the sample plot boundary."
            }
            itemset { instance_id: "disturbance_indicators" value_ref: "name" label_ref: "label" }
          }
        }
        components {
          control {
            field_ref: "assessment_notes"
            type: CONTROL_INPUT
            label { text: "Silvicultural & Biodiversity Notes" }
            hint { text: "Document epiphytes, deadwood snags, or boundary maintenance needs." }
            appearance: "multiline"
          }
        }
      }
      """
        .trimIndent(),
    sampleInstanceTextProto =
      """
      form_id: "sample_plots_forest_assessment"
      form_version: "2026092401"
      data {
        fields {
          key: "sample_plot_entity"
          value { scalar_value { string_value: "00000016-cc1f-5125-8841-166ab5b5f68f" } }
        }
        fields {
          key: "canopy_photo"
          value { scalar_value { binary_value: "hemispherical_canopy_sp01.jpg" } }
        }
        fields { key: "canopy_stratum" value { scalar_value { string_value: "canopy" } } }
        fields { key: "canopy_cover_pct" value { scalar_value { int32_value: 75 } } }
        fields {
          key: "dominant_species"
          value { scalar_value { string_value: "Cordia africana" } }
        }
        fields { key: "stand_basal_area_m2_ha" value { scalar_value { double_value: 24.5 } } }
        fields { key: "regenerating_saplings_count" value { scalar_value { int32_value: 18 } } }
        fields {
          key: "disturbance_indicators"
          value { list_value { values { string_value: "none" } } }
        }
        fields {
          key: "assessment_notes"
          value {
            scalar_value { string_value: "Closed upper canopy with dense natural regeneration." }
          }
        }
      }
      """
        .trimIndent(),
  ),
  COMMODITY_PERIMETER_AND_CENTER(
    id = "commodity_perimeter_and_center",
    shortLabel = "3. Commodity Perimeter + Center",
    title = "Forest-Risk Commodity Plot Perimeter & Center Mapping",
    subtitle =
      "Walk perimeter (`geoshape` with GPS override / pan allowed) + capture plot center (`geopoint` with NO pan allowed & <=5m GPS accuracy).",
    badgeText = "Perimeter (Pan OK) + Center (No Pan, <=5m)",
    requiresEntity = false,
    formTextProto =
      """
      form_id: "commodity_perimeter_and_center"
      title: "Forest-Risk Commodity Plot Perimeter & Center Mapping"
      version: "2026092401"
      model {
        primary_instance {
          record_schema {
            name: "data"
            title: "Forest-Risk Commodity Plot Perimeter & Center Mapping"
            fields { name: "commodity_type" type: TYPE_SELECT_ONE }
            fields { name: "soil_moisture_class" type: TYPE_SELECT_ONE }
            fields { name: "producer_farm_id" type: TYPE_STRING }
            fields { name: "plot_perimeter" type: TYPE_GEOSHAPE }
            fields { name: "plot_center_point" type: TYPE_GEOPOINT }
            fields { name: "planting_year" type: TYPE_INT32 }
            fields { name: "eudr_deforestation_free_attestation" type: TYPE_BOOLEAN }
            fields { name: "mapper_remarks" type: TYPE_STRING }
          }
        }
        secondary_instances {
          id: "commodity_type"
          rows {
            fields {
              key: "label"
              value { scalar_value { string_value: "Cocoa (Theobroma cacao)" } }
            }
            fields {
              key: "collectone_image"
              value { scalar_value { string_value: "jr://images/commodity_type-cocoa.png" } }
            }
            fields { key: "name" value { scalar_value { string_value: "cocoa" } } }
          }
          rows {
            fields {
              key: "label"
              value { scalar_value { string_value: "Coffee (Coffea arabica / canephora)" } }
            }
            fields {
              key: "collectone_image"
              value { scalar_value { string_value: "jr://images/commodity_type-coffee.png" } }
            }
            fields { key: "name" value { scalar_value { string_value: "coffee" } } }
          }
          rows {
            fields {
              key: "label"
              value { scalar_value { string_value: "Oil Palm (Elaeis guineensis)" } }
            }
            fields {
              key: "collectone_image"
              value { scalar_value { string_value: "jr://images/commodity_type-oil_palm.png" } }
            }
            fields { key: "name" value { scalar_value { string_value: "oil_palm" } } }
          }
          rows {
            fields {
              key: "label"
              value { scalar_value { string_value: "Natural Rubber (Hevea brasiliensis)" } }
            }
            fields {
              key: "collectone_image"
              value { scalar_value { string_value: "jr://images/commodity_type-rubber.png" } }
            }
            fields { key: "name" value { scalar_value { string_value: "rubber" } } }
          }
          rows {
            fields { key: "label" value { scalar_value { string_value: "Soy (Glycine max)" } } }
            fields {
              key: "collectone_image"
              value { scalar_value { string_value: "jr://images/commodity_type-soy.png" } }
            }
            fields { key: "name" value { scalar_value { string_value: "soy" } } }
          }
          rows {
            fields {
              key: "label"
              value { scalar_value { string_value: "Cattle / Grazing Pasture" } }
            }
            fields {
              key: "collectone_image"
              value { scalar_value { string_value: "jr://images/commodity_type-cattle.png" } }
            }
            fields { key: "name" value { scalar_value { string_value: "cattle" } } }
          }
          rows {
            fields {
              key: "label"
              value { scalar_value { string_value: "Timber / Wood Products" } }
            }
            fields {
              key: "collectone_image"
              value { scalar_value { string_value: "jr://images/commodity_type-timber.png" } }
            }
            fields { key: "name" value { scalar_value { string_value: "timber" } } }
          }
        }
        secondary_instances {
          id: "soil_moisture_class"
          rows {
            fields { key: "name" value { scalar_value { string_value: "dry" } } }
            fields { key: "label" value { scalar_value { string_value: "Dry / Well Drained" } } }
            fields { key: "color" value { scalar_value { string_value: "#D84315" } } }
          }
          rows {
            fields { key: "name" value { scalar_value { string_value: "moist_well_drained" } } }
            fields { key: "label" value { scalar_value { string_value: "Moist Organic Loam" } } }
            fields { key: "color" value { scalar_value { string_value: "#2E7D32" } } }
          }
          rows {
            fields { key: "name" value { scalar_value { string_value: "saturated" } } }
            fields { key: "label" value { scalar_value { string_value: "Waterlogged / Hydric" } } }
            fields { key: "color" value { scalar_value { string_value: "#0277BD" } } }
          }
        }
        bindings {
          field_path: "commodity_type"
          type: TYPE_SELECT_ONE
          required_expression: "true()"
          entity_saveto: "commodity_type"
        }
        bindings {
          field_path: "soil_moisture_class"
          type: TYPE_SELECT_ONE
          required_expression: "true()"
        }
        bindings {
          field_path: "producer_farm_id"
          type: TYPE_STRING
          required_expression: "true()"
          entity_saveto: "producer_farm_id"
        }
        bindings {
          field_path: "plot_perimeter"
          type: TYPE_GEOSHAPE
          required_expression: "true()"
          entity_saveto: "geometry"
          foreign_attributes { qualified_name: "accuracyThreshold" value: "10.0" }
          foreign_attributes {
            namespace_uri: "http://openforis.org/collect-one/xforms"
            qualified_name: "collectone:webHint"
            value: "Click the map to add the corners of the plot perimeter, in order (at least 3), then click the first corner again to close the polygon."
          }
        }
        bindings {
          field_path: "plot_center_point"
          type: TYPE_GEOPOINT
          constraint_expression: "string-length(.) = 0 or number(selected-at(., 3)) <= 5.0"
          required_expression: "true()"
          constraint_message: "Plot center requires strict hardware GPS accuracy of 5.0m or better (manual panning is disabled)."
          entity_saveto: "plot_center_point"
          foreign_attributes { qualified_name: "accuracyThreshold" value: "5.0" }
        }
        bindings {
          field_path: "planting_year"
          type: TYPE_INT32
          constraint_expression: ". >= 1950 and . <= 2026"
          required_expression: "true()"
          constraint_message: "Planting year must be between 1950 and 2026."
          entity_saveto: "planting_year"
        }
        bindings {
          field_path: "eudr_deforestation_free_attestation"
          type: TYPE_BOOLEAN
          required_expression: "true()"
          entity_saveto: "eudr_deforestation_free_attestation"
        }
        bindings { field_path: "mapper_remarks" type: TYPE_STRING entity_saveto: "mapper_remarks" }
        entities {
          dataset: "commodity_plots"
          create_condition: "1"
          property_mappings {
            entity_property: "commodity_type"
            source_field_path: "commodity_type"
          }
          property_mappings {
            entity_property: "producer_farm_id"
            source_field_path: "producer_farm_id"
          }
          property_mappings { entity_property: "geometry" source_field_path: "plot_perimeter" }
          property_mappings {
            entity_property: "plot_center_point"
            source_field_path: "plot_center_point"
          }
          property_mappings { entity_property: "planting_year" source_field_path: "planting_year" }
          property_mappings {
            entity_property: "eudr_deforestation_free_attestation"
            source_field_path: "eudr_deforestation_free_attestation"
          }
          property_mappings {
            entity_property: "mapper_remarks"
            source_field_path: "mapper_remarks"
          }
        }
        entities_version: "2024.1.0"
      }
      view {
        components {
          control {
            field_ref: "commodity_type"
            type: CONTROL_SELECT_ONE
            label { text: "Forest-Risk Commodity Crop" }
            hint {
              text: "Select the regulated forest-risk commodity produced on this plot (EUDR Annex I)."
            }
            itemset { instance_id: "commodity_type" value_ref: "name" label_ref: "label" }
          }
        }
        components {
          control {
            field_ref: "soil_moisture_class"
            type: CONTROL_SELECT_ONE
            label { text: "Soil Moisture & Drainage Class" }
            hint { text: "Verify hydric / drainage conditions across the planting area." }
            itemset { instance_id: "soil_moisture_class" value_ref: "name" label_ref: "label" }
          }
        }
        components {
          control {
            field_ref: "producer_farm_id"
            type: CONTROL_INPUT
            label { text: "Producer Cooperative / Parcel Registry ID" }
            hint { text: "Enter the national traceability ID or cooperative member code." }
          }
        }
        components {
          control {
            field_ref: "plot_perimeter"
            type: CONTROL_INPUT
            label { text: "Commodity Plot Perimeter Polygon (GPS + Manual Override / Pan Allowed)" }
            hint {
              text: "Walk the perimeter to log GPS vertices. When dense canopy or ditches obstruct walking, pan the map crosshair (`placement-map`) to override/drop corner vertices."
            }
            appearance: "walk-or-draw placement-map"
            geo_config { accuracy_threshold_meters: 10.0 }
          }
        }
        components {
          control {
            field_ref: "plot_center_point"
            type: CONTROL_INPUT
            label {
              text: "Commodity Plot Center Point (Hardware GPS Only • No Pan • <= 5m Accuracy)"
            }
            hint {
              text: "Stand at the physical centroid of the commodity plot. Map panning is disabled; hardware GNSS fix must achieve <= 5.0m horizontal accuracy."
            }
            geo_config { accuracy_threshold_meters: 5.0 }
          }
        }
        components {
          control {
            field_ref: "planting_year"
            type: CONTROL_INPUT
            label { text: "Year Crop Was Established on Plot" }
            hint {
              text: "Verify whether establishment predates the December 31, 2020 EUDR cutoff date."
            }
          }
        }
        components {
          control {
            field_ref: "eudr_deforestation_free_attestation"
            type: CONTROL_INPUT
            label { text: "Attest No Forest Conversion After Dec 31, 2020" }
            hint {
              text: "Confirm visual and satellite baseline verification for EUDR due diligence."
            }
          }
        }
        components {
          control {
            field_ref: "mapper_remarks"
            type: CONTROL_INPUT
            label { text: "Boundary & Buffer Remarks (Optional)" }
            hint {
              text: "Note any adjacent riparian buffers, shared boundary markers, or canopy obstructions."
            }
            appearance: "multiline"
          }
        }
      }
      """
        .trimIndent(),
    sampleInstanceTextProto =
      """
      form_id: "commodity_perimeter_and_center"
      form_version: "2026092401"
      data {
        fields { key: "commodity_type" value { scalar_value { string_value: "cocoa" } } }
        fields {
          key: "soil_moisture_class"
          value { scalar_value { string_value: "moist_well_drained" } }
        }
        fields {
          key: "producer_farm_id"
          value { scalar_value { string_value: "EUDR-GH-2026-0419" } }
        }
        fields {
          key: "plot_perimeter"
          value {
            scalar_value {
              geoshape_value {
                points {
                  latitude: -1.2921
                  longitude: 36.8219
                  altitude_meters: 1680.0
                  accuracy_meters: 3.5
                }
                points {
                  latitude: -1.2925
                  longitude: 36.8224
                  altitude_meters: 1681.0
                  accuracy_meters: 3.8
                }
                points {
                  latitude: -1.2918
                  longitude: 36.8228
                  altitude_meters: 1682.0
                  accuracy_meters: 3.2
                }
                points {
                  latitude: -1.2915
                  longitude: 36.8221
                  altitude_meters: 1680.0
                  accuracy_meters: 3.4
                }
                points {
                  latitude: -1.2921
                  longitude: 36.8219
                  altitude_meters: 1680.0
                  accuracy_meters: 3.5
                }
              }
            }
          }
        }
        fields {
          key: "plot_center_point"
          value {
            scalar_value {
              geopoint_value {
                latitude: -1.29201
                longitude: 36.82228
                altitude_meters: 1681.0
                accuracy_meters: 3.1
              }
            }
          }
        }
        fields { key: "planting_year" value { scalar_value { int32_value: 2016 } } }
        fields {
          key: "eudr_deforestation_free_attestation"
          value { scalar_value { bool_value: true } }
        }
      }
      """
        .trimIndent(),
  ),
  HOUSEHOLD_SURVEY_PAST_INDIVIDUALS(
    id = "household_survey_past_individuals",
    shortLabel = "4. Household Survey (Past Individuals)",
    title = "Household Panel Survey (Preloaded Past Individuals)",
    subtitle =
      "Uses a preloaded secondary instance (`past_individuals`) of panel household members for respondent selection and roster follow-up.",
    badgeText = "Preloaded Individual Entities",
    requiresEntity = false,
    formTextProto =
      """
      form_id: "household_survey_past_individuals"
      title: "Household Panel Survey (Preloaded Past Individuals)"
      version: "2026092401"
      model {
        primary_instance {
          record_schema {
            name: "data"
            title: "Household Panel Survey (Preloaded Past Individuals)"
            fields { name: "primary_respondent_id" type: TYPE_SELECT_ONE }
            fields { name: "preloaded_household_code" type: TYPE_STRING }
            fields { name: "preloaded_baseline_role" type: TYPE_STRING }
            fields { name: "preloaded_baseline_year" type: TYPE_STRING }
            fields { name: "returning_individuals_present" type: TYPE_SELECT_MULTIPLE }
            fields { name: "respondent_residency_status" type: TYPE_SELECT_ONE }
            fields { name: "current_household_size" type: TYPE_INT32 }
            fields { name: "new_individuals_joined_count" type: TYPE_INT32 }
            fields { name: "primary_livelihood_sources" type: TYPE_SELECT_MULTIPLE }
            fields { name: "clean_cooking_energy" type: TYPE_SELECT_ONE }
            fields { name: "enumerator_notes" type: TYPE_STRING }
          }
        }
        secondary_instances {
          id: "past_individuals"
          uri: "jr://file-csv/past_individuals.csv"
          rows {
            fields {
              key: "name"
              value { scalar_value { string_value: "0000000c-a9ae-59f6-ac51-7f5a8777598f" } }
            }
            fields {
              key: "label"
              value {
                scalar_value { string_value: "Amina Wanjiku (ID: IND-101 • Age 44 • HH-KAK-014)" }
              }
            }
            fields {
              key: "household_code"
              value { scalar_value { string_value: "HH-KAK-014 (Kakamega East)" } }
            }
            fields {
              key: "baseline_role"
              value { scalar_value { string_value: "Household Head & Lead Agroforester" } }
            }
            fields { key: "baseline_year" value { scalar_value { string_value: "2023 Wave 1" } } }
          }
          rows {
            fields {
              key: "name"
              value { scalar_value { string_value: "0000000d-2972-591c-b23d-4918d3e3b7b1" } }
            }
            fields {
              key: "label"
              value {
                scalar_value { string_value: "Samuel Ochieng (ID: IND-102 • Age 47 • HH-KAK-014)" }
              }
            }
            fields {
              key: "household_code"
              value { scalar_value { string_value: "HH-KAK-014 (Kakamega East)" } }
            }
            fields {
              key: "baseline_role"
              value { scalar_value { string_value: "Spouse / Co-Manager" } }
            }
            fields { key: "baseline_year" value { scalar_value { string_value: "2023 Wave 1" } } }
          }
          rows {
            fields {
              key: "name"
              value { scalar_value { string_value: "0000000e-95ee-5695-ad0b-54576e8d7785" } }
            }
            fields {
              key: "label"
              value {
                scalar_value { string_value: "Grace Atieno (ID: IND-103 • Age 29 • HH-KAK-022)" }
              }
            }
            fields {
              key: "household_code"
              value { scalar_value { string_value: "HH-KAK-022 (Shinyalu Ridge)" } }
            }
            fields {
              key: "baseline_role"
              value { scalar_value { string_value: "Primary Respondent / Nursery Operator" } }
            }
            fields { key: "baseline_year" value { scalar_value { string_value: "2023 Wave 1" } } }
          }
          rows {
            fields {
              key: "name"
              value { scalar_value { string_value: "0000000f-23a2-50ad-b0e8-98639587eba4" } }
            }
            fields {
              key: "label"
              value {
                scalar_value { string_value: "David Barasa (ID: IND-104 • Age 21 • HH-KAK-014)" }
              }
            }
            fields {
              key: "household_code"
              value { scalar_value { string_value: "HH-KAK-014 (Kakamega East)" } }
            }
            fields {
              key: "baseline_role"
              value { scalar_value { string_value: "Adult Child / Pruning Crew" } }
            }
            fields { key: "baseline_year" value { scalar_value { string_value: "2024 Wave 2" } } }
          }
          rows {
            fields {
              key: "name"
              value { scalar_value { string_value: "00000010-1195-5b30-ab83-7939d81cd71f" } }
            }
            fields {
              key: "label"
              value {
                scalar_value { string_value: "Esther Nekesa (ID: IND-105 • Age 61 • HH-KAK-031)" }
              }
            }
            fields {
              key: "household_code"
              value { scalar_value { string_value: "HH-KAK-031 (Ikolomani South)" } }
            }
            fields {
              key: "baseline_role"
              value { scalar_value { string_value: "Elder / Seed Guardian" } }
            }
            fields { key: "baseline_year" value { scalar_value { string_value: "2022 Baseline" } } }
          }
          rows {
            fields {
              key: "name"
              value { scalar_value { string_value: "00000011-d6fa-5a2d-8848-5419c62a0359" } }
            }
            fields {
              key: "label"
              value {
                scalar_value { string_value: "Peter Wafula (ID: IND-106 • Age 35 • HH-KAK-039)" }
              }
            }
            fields {
              key: "household_code"
              value { scalar_value { string_value: "HH-KAK-039 (Lurambi North)" } }
            }
            fields {
              key: "baseline_role"
              value { scalar_value { string_value: "Household Head / Cooperative Treasurer" } }
            }
            fields { key: "baseline_year" value { scalar_value { string_value: "2023 Wave 1" } } }
          }
        }
        secondary_instances {
          id: "respondent_residency_status"
          rows {
            fields { key: "name" value { scalar_value { string_value: "resident_full_time" } } }
            fields {
              key: "label"
              value {
                scalar_value { string_value: "Full-Time Resident (Present >= 9 months/year)" }
              }
            }
            fields { key: "color" value { scalar_value { string_value: "#2E7D32" } } }
          }
          rows {
            fields { key: "name" value { scalar_value { string_value: "seasonal_migrant" } } }
            fields {
              key: "label"
              value {
                scalar_value { string_value: "Seasonal Labor Migrant (Present 3-8 months/year)" }
              }
            }
            fields { key: "color" value { scalar_value { string_value: "#F9A825" } } }
          }
          rows {
            fields { key: "name" value { scalar_value { string_value: "relocated" } } }
            fields {
              key: "label"
              value { scalar_value { string_value: "Relocated to Another Village / Urban Center" } }
            }
            fields { key: "color" value { scalar_value { string_value: "#1565C0" } } }
          }
        }
        secondary_instances {
          id: "primary_livelihood_sources"
          rows {
            fields {
              key: "label"
              value { scalar_value { string_value: "Shade Cocoa / Coffee Agroforestry" } }
            }
            fields { key: "name" value { scalar_value { string_value: "agroforestry_cocoa" } } }
            fields { key: "color" value { scalar_value { string_value: "#388E3C" } } }
          }
          rows {
            fields {
              key: "label"
              value { scalar_value { string_value: "Food Crops (Maize, Beans, Cassava)" } }
            }
            fields { key: "name" value { scalar_value { string_value: "annual_food_crops" } } }
            fields { key: "color" value { scalar_value { string_value: "#FBC02D" } } }
          }
          rows {
            fields {
              key: "label"
              value {
                scalar_value { string_value: "Apiculture / Forest Honey & Non-Timber Products" }
              }
            }
            fields { key: "name" value { scalar_value { string_value: "beekeeping" } } }
            fields { key: "color" value { scalar_value { string_value: "#FFA000" } } }
          }
          rows {
            fields {
              key: "label"
              value {
                scalar_value { string_value: "Tree Seedling Nursery / Restoration Payments (PES)" }
              }
            }
            fields { key: "name" value { scalar_value { string_value: "tree_nursery_pes" } } }
            fields { key: "color" value { scalar_value { string_value: "#00897B" } } }
          }
          rows {
            fields {
              key: "label"
              value { scalar_value { string_value: "Off-Farm Wage Employment / Trade" } }
            }
            fields { key: "name" value { scalar_value { string_value: "off_farm_wage" } } }
            fields { key: "color" value { scalar_value { string_value: "#5C6BC0" } } }
          }
        }
        secondary_instances {
          id: "clean_cooking_energy"
          rows {
            fields {
              key: "label"
              value { scalar_value { string_value: "Improved Fuelwood Rocket / Clay Cookstove" } }
            }
            fields {
              key: "collectone_image"
              value {
                scalar_value {
                  string_value: "jr://images/clean_cooking_energy-improved_cookstove.png"
                }
              }
            }
            fields { key: "name" value { scalar_value { string_value: "improved_cookstove" } } }
          }
          rows {
            fields {
              key: "label"
              value { scalar_value { string_value: "LPG / Biogas / Electric Clean Stove" } }
            }
            fields {
              key: "collectone_image"
              value {
                scalar_value { string_value: "jr://images/clean_cooking_energy-lpg_biogas.png" }
              }
            }
            fields { key: "name" value { scalar_value { string_value: "lpg_biogas" } } }
          }
          rows {
            fields {
              key: "label"
              value { scalar_value { string_value: "Traditional Three-Stone Firewood Hearth" } }
            }
            fields {
              key: "collectone_image"
              value {
                scalar_value {
                  string_value: "jr://images/clean_cooking_energy-three_stone_fire.png"
                }
              }
            }
            fields { key: "name" value { scalar_value { string_value: "three_stone_fire" } } }
          }
        }
        bindings {
          field_path: "primary_respondent_id"
          type: TYPE_SELECT_ONE
          required_expression: "true()"
        }
        bindings {
          field_path: "preloaded_household_code"
          type: TYPE_STRING
          read_only: true
          calculate_expression: "instance('past_individuals')/root/item[name = /data/primary_respondent_id]/household_code"
        }
        bindings {
          field_path: "preloaded_baseline_role"
          type: TYPE_STRING
          read_only: true
          calculate_expression: "instance('past_individuals')/root/item[name = /data/primary_respondent_id]/baseline_role"
        }
        bindings {
          field_path: "preloaded_baseline_year"
          type: TYPE_STRING
          read_only: true
          calculate_expression: "instance('past_individuals')/root/item[name = /data/primary_respondent_id]/baseline_year"
        }
        bindings {
          field_path: "returning_individuals_present"
          type: TYPE_SELECT_MULTIPLE
          required_expression: "true()"
        }
        bindings {
          field_path: "respondent_residency_status"
          type: TYPE_SELECT_ONE
          required_expression: "true()"
        }
        bindings {
          field_path: "current_household_size"
          type: TYPE_INT32
          constraint_expression: ". >= 1 and . <= 30"
          required_expression: "true()"
          constraint_message: "Household size must be between 1 and 30 members."
        }
        bindings {
          field_path: "new_individuals_joined_count"
          type: TYPE_INT32
          constraint_expression: ". >= 0 and . <= 15"
          required_expression: "true()"
        }
        bindings {
          field_path: "primary_livelihood_sources"
          type: TYPE_SELECT_MULTIPLE
          required_expression: "true()"
        }
        bindings {
          field_path: "clean_cooking_energy"
          type: TYPE_SELECT_ONE
          required_expression: "true()"
        }
        bindings { field_path: "enumerator_notes" type: TYPE_STRING }
      }
      view {
        components {
          control {
            field_ref: "primary_respondent_id"
            type: CONTROL_SELECT_ONE
            label { text: "Select Primary Respondent (Preloaded Past Individuals List)" }
            hint {
              text: "Choose the individual from the preloaded `past_individuals` entity roster."
            }
            itemset { instance_id: "past_individuals" value_ref: "name" label_ref: "label" }
          }
        }
        components {
          control {
            field_ref: "preloaded_household_code"
            type: CONTROL_INPUT
            label { text: "Preloaded Household ID & Village Cluster" }
            hint { text: "Auto-populated from the selected individual entity record." }
          }
        }
        components {
          control {
            field_ref: "preloaded_baseline_role"
            type: CONTROL_INPUT
            label { text: "Preloaded Baseline Household Role" }
          }
        }
        components {
          control {
            field_ref: "preloaded_baseline_year"
            type: CONTROL_INPUT
            label { text: "First Panel Enrollment Wave" }
          }
        }
        components {
          control {
            field_ref: "returning_individuals_present"
            type: CONTROL_SELECT_MULTIPLE
            label { text: "Reconcile Past Household Individuals Present Today" }
            hint {
              text: "Check all previously enrolled individuals from `past_individuals` who currently reside in this household."
            }
            itemset { instance_id: "past_individuals" value_ref: "name" label_ref: "label" }
          }
        }
        components {
          control {
            field_ref: "respondent_residency_status"
            type: CONTROL_SELECT_ONE
            label { text: "Primary Respondent Current Residency Status" }
            itemset {
              instance_id: "respondent_residency_status"
              value_ref: "name"
              label_ref: "label"
            }
          }
        }
        components {
          control {
            field_ref: "current_household_size"
            type: CONTROL_INPUT
            label { text: "Total Current Household Members (All Ages)" }
            hint { text: "Include all individuals sleeping under the same roof and sharing meals." }
          }
        }
        components {
          control {
            field_ref: "new_individuals_joined_count"
            type: CONTROL_INPUT
            label { text: "New Individuals Joined Since Last Survey Wave" }
            hint { text: "Number of births or new household members not in the preloaded roster." }
          }
        }
        components {
          control {
            field_ref: "primary_livelihood_sources"
            type: CONTROL_SELECT_MULTIPLE
            label { text: "Household Livelihood & Income Sources" }
            itemset {
              instance_id: "primary_livelihood_sources"
              value_ref: "name"
              label_ref: "label"
            }
          }
        }
        components {
          control {
            field_ref: "clean_cooking_energy"
            type: CONTROL_SELECT_ONE
            label { text: "Primary Household Cooking Fuel / Stove Type" }
            itemset { instance_id: "clean_cooking_energy" value_ref: "name" label_ref: "label" }
          }
        }
        components {
          control {
            field_ref: "enumerator_notes"
            type: CONTROL_INPUT
            label { text: "Roster Reconciliation Notes (Optional)" }
            hint {
              text: "Record any name corrections or household split details for the panel tracker."
            }
            appearance: "multiline"
          }
        }
      }
      """
        .trimIndent(),
    sampleInstanceTextProto =
      """
      form_id: "household_survey_past_individuals"
      form_version: "2026092401"
      data {
        fields {
          key: "primary_respondent_id"
          value { scalar_value { string_value: "0000000c-a9ae-59f6-ac51-7f5a8777598f" } }
        }
        fields {
          key: "returning_individuals_present"
          value {
            list_value {
              values { string_value: "0000000c-a9ae-59f6-ac51-7f5a8777598f" }
              values { string_value: "0000000d-2972-591c-b23d-4918d3e3b7b1" }
              values { string_value: "0000000f-23a2-50ad-b0e8-98639587eba4" }
            }
          }
        }
        fields {
          key: "respondent_residency_status"
          value { scalar_value { string_value: "resident_full_time" } }
        }
        fields { key: "current_household_size" value { scalar_value { int32_value: 5 } } }
        fields { key: "new_individuals_joined_count" value { scalar_value { int32_value: 1 } } }
        fields {
          key: "primary_livelihood_sources"
          value {
            list_value {
              values { string_value: "agroforestry_cocoa" }
              values { string_value: "beekeeping" }
            }
          }
        }
        fields {
          key: "clean_cooking_energy"
          value { scalar_value { string_value: "improved_cookstove" } }
        }
      }
      """
        .trimIndent(),
  ),
  ALL_FIELD_TYPES(
    id = "all_field_types_showcase",
    shortLabel = "5. All Form Field Types (Current)",
    title = "EUDR & Shade-Tree Field Survey",
    subtitle =
      "Comprehensive showcase of all XForms / ProtoForms field types (`string`, `int`, `decimal`, `boolean`, `date`, `time`, `select1`, `likert`, `select`, `range`, `rank`, `geopoint`, `geotrace`, `geoshape`, photo `upload`, `trigger`, `calculate`).",
    badgeText = "All 20+ Field Types",
    requiresEntity = false,
    formTextProto =
      """
      form_id: "eudr_shade_survey"
      title: "EUDR & Shade-Tree Field Survey"
      version: "2026032901"
      model {
        primary_instance {
          record_schema {
            name: "data"
            title: "EUDR & Shade-Tree Field Survey"
            fields { name: "dominant_shade_species" type: TYPE_STRING }
            fields { name: "shade_species_choice" type: TYPE_SELECT_ONE }
            fields { name: "surviving_saplings_count" type: TYPE_INT32 }
            fields { name: "mean_dbh_cm" type: TYPE_DOUBLE }
            fields { name: "canopy_cover_pct" type: TYPE_INT32 }
            fields { name: "eudr_compliant_buffer" type: TYPE_BOOLEAN }
            fields { name: "survey_date" type: TYPE_DATE }
            fields { name: "arrival_time" type: TYPE_TIME }
            fields { name: "canopy_health_rating" type: TYPE_SELECT_ONE }
            fields { name: "certification_schemes" type: TYPE_SELECT_MULTIPLE }
            fields { name: "conservation_priority_rank" type: TYPE_SELECT_MULTIPLE }
            fields { name: "plot_center_gps" type: TYPE_GEOPOINT }
            fields { name: "riparian_transect" type: TYPE_GEOTRACE }
            fields { name: "plot_boundary" type: TYPE_GEOSHAPE }
            fields { name: "leaf_voucher_photo" type: TYPE_BINARY }
            fields { name: "safety_protocol_ack" type: TYPE_STRING }
            fields { name: "calculated_shade_index" type: TYPE_STRING }
            fields { name: "soil_moisture_class" type: TYPE_SELECT_ONE }
            fields { name: "field_notes" type: TYPE_STRING }
            fields { name: "taxon_genus" type: TYPE_SELECT_MULTIPLE }
            fields { name: "taxon_genus_other" type: TYPE_STRING }
            fields { name: "taxon_species" type: TYPE_SELECT_MULTIPLE }
            fields { name: "taxon_species_other" type: TYPE_STRING }
            fields { name: "taxon_subspecies" type: TYPE_SELECT_MULTIPLE }
            fields { name: "taxon_subspecies_other" type: TYPE_STRING }
          }
        }
        secondary_instances {
          id: "shade_species"
          uri: "jr://file-csv/shade_species.csv"
          rows {
            fields { key: "name" value { scalar_value { string_value: "erythrina_poeppigiana" } } }
            fields {
              key: "label"
              value { scalar_value { string_value: "Erythrina poeppigiana (Mountain Immortelle)" } }
            }
          }
          rows {
            fields { key: "name" value { scalar_value { string_value: "inga_edulis" } } }
            fields {
              key: "label"
              value { scalar_value { string_value: "Inga edulis (Ice-cream-bean)" } }
            }
          }
          rows {
            fields { key: "name" value { scalar_value { string_value: "cordia_alliodora" } } }
            fields {
              key: "label"
              value { scalar_value { string_value: "Cordia alliodora (Spanish Elm)" } }
            }
          }
          rows {
            fields { key: "name" value { scalar_value { string_value: "gliricidia_sepium" } } }
            fields {
              key: "label"
              value { scalar_value { string_value: "Gliricidia sepium (Mother of Cocoa)" } }
            }
          }
        }
        secondary_instances {
          id: "canopy_health_rating"
          rows {
            fields { key: "name" value { scalar_value { string_value: "very_poor" } } }
            fields { key: "label" value { scalar_value { string_value: "1 - Severe Dieback" } } }
            fields { key: "color" value { scalar_value { string_value: "#C62828" } } }
          }
          rows {
            fields { key: "name" value { scalar_value { string_value: "poor" } } }
            fields { key: "label" value { scalar_value { string_value: "2 - Moderate Stress" } } }
            fields { key: "color" value { scalar_value { string_value: "#EF6C00" } } }
          }
          rows {
            fields { key: "name" value { scalar_value { string_value: "fair" } } }
            fields { key: "label" value { scalar_value { string_value: "3 - Acceptable" } } }
            fields { key: "color" value { scalar_value { string_value: "#F9A825" } } }
          }
          rows {
            fields { key: "name" value { scalar_value { string_value: "good" } } }
            fields { key: "label" value { scalar_value { string_value: "4 - Vigorous Crown" } } }
            fields { key: "color" value { scalar_value { string_value: "#689F38" } } }
          }
          rows {
            fields { key: "name" value { scalar_value { string_value: "excellent" } } }
            fields {
              key: "label"
              value { scalar_value { string_value: "5 - Optimal Closed Canopy" } }
            }
            fields { key: "color" value { scalar_value { string_value: "#1B5E20" } } }
          }
        }
        secondary_instances {
          id: "certification_schemes"
          rows {
            fields {
              key: "label"
              value { scalar_value { string_value: "Rainforest Alliance / UTZ" } }
            }
            fields {
              key: "collectone_image"
              value {
                scalar_value {
                  string_value: "jr://images/certification_schemes-rainforest_alliance.png"
                }
              }
            }
            fields { key: "name" value { scalar_value { string_value: "rainforest_alliance" } } }
          }
          rows {
            fields {
              key: "label"
              value { scalar_value { string_value: "EU / USDA Certified Organic" } }
            }
            fields {
              key: "collectone_image"
              value {
                scalar_value { string_value: "jr://images/certification_schemes-organic_eu.png" }
              }
            }
            fields { key: "name" value { scalar_value { string_value: "organic_eu" } } }
          }
          rows {
            fields {
              key: "label"
              value { scalar_value { string_value: "Fairtrade International" } }
            }
            fields {
              key: "collectone_image"
              value {
                scalar_value { string_value: "jr://images/certification_schemes-fairtrade.png" }
              }
            }
            fields { key: "name" value { scalar_value { string_value: "fairtrade" } } }
          }
          rows {
            fields {
              key: "label"
              value { scalar_value { string_value: "Plan Vivo / Gold Standard Carbon" } }
            }
            fields {
              key: "collectone_image"
              value {
                scalar_value {
                  string_value: "jr://images/certification_schemes-carbon_verified.png"
                }
              }
            }
            fields { key: "name" value { scalar_value { string_value: "carbon_verified" } } }
          }
        }
        secondary_instances {
          id: "soil_moisture_class"
          rows {
            fields { key: "name" value { scalar_value { string_value: "dry" } } }
            fields { key: "label" value { scalar_value { string_value: "Dry / Cracked Surface" } } }
            fields { key: "color" value { scalar_value { string_value: "#D84315" } } }
          }
          rows {
            fields { key: "name" value { scalar_value { string_value: "moist_well_drained" } } }
            fields {
              key: "label"
              value { scalar_value { string_value: "Moist & Well-Drained Loam" } }
            }
            fields { key: "color" value { scalar_value { string_value: "#2E7D32" } } }
          }
          rows {
            fields { key: "name" value { scalar_value { string_value: "saturated" } } }
            fields { key: "label" value { scalar_value { string_value: "Waterlogged / Hydric" } } }
            fields { key: "color" value { scalar_value { string_value: "#0277BD" } } }
          }
        }
        secondary_instances {
          id: "taxon_genus"
          rows {
            fields { key: "name" value { scalar_value { string_value: "arborea" } } }
            fields { key: "label" value { scalar_value { string_value: "Arborea" } } }
          }
          rows {
            fields { key: "name" value { scalar_value { string_value: "lumifolia" } } }
            fields { key: "label" value { scalar_value { string_value: "Lumifolia" } } }
          }
          rows {
            fields { key: "name" value { scalar_value { string_value: "other" } } }
            fields { key: "label" value { scalar_value { string_value: "Other" } } }
          }
        }
        secondary_instances {
          id: "taxon_species"
          rows {
            fields { key: "name" value { scalar_value { string_value: "arborea_alta" } } }
            fields { key: "label" value { scalar_value { string_value: "Arborea alta" } } }
            fields { key: "parent_value" value { scalar_value { string_value: "arborea" } } }
          }
          rows {
            fields { key: "name" value { scalar_value { string_value: "arborea_rubra" } } }
            fields { key: "label" value { scalar_value { string_value: "Arborea rubra" } } }
            fields { key: "parent_value" value { scalar_value { string_value: "arborea" } } }
          }
          rows {
            fields { key: "name" value { scalar_value { string_value: "lumifolia_nana" } } }
            fields { key: "label" value { scalar_value { string_value: "Lumifolia nana" } } }
            fields { key: "parent_value" value { scalar_value { string_value: "lumifolia" } } }
          }
          rows {
            fields { key: "name" value { scalar_value { string_value: "lumifolia_vera" } } }
            fields { key: "label" value { scalar_value { string_value: "Lumifolia vera" } } }
            fields { key: "parent_value" value { scalar_value { string_value: "lumifolia" } } }
          }
          rows {
            fields { key: "name" value { scalar_value { string_value: "other" } } }
            fields { key: "label" value { scalar_value { string_value: "Other" } } }
          }
        }
        secondary_instances {
          id: "taxon_subspecies"
          rows {
            fields { key: "name" value { scalar_value { string_value: "arborea_alta_australis" } } }
            fields {
              key: "label"
              value { scalar_value { string_value: "Arborea alta subsp. australis" } }
            }
            fields { key: "parent_value" value { scalar_value { string_value: "arborea_alta" } } }
          }
          rows {
            fields { key: "name" value { scalar_value { string_value: "arborea_alta_borealis" } } }
            fields {
              key: "label"
              value { scalar_value { string_value: "Arborea alta subsp. borealis" } }
            }
            fields { key: "parent_value" value { scalar_value { string_value: "arborea_alta" } } }
          }
          rows {
            fields { key: "name" value { scalar_value { string_value: "arborea_rubra_minor" } } }
            fields {
              key: "label"
              value { scalar_value { string_value: "Arborea rubra subsp. minor" } }
            }
            fields { key: "parent_value" value { scalar_value { string_value: "arborea_rubra" } } }
          }
          rows {
            fields { key: "name" value { scalar_value { string_value: "lumifolia_nana_pallida" } } }
            fields {
              key: "label"
              value { scalar_value { string_value: "Lumifolia nana subsp. pallida" } }
            }
            fields { key: "parent_value" value { scalar_value { string_value: "lumifolia_nana" } } }
          }
          rows {
            fields { key: "name" value { scalar_value { string_value: "lumifolia_vera_montana" } } }
            fields {
              key: "label"
              value { scalar_value { string_value: "Lumifolia vera subsp. montana" } }
            }
            fields { key: "parent_value" value { scalar_value { string_value: "lumifolia_vera" } } }
          }
          rows {
            fields { key: "name" value { scalar_value { string_value: "lumifolia_vera_riparia" } } }
            fields {
              key: "label"
              value { scalar_value { string_value: "Lumifolia vera subsp. riparia" } }
            }
            fields { key: "parent_value" value { scalar_value { string_value: "lumifolia_vera" } } }
          }
          rows {
            fields { key: "name" value { scalar_value { string_value: "other" } } }
            fields { key: "label" value { scalar_value { string_value: "Other" } } }
          }
        }
        bindings {
          field_path: "dominant_shade_species"
          type: TYPE_STRING
          required_expression: "true()"
          entity_saveto: "dominant_species"
        }
        bindings {
          field_path: "shade_species_choice"
          type: TYPE_SELECT_ONE
          required_expression: "true()"
        }
        bindings {
          field_path: "surviving_saplings_count"
          type: TYPE_INT32
          constraint_expression: ". >= 0 and . <= 500"
          required_expression: "true()"
          constraint_message: "Enter a valid count between 0 and 500."
          entity_saveto: "sapling_count"
        }
        bindings {
          field_path: "mean_dbh_cm"
          type: TYPE_DOUBLE
          constraint_expression: ". > 0 and . <= 250"
          required_expression: "true()"
        }
        bindings {
          field_path: "canopy_cover_pct"
          type: TYPE_INT32
          constraint_expression: ". >= 0 and . <= 100"
          required_expression: "true()"
        }
        bindings {
          field_path: "eudr_compliant_buffer"
          type: TYPE_BOOLEAN
          required_expression: "true()"
        }
        bindings { field_path: "survey_date" type: TYPE_DATE required_expression: "true()" }
        bindings { field_path: "arrival_time" type: TYPE_TIME }
        bindings {
          field_path: "canopy_health_rating"
          type: TYPE_SELECT_ONE
          required_expression: "true()"
        }
        bindings { field_path: "certification_schemes" type: TYPE_SELECT_MULTIPLE }
        bindings { field_path: "conservation_priority_rank" type: TYPE_SELECT_MULTIPLE }
        bindings {
          field_path: "plot_center_gps"
          type: TYPE_GEOPOINT
          required_expression: "true()"
          foreign_attributes { qualified_name: "accuracyThreshold" value: "10.0" }
        }
        bindings { field_path: "riparian_transect" type: TYPE_GEOTRACE }
        bindings {
          field_path: "plot_boundary"
          type: TYPE_GEOSHAPE
          required_expression: "true()"
          entity_saveto: "geometry"
        }
        bindings { field_path: "leaf_voucher_photo" type: TYPE_BINARY max_pixels: 1600 }
        bindings { field_path: "safety_protocol_ack" type: TYPE_STRING }
        bindings {
          field_path: "calculated_shade_index"
          type: TYPE_STRING
          read_only: true
          calculate_expression: "concat('Species: ', /data/dominant_shade_species, ' | Saplings: ', /data/surviving_saplings_count, ' | Canopy: ', /data/canopy_cover_pct, '%')"
        }
        bindings { field_path: "soil_moisture_class" type: TYPE_SELECT_ONE }
        bindings { field_path: "field_notes" type: TYPE_STRING }
        bindings { field_path: "taxon_genus" type: TYPE_SELECT_MULTIPLE }
        bindings {
          field_path: "taxon_genus_other"
          type: TYPE_STRING
          relevant_expression: "selected(/data/taxon_genus, 'other')"
          constraint_expression: "string-length(.) <= 60"
          constraint_message: "Enter a name of up to 60 characters."
        }
        bindings {
          field_path: "taxon_species"
          type: TYPE_SELECT_MULTIPLE
          relevant_expression: "string-length(/data/taxon_genus) > 0"
        }
        bindings {
          field_path: "taxon_species_other"
          type: TYPE_STRING
          relevant_expression: "selected(/data/taxon_species, 'other')"
          constraint_expression: "string-length(.) <= 60"
          constraint_message: "Enter a name of up to 60 characters."
        }
        bindings {
          field_path: "taxon_subspecies"
          type: TYPE_SELECT_MULTIPLE
          relevant_expression: "string-length(/data/taxon_species) > 0"
        }
        bindings {
          field_path: "taxon_subspecies_other"
          type: TYPE_STRING
          relevant_expression: "selected(/data/taxon_subspecies, 'other')"
          constraint_expression: "string-length(.) <= 60"
          constraint_message: "Enter a name of up to 60 characters."
        }
        entities_version: "2024.1.0"
      }
      view {
        components {
          control {
            field_ref: "dominant_shade_species"
            type: CONTROL_INPUT
            label { text: "Dominant Intercropped Shade Species (Text String Input)" }
            hint {
              text: "Single-line text input (`type=\"string\"`) for recording scientific or local species name."
            }
          }
        }
        components {
          control {
            field_ref: "shade_species_choice"
            type: CONTROL_SELECT_ONE
            label { text: "Select Reference Shade Species (Select1 / Itemset)" }
            hint {
              text: "Single-choice selection populated from `shade_species` secondary instance."
            }
            appearance: "minimal"
            itemset { instance_id: "shade_species" value_ref: "name" label_ref: "label" }
          }
        }
        components {
          control {
            field_ref: "surviving_saplings_count"
            type: CONTROL_INPUT
            label { text: "Surviving Shade Tree Saplings Count (Integer Input)" }
            hint { text: "Whole number input with range constraint (0 to 500 saplings)." }
          }
        }
        components {
          control {
            field_ref: "mean_dbh_cm"
            type: CONTROL_INPUT
            label { text: "Mean Stand DBH in cm (Decimal Input)" }
            hint { text: "Floating-point diameter at breast height (1.3m) across canopy trees." }
          }
        }
        components {
          control {
            field_ref: "canopy_cover_pct"
            type: CONTROL_RANGE
            label { text: "Overstory Crown Closure % (Range Slider)" }
            hint { text: "Interactive slider control (`range`) from 0% to 100% in 5% increments." }
            range_config { end: 100.0 step: 5.0 }
          }
        }
        components {
          control {
            field_ref: "eudr_compliant_buffer"
            type: CONTROL_INPUT
            label { text: "Riparian Buffer Intact? (Boolean Toggle)" }
            hint { text: "Boolean true/false verification control." }
          }
        }
        components {
          control {
            field_ref: "survey_date"
            type: CONTROL_INPUT
            label { text: "Field Inspection Date (Date Picker)" }
            hint { text: "ISO-8601 calendar date (`YYYY-MM-DD`)." }
          }
        }
        components {
          control {
            field_ref: "arrival_time"
            type: CONTROL_INPUT
            label { text: "Plot Arrival Time (Time Input)" }
            hint { text: "24-hour local observation timestamp (`HH:MM`)." }
          }
        }
        components {
          control {
            field_ref: "canopy_health_rating"
            type: CONTROL_SELECT_ONE
            label { text: "Crown Vigor & Foliage Health (Select1 Likert Scale)" }
            hint { text: "5-point Likert scale rating of upper-canopy leaf density." }
            appearance: "likert"
            itemset { instance_id: "canopy_health_rating" value_ref: "name" label_ref: "label" }
          }
        }
        components {
          control {
            field_ref: "certification_schemes"
            type: CONTROL_SELECT_MULTIPLE
            label { text: "Active Sustainability Certifications (Multi-Select Checkboxes)" }
            hint { text: "Select all sustainability standards verified for this parcel." }
            itemset { instance_id: "certification_schemes" value_ref: "name" label_ref: "label" }
          }
        }
        components {
          control {
            field_ref: "conservation_priority_rank"
            type: CONTROL_RANK
            label { text: "Rank Conservation Interventions (Ordered Rank Control)" }
            hint { text: "Order conservation priorities from highest (1) to lowest priority." }
            choices { value: "riparian_buffer" label { text: "Riparian Stream Buffer Protection" } }
            choices { value: "native_canopy" label { text: "Indigenous Shade Tree Enrichment" } }
            choices { value: "soil_carbon" label { text: "Organic Mulch & Soil Carbon Retention" } }
          }
        }
        components {
          control {
            field_ref: "plot_center_gps"
            type: CONTROL_INPUT
            label { text: "Plot Reference Point (GeoPoint with Map Panning)" }
            hint {
              text: "Single coordinate (`geopoint`) with `placement-map` appearance and <=10m threshold."
            }
            appearance: "placement-map"
            geo_config { accuracy_threshold_meters: 10.0 }
          }
        }
        components {
          control {
            field_ref: "riparian_transect"
            type: CONTROL_INPUT
            label { text: "Riparian Stream Buffer Line (GeoTrace Polyline)" }
            hint {
              text: "Multi-vertex open polyline (`geotrace`) following the watercourse buffer edge."
            }
          }
        }
        components {
          control {
            field_ref: "plot_boundary"
            type: CONTROL_INPUT
            label { text: "Plot Perimeter Polygon (GeoShape GPS / Map)" }
            hint {
              text: "Closed polygon geometry (`geoshape`) with vertex list and area calculation."
            }
            appearance: "walk-or-draw placement-map"
            geo_config { accuracy_threshold_meters: 10.0 }
          }
        }
        components {
          control {
            field_ref: "leaf_voucher_photo"
            type: CONTROL_UPLOAD
            label { text: "Botanical Voucher Photo (Photo Capture)" }
            hint {
              text: "Take or choose a leaf/bark specimen photo (`mediatype=\"image/*\"`, downscaled to 1600 px via `orx:max-pixels`)."
            }
            media_type: "image/*"
          }
        }
        components {
          control {
            field_ref: "safety_protocol_ack"
            type: CONTROL_TRIGGER
            label { text: "Acknowledge Canopy & Wildlife Safety Protocol (Trigger Control)" }
            hint { text: "Tap to confirm safety checklist completion (`OK`)." }
          }
        }
        components {
          control {
            field_ref: "calculated_shade_index"
            type: CONTROL_INPUT
            label { text: "Live Calculated Stand Summary (Read-Only Calculate Expression)" }
            hint {
              text: "Reactive XPath `calculate` field combining species, saplings, and canopy %."
            }
          }
        }
        components {
          control {
            field_ref: "soil_moisture_class"
            type: CONTROL_SELECT_ONE
            label { text: "Topsoil Moisture Regime" }
            itemset { instance_id: "soil_moisture_class" value_ref: "name" label_ref: "label" }
          }
        }
        components {
          control {
            field_ref: "field_notes"
            type: CONTROL_INPUT
            label { text: "Detailed Agronomist Observations (Multiline Textarea)" }
            hint { text: "Multi-line text input (`appearance=\"multiline\"`)." }
            appearance: "multiline"
          }
        }
        components {
          control {
            field_ref: "taxon_genus"
            type: CONTROL_SELECT_MULTIPLE
            label { text: "Genus" }
            hint {
              text: "Select every genus you observed. Select Other to type one that isn't listed."
            }
            itemset { instance_id: "taxon_genus" value_ref: "name" label_ref: "label" }
          }
        }
        components {
          control {
            field_ref: "taxon_genus_other"
            type: CONTROL_INPUT
            label { text: "Other genus" }
            hint { text: "Type the name as you would record it in your field notes." }
          }
        }
        components {
          control {
            field_ref: "taxon_species"
            type: CONTROL_SELECT_MULTIPLE
            label { text: "Species" }
            hint {
              text: "Lists the species of the genera you selected. Select Other to type one that isn't listed."
            }
            itemset {
              instance_id: "taxon_species"
              nodeset_filter: "string-length(parent_value) = 0 or selected(/data/taxon_genus, parent_value)"
              value_ref: "name"
              label_ref: "label"
            }
          }
        }
        components {
          control {
            field_ref: "taxon_species_other"
            type: CONTROL_INPUT
            label { text: "Other species" }
            hint { text: "Type the name as you would record it in your field notes." }
          }
        }
        components {
          control {
            field_ref: "taxon_subspecies"
            type: CONTROL_SELECT_MULTIPLE
            label { text: "Subspecies" }
            hint {
              text: "Lists the subspecies of the species you selected. Select Other to type one that isn't listed."
            }
            itemset {
              instance_id: "taxon_subspecies"
              nodeset_filter: "string-length(parent_value) = 0 or selected(/data/taxon_species, parent_value)"
              value_ref: "name"
              label_ref: "label"
            }
          }
        }
        components {
          control {
            field_ref: "taxon_subspecies_other"
            type: CONTROL_INPUT
            label { text: "Other subspecies" }
            hint { text: "Type the name as you would record it in your field notes." }
          }
        }
      }
      """
        .trimIndent(),
    sampleInstanceTextProto =
      """
      form_id: "eudr_shade_survey"
      form_version: "2026032901"
      data {
        fields {
          key: "dominant_shade_species"
          value { scalar_value { string_value: "Grevillea robusta" } }
        }
        fields {
          key: "shade_species_choice"
          value { scalar_value { string_value: "erythrina_poeppigiana" } }
        }
        fields { key: "surviving_saplings_count" value { scalar_value { int32_value: 188 } } }
        fields { key: "mean_dbh_cm" value { scalar_value { double_value: 28.4 } } }
        fields { key: "canopy_cover_pct" value { scalar_value { int32_value: 70 } } }
        fields { key: "eudr_compliant_buffer" value { scalar_value { bool_value: true } } }
        fields {
          key: "survey_date"
          value { scalar_value { date_value { year: 2026 month: 9 day: 24 } } }
        }
        fields {
          key: "arrival_time"
          value { scalar_value { time_value { hours: 8 minutes: 30 } } }
        }
        fields { key: "canopy_health_rating" value { scalar_value { string_value: "good" } } }
        fields {
          key: "certification_schemes"
          value {
            list_value {
              values { string_value: "rainforest_alliance" }
              values { string_value: "organic_eu" }
            }
          }
        }
        fields {
          key: "conservation_priority_rank"
          value {
            list_value {
              values { string_value: "riparian_buffer" }
              values { string_value: "native_canopy" }
              values { string_value: "soil_carbon" }
            }
          }
        }
        fields {
          key: "plot_center_gps"
          value {
            scalar_value {
              geopoint_value {
                latitude: -1.292066
                longitude: 36.821946
                altitude_meters: 1680.0
                accuracy_meters: 4.2
              }
            }
          }
        }
        fields {
          key: "riparian_transect"
          value {
            scalar_value {
              geotrace_value {
                points {
                  latitude: -1.2921
                  longitude: 36.8219
                  altitude_meters: 1680.0
                  accuracy_meters: 3.5
                }
                points {
                  latitude: -1.2924
                  longitude: 36.8222
                  altitude_meters: 1679.0
                  accuracy_meters: 3.6
                }
              }
            }
          }
        }
        fields {
          key: "plot_boundary"
          value {
            scalar_value {
              geoshape_value {
                points {
                  latitude: -1.2921
                  longitude: 36.8219
                  altitude_meters: 1680.0
                  accuracy_meters: 3.5
                }
                points {
                  latitude: -1.2925
                  longitude: 36.8224
                  altitude_meters: 1681.0
                  accuracy_meters: 3.8
                }
                points {
                  latitude: -1.2918
                  longitude: 36.8228
                  altitude_meters: 1682.0
                  accuracy_meters: 3.2
                }
                points {
                  latitude: -1.2921
                  longitude: 36.8219
                  altitude_meters: 1680.0
                  accuracy_meters: 3.5
                }
              }
            }
          }
        }
        fields {
          key: "leaf_voucher_photo"
          value { scalar_value { binary_value: "erythrina_voucher_104.jpg" } }
        }
        fields { key: "safety_protocol_ack" value { scalar_value { string_value: "OK" } } }
        fields {
          key: "soil_moisture_class"
          value { scalar_value { string_value: "moist_well_drained" } }
        }
        fields {
          key: "field_notes"
          value {
            scalar_value {
              string_value: "Healthy Erythrina canopy with active natural regeneration."
            }
          }
        }
        fields {
          key: "taxon_genus"
          value {
            list_value { values { string_value: "arborea" } values { string_value: "other" } }
          }
        }
        fields { key: "taxon_genus_other" value { scalar_value { string_value: "Silvestra" } } }
        fields {
          key: "taxon_species"
          value {
            list_value {
              values { string_value: "arborea_alta" }
              values { string_value: "arborea_rubra" }
            }
          }
        }
        fields { key: "taxon_species_other" value { scalar_value { string_value: "" } } }
        fields {
          key: "taxon_subspecies"
          value { list_value { values { string_value: "arborea_alta_borealis" } } }
        }
        fields { key: "taxon_subspecies_other" value { scalar_value { string_value: "" } } }
      }
      """
        .trimIndent(),
  ),
  GOOGLE_EARTH_PLOT_INTERPRETATION(
    id = "google_earth_plot_interpretation",
    shortLabel = "6. Google Earth Plot Interpretation",
    title = "Peatland & Canopy Change Interpretation (Google Earth)",
    subtitle =
      "Interprets predefined sample plots (`interpretation_plots`) in Google Earth 3D & historical imagery using strictly Earth-compatible question types.",
    badgeText = "Google Earth • Sample Plots",
    requiresEntity = true,
    formTextProto =
      """
      form_id: "form-google-earth-interpretation"
      title: "Peatland & Canopy Change Interpretation (Google Earth)"
      version: "1"
      model {
        primary_instance {
          record_schema {
            name: "data"
            title: "Peatland & Canopy Change Interpretation (Google Earth)"
            fields { name: "target_entity" type: TYPE_SELECT_ONE }
            fields { name: "land_use_transition" type: TYPE_SELECT_ONE }
            fields { name: "canopy_stratum" type: TYPE_SELECT_ONE }
            fields { name: "canopy_cover_pct" type: TYPE_INT32 }
            fields { name: "disturbance_drivers" type: TYPE_SELECT_MULTIPLE }
            fields { name: "deforestation_free_status" type: TYPE_SELECT_ONE }
            fields { name: "imagery_acquisition_date" type: TYPE_DATE }
            fields { name: "interpreter_notes" type: TYPE_STRING }
          }
        }
        secondary_instances {
          id: "interpretation_plots"
          uri: "jr://file-csv/interpretation_plots.csv"
          rows {
            fields {
              key: "name"
              value { scalar_value { string_value: "00000041-7e4a-5b2c-9d18-3f8a61c4e901" } }
            }
            fields {
              key: "label"
              value {
                scalar_value { string_value: "PLT-GE-01 • Sebangau North Dome (-2.2086, 113.9174)" }
              }
            }
          }
          rows {
            fields {
              key: "name"
              value { scalar_value { string_value: "00000042-7e4a-5b2c-9d18-3f8a61c4e902" } }
            }
            fields {
              key: "label"
              value {
                scalar_value { string_value: "PLT-GE-02 • Kahayan Canal Block (-2.2086, 113.9252)" }
              }
            }
          }
          rows {
            fields {
              key: "name"
              value { scalar_value { string_value: "00000043-7e4a-5b2c-9d18-3f8a61c4e903" } }
            }
            fields {
              key: "label"
              value {
                scalar_value { string_value: "PLT-GE-03 • Central Peat Core (-2.2136, 113.9213)" }
              }
            }
          }
          rows {
            fields {
              key: "name"
              value { scalar_value { string_value: "00000044-7e4a-5b2c-9d18-3f8a61c4e904" } }
            }
            fields {
              key: "label"
              value {
                scalar_value {
                  string_value: "PLT-GE-04 • West Blackwater Buffer (-2.2186, 113.9174)"
                }
              }
            }
          }
          rows {
            fields {
              key: "name"
              value { scalar_value { string_value: "00000045-7e4a-5b2c-9d18-3f8a61c4e905" } }
            }
            fields {
              key: "label"
              value {
                scalar_value {
                  string_value: "PLT-GE-05 • South Drainage Margin (-2.2186, 113.9252)"
                }
              }
            }
          }
        }
        secondary_instances {
          id: "land_use_transition"
          rows {
            fields { key: "name" value { scalar_value { string_value: "stable_peat_forest" } } }
            fields {
              key: "label"
              value { scalar_value { string_value: "Stable Intact Peat Swamp Forest" } }
            }
            fields { key: "color" value { scalar_value { string_value: "#1B5E20" } } }
          }
          rows {
            fields { key: "name" value { scalar_value { string_value: "rewetted_restoration" } } }
            fields {
              key: "label"
              value { scalar_value { string_value: "Canal-Blocked Peat Rewetting & Regrowth" } }
            }
            fields { key: "color" value { scalar_value { string_value: "#00897B" } } }
          }
          rows {
            fields { key: "name" value { scalar_value { string_value: "selective_degradation" } } }
            fields {
              key: "label"
              value { scalar_value { string_value: "Degraded / Selectively Logged Canopy" } }
            }
            fields { key: "color" value { scalar_value { string_value: "#F9A825" } } }
          }
          rows {
            fields { key: "name" value { scalar_value { string_value: "recent_clearing_burn" } } }
            fields {
              key: "label"
              value { scalar_value { string_value: "Recent Canopy Clearing or Peat Burn Scar" } }
            }
            fields { key: "color" value { scalar_value { string_value: "#C62828" } } }
          }
        }
        secondary_instances {
          id: "canopy_stratum"
          rows {
            fields {
              key: "label"
              value { scalar_value { string_value: "Emergent Peat Dome Overstory (> 25m)" } }
            }
            fields {
              key: "collectone_image"
              value { scalar_value { string_value: "jr://images/canopy_stratum-emergent.png" } }
            }
            fields { key: "name" value { scalar_value { string_value: "emergent" } } }
          }
          rows {
            fields {
              key: "label"
              value { scalar_value { string_value: "Closed Mixed Swamp Canopy (12–25m)" } }
            }
            fields {
              key: "collectone_image"
              value { scalar_value { string_value: "jr://images/canopy_stratum-canopy.png" } }
            }
            fields { key: "name" value { scalar_value { string_value: "canopy" } } }
          }
          rows {
            fields {
              key: "label"
              value { scalar_value { string_value: "Regenerating Pioneers & Shrubs (3–12m)" } }
            }
            fields {
              key: "collectone_image"
              value { scalar_value { string_value: "jr://images/canopy_stratum-understory.png" } }
            }
            fields { key: "name" value { scalar_value { string_value: "understory" } } }
          }
          rows {
            fields {
              key: "label"
              value { scalar_value { string_value: "Open Ferns / Sedge / Exposed Peat (< 3m)" } }
            }
            fields {
              key: "collectone_image"
              value { scalar_value { string_value: "jr://images/canopy_stratum-ground_cover.png" } }
            }
            fields { key: "name" value { scalar_value { string_value: "ground_cover" } } }
          }
        }
        secondary_instances {
          id: "disturbance_drivers"
          rows {
            fields { key: "name" value { scalar_value { string_value: "none" } } }
            fields {
              key: "label"
              value { scalar_value { string_value: "None — Hydrologically Intact Dome" } }
            }
            fields { key: "color" value { scalar_value { string_value: "#2E7D32" } } }
          }
          rows {
            fields { key: "name" value { scalar_value { string_value: "drainage_canal" } } }
            fields {
              key: "label"
              value { scalar_value { string_value: "Drainage Canal / Ditch Excavation" } }
            }
            fields { key: "color" value { scalar_value { string_value: "#0277BD" } } }
          }
          rows {
            fields { key: "name" value { scalar_value { string_value: "selective_logging" } } }
            fields {
              key: "label"
              value { scalar_value { string_value: "Selective Timber Extraction Trails" } }
            }
            fields { key: "color" value { scalar_value { string_value: "#8D6E63" } } }
          }
          rows {
            fields { key: "name" value { scalar_value { string_value: "fire_scar" } } }
            fields {
              key: "label"
              value { scalar_value { string_value: "Dry-Season Burn Scar / Charred Peat" } }
            }
            fields { key: "color" value { scalar_value { string_value: "#D84315" } } }
          }
          rows {
            fields {
              key: "name"
              value { scalar_value { string_value: "plantation_encroachment" } }
            }
            fields {
              key: "label"
              value { scalar_value { string_value: "Smallholder / Estate Crop Encroachment" } }
            }
            fields { key: "color" value { scalar_value { string_value: "#F57F17" } } }
          }
        }
        secondary_instances {
          id: "deforestation_free_status"
          rows {
            fields { key: "name" value { scalar_value { string_value: "compliant_post_2020" } } }
            fields {
              key: "label"
              value {
                scalar_value { string_value: "Compliant — No Forest Conversion After Dec 31, 2020" }
              }
            }
            fields { key: "color" value { scalar_value { string_value: "#1E8E3E" } } }
          }
          rows {
            fields {
              key: "name"
              value { scalar_value { string_value: "needs_field_verification" } }
            }
            fields {
              key: "label"
              value {
                scalar_value { string_value: "Uncertain — Persistent Cloud / Needs Field Check" }
              }
            }
            fields { key: "color" value { scalar_value { string_value: "#F9AB00" } } }
          }
          rows {
            fields { key: "name" value { scalar_value { string_value: "non_compliant_clearing" } } }
            fields {
              key: "label"
              value { scalar_value { string_value: "Non-Compliant — Post-2020 Clearing Detected" } }
            }
            fields { key: "color" value { scalar_value { string_value: "#D93025" } } }
          }
        }
        bindings { field_path: "target_entity" type: TYPE_SELECT_ONE required_expression: "true()" }
        bindings {
          field_path: "land_use_transition"
          type: TYPE_SELECT_ONE
          required_expression: "true()"
          entity_saveto: "land_use_transition"
        }
        bindings {
          field_path: "canopy_stratum"
          type: TYPE_SELECT_ONE
          required_expression: "true()"
          entity_saveto: "canopy_stratum"
        }
        bindings {
          field_path: "canopy_cover_pct"
          type: TYPE_INT32
          constraint_expression: ". >= 0 and . <= 100"
          required_expression: "true()"
          constraint_message: "Canopy cover must be between 0 and 100."
          entity_saveto: "canopy_cover_pct"
        }
        bindings {
          field_path: "disturbance_drivers"
          type: TYPE_SELECT_MULTIPLE
          entity_saveto: "disturbance_drivers"
        }
        bindings {
          field_path: "deforestation_free_status"
          type: TYPE_SELECT_ONE
          required_expression: "true()"
          entity_saveto: "deforestation_free_status"
        }
        bindings {
          field_path: "imagery_acquisition_date"
          type: TYPE_DATE
          required_expression: "true()"
          entity_saveto: "imagery_acquisition_date"
        }
        bindings {
          field_path: "interpreter_notes"
          type: TYPE_STRING
          entity_saveto: "interpreter_notes"
        }
        bindings {
          field_path: "orx:meta/entities:entity/@id"
          type: TYPE_STRING
          read_only: true
          calculate_expression: "/data/target_entity"
        }
        bindings {
          field_path: "orx:meta/entities:entity/@baseVersion"
          type: TYPE_STRING
          read_only: true
          calculate_expression: "instance('interpretation_plots')/root/item[name = /data/target_entity]/__version"
        }
        entities {
          dataset: "interpretation_plots"
          update_condition: "1"
          property_mappings {
            entity_property: "land_use_transition"
            source_field_path: "land_use_transition"
          }
          property_mappings {
            entity_property: "canopy_stratum"
            source_field_path: "canopy_stratum"
          }
          property_mappings {
            entity_property: "canopy_cover_pct"
            source_field_path: "canopy_cover_pct"
          }
          property_mappings {
            entity_property: "disturbance_drivers"
            source_field_path: "disturbance_drivers"
          }
          property_mappings {
            entity_property: "deforestation_free_status"
            source_field_path: "deforestation_free_status"
          }
          property_mappings {
            entity_property: "imagery_acquisition_date"
            source_field_path: "imagery_acquisition_date"
          }
          property_mappings {
            entity_property: "interpreter_notes"
            source_field_path: "interpreter_notes"
          }
        }
        entities_version: "2024.1.0"
      }
      view {
        components {
          control {
            field_ref: "target_entity"
            type: CONTROL_SELECT_ONE
            label { text: "Map feature to update" }
            hint {
              text: "Filled in automatically when the form is opened from a map feature or Google Earth placemark."
            }
            itemset { instance_id: "interpretation_plots" value_ref: "name" label_ref: "label" }
          }
        }
        components {
          control {
            field_ref: "land_use_transition"
            type: CONTROL_SELECT_ONE
            label { text: "Multi-Temporal Land-Use Transition Class" }
            hint {
              text: "Compare 2020 baseline and latest high-resolution imagery inside the sample plot polygon."
            }
            itemset { instance_id: "land_use_transition" value_ref: "name" label_ref: "label" }
          }
        }
        components {
          control {
            field_ref: "canopy_stratum"
            type: CONTROL_SELECT_ONE
            label { text: "Dominant Overstory Canopy Stratum" }
            hint { text: "Inspect 3D crown structure and shadow length across the sample plot." }
            itemset { instance_id: "canopy_stratum" value_ref: "name" label_ref: "label" }
          }
        }
        components {
          control {
            field_ref: "canopy_cover_pct"
            type: CONTROL_INPUT
            label { text: "Estimated Live Tree Crown Cover (%)" }
            hint { text: "Estimate live tree crown closure within the plot boundary (0 to 100)." }
          }
        }
        components {
          control {
            field_ref: "disturbance_drivers"
            type: CONTROL_SELECT_MULTIPLE
            label { text: "Observed Disturbance & Hydrology Drivers" }
            hint {
              text: "Select all visible disturbance or drainage features intersecting the plot."
            }
            itemset { instance_id: "disturbance_drivers" value_ref: "name" label_ref: "label" }
          }
        }
        components {
          control {
            field_ref: "deforestation_free_status"
            type: CONTROL_SELECT_ONE
            label { text: "Post-2020 Deforestation-Free Assessment" }
            hint {
              text: "Record whether historical imagery confirms no natural forest conversion after December 31, 2020."
            }
            itemset {
              instance_id: "deforestation_free_status"
              value_ref: "name"
              label_ref: "label"
            }
          }
        }
        components {
          control {
            field_ref: "imagery_acquisition_date"
            type: CONTROL_INPUT
            label { text: "Latest Clear Satellite Imagery Date" }
            hint {
              text: "Record the acquisition date shown in the Google Earth imagery status bar."
            }
          }
        }
        components {
          control {
            field_ref: "interpreter_notes"
            type: CONTROL_INPUT
            label { text: "Visual Interpretation & Historical Timeline Notes" }
            hint {
              text: "Summarize key crown texture, canal blocking dams, or cloud-shadow observations."
            }
            appearance: "multiline"
          }
        }
      }
      """
        .trimIndent(),
    sampleInstanceTextProto =
      """
      form_id: "form-google-earth-interpretation"
      form_version: "1"
      data {
        fields {
          key: "target_entity"
          value { scalar_value { string_value: "00000041-7e4a-5b2c-9d18-3f8a61c4e901" } }
        }
        fields {
          key: "land_use_transition"
          value { scalar_value { string_value: "stable_peat_forest" } }
        }
        fields { key: "canopy_stratum" value { scalar_value { string_value: "emergent" } } }
        fields { key: "canopy_cover_pct" value { scalar_value { int32_value: 88 } } }
        fields {
          key: "disturbance_drivers"
          value { list_value { values { string_value: "none" } } }
        }
        fields {
          key: "deforestation_free_status"
          value { scalar_value { string_value: "compliant_post_2020" } }
        }
        fields {
          key: "imagery_acquisition_date"
          value { scalar_value { date_value { year: 2026 month: 8 day: 19 } } }
        }
        fields {
          key: "interpreter_notes"
          value {
            scalar_value {
              string_value: "Closed ramin and shorea peat dome canopy; zero canal intrusion across 2020-2026 timeline."
            }
          }
        }
      }
      """
        .trimIndent(),
  );

  /** Parsed [FormDefinition] domain wrapper for this example form. */
  val formDefinition: FormDefinition by lazy {
    FormDefinition(TextProtoSerializer.deserializeFormDef(formTextProto))
  }

  /** Parsed [FormRecordInstance] domain wrapper for this example form's sample submission. */
  val sampleRecordInstance: FormRecordInstance by lazy {
    FormRecordInstance(TextProtoSerializer.deserializeRecordInstance(sampleInstanceTextProto))
  }

  companion object {
    fun fromIdOrDefault(
      id: String?,
      default: WorkbenchExampleForm = ALL_FIELD_TYPES,
    ): WorkbenchExampleForm = entries.firstOrNull { it.id == id } ?: default
  }
}
