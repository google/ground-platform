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
package org.openforis.collectone.app.data.seed.backend

import org.openforis.collectone.app.domain.model.FormPreviewItem
import org.openforis.collectone.app.domain.model.editor.SurveyArea
import org.openforis.collectone.core.forms.model.FormDefinition
import org.openforis.collectone.core.forms.serialization.TextProtoSerializer
import org.openforis.collectone.map.LatLng

/**
 * Sample survey showcasing every supported question type (all optional and skippable, with no GPS
 * accuracy/distance blocks) alongside a second form demonstrating a variety of non-required,
 * non-GPS-accuracy validation checks.
 */
object AllQuestionTypesShowcaseData {
  const val SURVEY_ID = "00000038-8f2a-5c1d-a4e0-7b9c3d5e6f01"
  const val FORM_ALL_QUESTIONS_ID = "form-all-question-types"
  const val FORM_VALIDATION_CHECKS_ID = "form-validation-checks"

  fun surveyArea() =
    SurveyArea(
      name = "Geneva Botanical Test Area, Switzerland",
      center = LatLng(46.2260, 6.1470),
      zoom = 13.0,
      parts =
        listOf(
          listOf(
            LatLng(46.2450, 6.1220),
            LatLng(46.2450, 6.1720),
            LatLng(46.2070, 6.1720),
            LatLng(46.2070, 6.1220),
          )
        ),
    )

  fun forms(): List<FormPreviewItem> =
    listOf(
      FormPreviewItem(
        id = FORM_ALL_QUESTIONS_ID,
        title = "All Question Types (Skippable)",
        description =
          "Every supported question type (text, multiline, note, int, decimal, range, boolean, date, time, dateTime, select1, dropdown, likert, multi-select, rank, geopoint, geotrace, geoshape, photo, trigger, calculate, cascading select) with no required fields and no GPS accuracy or distance blocks.",
        version = "2026120901",
        targetDatasetId = "",
        targetDatasetName = "",
        questionCount = 22,
        ctaLabel = "Test All Question Types",
        requiresEntity = false,
        hasEntitySelectQuestion = false,
      ),
      FormPreviewItem(
        id = FORM_VALIDATION_CHECKS_ID,
        title = "Validation Checks Showcase",
        description =
          "Demonstrates diverse validation constraints (text length, regex pattern, email format, numeric bounds, slider range, cross-field comparisons, sum cap, date bounds, multi-select counts, mutual exclusion, polygon area/self-intersection, line length, and conditional validation) with no required fields and no GPS accuracy rules.",
        version = "2026120901",
        targetDatasetId = "",
        targetDatasetName = "",
        questionCount = 17,
        ctaLabel = "Test Validation Checks",
        requiresEntity = false,
        hasEntitySelectQuestion = false,
      ),
    )

  val allQuestionTypesFormDefinition: FormDefinition by lazy {
    FormDefinition(TextProtoSerializer.deserializeFormDef(ALL_QUESTION_TYPES_FORM_TEXTPROTO))
  }

  val validationChecksFormDefinition: FormDefinition by lazy {
    FormDefinition(TextProtoSerializer.deserializeFormDef(VALIDATION_CHECKS_FORM_TEXTPROTO))
  }

  fun formDefinitionFor(formId: String): FormDefinition? =
    when (formId) {
      FORM_ALL_QUESTIONS_ID -> allQuestionTypesFormDefinition
      FORM_VALIDATION_CHECKS_ID -> validationChecksFormDefinition
      else -> null
    }

  val ALL_QUESTION_TYPES_FORM_TEXTPROTO: String =
    """
    form_id: "all_question_types_skippable"
    title: "All Question Types (Skippable)"
    version: "2026120901"
    model {
      primary_instance {
        record_schema {
          name: "data"
          title: "All Question Types (Skippable)"
          fields { name: "intro_note" type: TYPE_STRING }
          fields { name: "short_text" type: TYPE_STRING }
          fields { name: "long_text" type: TYPE_STRING }
          fields { name: "integer_count" type: TYPE_INT32 }
          fields { name: "decimal_measurement" type: TYPE_DOUBLE }
          fields { name: "range_slider" type: TYPE_INT32 }
          fields { name: "boolean_toggle" type: TYPE_BOOLEAN }
          fields { name: "calendar_date" type: TYPE_DATE }
          fields { name: "local_time" type: TYPE_TIME }
          fields { name: "date_and_time" type: TYPE_DATETIME }
          fields { name: "single_select_radio" type: TYPE_SELECT_ONE }
          fields { name: "single_select_dropdown" type: TYPE_SELECT_ONE }
          fields { name: "likert_rating" type: TYPE_SELECT_ONE }
          fields { name: "multi_select_checkboxes" type: TYPE_SELECT_MULTIPLE }
          fields { name: "ordered_rank" type: TYPE_SELECT_MULTIPLE }
          fields { name: "location_point" type: TYPE_GEOPOINT }
          fields { name: "trace_line" type: TYPE_GEOTRACE }
          fields { name: "area_polygon" type: TYPE_GEOSHAPE }
          fields { name: "photo_upload" type: TYPE_BINARY }
          fields { name: "ack_trigger" type: TYPE_STRING }
          fields { name: "calculated_summary" type: TYPE_STRING }
          fields { name: "taxon_genus" type: TYPE_SELECT_MULTIPLE }
          fields { name: "taxon_genus_other" type: TYPE_STRING }
          fields { name: "taxon_species" type: TYPE_SELECT_MULTIPLE }
        }
      }
      secondary_instances {
        id: "shade_species"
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
        id: "likert_options"
        rows {
          fields { key: "name" value { scalar_value { string_value: "very_poor" } } }
          fields { key: "label" value { scalar_value { string_value: "1 - Very Poor" } } }
          fields { key: "color" value { scalar_value { string_value: "#C62828" } } }
        }
        rows {
          fields { key: "name" value { scalar_value { string_value: "poor" } } }
          fields { key: "label" value { scalar_value { string_value: "2 - Poor" } } }
          fields { key: "color" value { scalar_value { string_value: "#EF6C00" } } }
        }
        rows {
          fields { key: "name" value { scalar_value { string_value: "moderate" } } }
          fields { key: "label" value { scalar_value { string_value: "3 - Moderate" } } }
          fields { key: "color" value { scalar_value { string_value: "#F9A825" } } }
        }
        rows {
          fields { key: "name" value { scalar_value { string_value: "good" } } }
          fields { key: "label" value { scalar_value { string_value: "4 - Good" } } }
          fields { key: "color" value { scalar_value { string_value: "#558B2F" } } }
        }
        rows {
          fields { key: "name" value { scalar_value { string_value: "excellent" } } }
          fields { key: "label" value { scalar_value { string_value: "5 - Excellent" } } }
          fields { key: "color" value { scalar_value { string_value: "#1B5E20" } } }
        }
      }
      secondary_instances {
        id: "multi_options"
        rows {
          fields { key: "name" value { scalar_value { string_value: "rainforest_alliance" } } }
          fields { key: "label" value { scalar_value { string_value: "Rainforest Alliance" } } }
        }
        rows {
          fields { key: "name" value { scalar_value { string_value: "organic_eu" } } }
          fields { key: "label" value { scalar_value { string_value: "Organic Certified" } } }
        }
        rows {
          fields { key: "name" value { scalar_value { string_value: "fairtrade" } } }
          fields { key: "label" value { scalar_value { string_value: "Fairtrade International" } } }
        }
        rows {
          fields { key: "name" value { scalar_value { string_value: "carbon_verified" } } }
          fields {
            key: "label"
            value { scalar_value { string_value: "Verified Carbon Standard" } }
          }
        }
      }
      secondary_instances {
        id: "taxon_genus"
        rows {
          fields { key: "name" value { scalar_value { string_value: "coffea" } } }
          fields { key: "label" value { scalar_value { string_value: "Coffea" } } }
        }
        rows {
          fields { key: "name" value { scalar_value { string_value: "grevillea" } } }
          fields { key: "label" value { scalar_value { string_value: "Grevillea" } } }
        }
        rows {
          fields { key: "name" value { scalar_value { string_value: "other" } } }
          fields { key: "label" value { scalar_value { string_value: "Other" } } }
        }
      }
      secondary_instances {
        id: "taxon_species"
        rows {
          fields { key: "name" value { scalar_value { string_value: "coffea_arabica" } } }
          fields { key: "label" value { scalar_value { string_value: "Coffea arabica" } } }
          fields { key: "parent_value" value { scalar_value { string_value: "coffea" } } }
        }
        rows {
          fields { key: "name" value { scalar_value { string_value: "coffea_canephora" } } }
          fields { key: "label" value { scalar_value { string_value: "Coffea canephora" } } }
          fields { key: "parent_value" value { scalar_value { string_value: "coffea" } } }
        }
        rows {
          fields { key: "name" value { scalar_value { string_value: "grevillea_robusta" } } }
          fields { key: "label" value { scalar_value { string_value: "Grevillea robusta" } } }
          fields { key: "parent_value" value { scalar_value { string_value: "grevillea" } } }
        }
        rows {
          fields { key: "name" value { scalar_value { string_value: "other" } } }
          fields { key: "label" value { scalar_value { string_value: "Other" } } }
          fields { key: "parent_value" value { scalar_value { string_value: "" } } }
        }
      }
      bindings { field_path: "intro_note" type: TYPE_STRING read_only: true }
      bindings { field_path: "short_text" type: TYPE_STRING }
      bindings { field_path: "long_text" type: TYPE_STRING }
      bindings { field_path: "integer_count" type: TYPE_INT32 }
      bindings { field_path: "decimal_measurement" type: TYPE_DOUBLE }
      bindings { field_path: "range_slider" type: TYPE_INT32 }
      bindings { field_path: "boolean_toggle" type: TYPE_BOOLEAN }
      bindings { field_path: "calendar_date" type: TYPE_DATE }
      bindings { field_path: "local_time" type: TYPE_TIME }
      bindings { field_path: "date_and_time" type: TYPE_DATETIME }
      bindings { field_path: "single_select_radio" type: TYPE_SELECT_ONE }
      bindings { field_path: "single_select_dropdown" type: TYPE_SELECT_ONE }
      bindings { field_path: "likert_rating" type: TYPE_SELECT_ONE }
      bindings { field_path: "multi_select_checkboxes" type: TYPE_SELECT_MULTIPLE }
      bindings { field_path: "ordered_rank" type: TYPE_SELECT_MULTIPLE }
      bindings { field_path: "location_point" type: TYPE_GEOPOINT }
      bindings { field_path: "trace_line" type: TYPE_GEOTRACE }
      bindings { field_path: "area_polygon" type: TYPE_GEOSHAPE }
      bindings { field_path: "photo_upload" type: TYPE_BINARY max_pixels: 1600 }
      bindings { field_path: "ack_trigger" type: TYPE_STRING }
      bindings {
        field_path: "calculated_summary"
        type: TYPE_STRING
        read_only: true
        calculate_expression: "concat('Text: ', /data/short_text, ' | Count: ', /data/integer_count, ' | Slider: ', /data/range_slider, '%')"
      }
      bindings { field_path: "taxon_genus" type: TYPE_SELECT_MULTIPLE }
      bindings {
        field_path: "taxon_genus_other"
        type: TYPE_STRING
        relevant_expression: "selected(/data/taxon_genus, 'other')"
      }
      bindings {
        field_path: "taxon_species"
        type: TYPE_SELECT_MULTIPLE
        relevant_expression: "string-length(/data/taxon_genus) > 0"
      }
    }
    view {
      components {
        control {
          field_ref: "intro_note"
          type: CONTROL_INPUT
          label { text: "All Question Types (Read-Only Note)" }
          hint {
            text: "Every field in this form is optional and has no GPS accuracy or distance blocks — you can skip any or all fields."
          }
        }
      }
      components {
        control {
          field_ref: "short_text"
          type: CONTROL_INPUT
          label { text: "Short Text (String Input)" }
          hint { text: "Single-line text input (`string`)." }
        }
      }
      components {
        control {
          field_ref: "long_text"
          type: CONTROL_INPUT
          label { text: "Long Text (Multiline Textarea)" }
          hint { text: "Multi-line text input (`appearance=\"multiline\"`)." }
          appearance: "multiline"
        }
      }
      components {
        control {
          field_ref: "integer_count"
          type: CONTROL_INPUT
          label { text: "Whole Number (Integer Input)" }
          hint { text: "Integer numeric input (`int`)." }
        }
      }
      components {
        control {
          field_ref: "decimal_measurement"
          type: CONTROL_INPUT
          label { text: "Decimal Number (Decimal Input)" }
          hint { text: "Floating-point numeric input (`decimal`)." }
        }
      }
      components {
        control {
          field_ref: "range_slider"
          type: CONTROL_RANGE
          label { text: "Percentage Slider (Range Control)" }
          hint { text: "Interactive slider from 0 to 100 in steps of 5 (`range`)." }
          range_config { end: 100.0 step: 5.0 }
        }
      }
      components {
        control {
          field_ref: "boolean_toggle"
          type: CONTROL_INPUT
          label { text: "Yes / No Switch (Boolean Toggle)" }
          hint { text: "Boolean true/false toggle (`boolean`)." }
        }
      }
      components {
        control {
          field_ref: "calendar_date"
          type: CONTROL_INPUT
          label { text: "Calendar Date (Date Picker)" }
          hint { text: "ISO-8601 date (`date`)." }
        }
      }
      components {
        control {
          field_ref: "local_time"
          type: CONTROL_INPUT
          label { text: "Time of Day (Time Picker)" }
          hint { text: "Local time input (`time`)." }
        }
      }
      components {
        control {
          field_ref: "date_and_time"
          type: CONTROL_INPUT
          label { text: "Date & Time (Timestamp Picker)" }
          hint { text: "Combined date and time input (`dateTime`)." }
        }
      }
      components {
        control {
          field_ref: "single_select_radio"
          type: CONTROL_SELECT_ONE
          label { text: "Single Choice (Radio List)" }
          hint { text: "Standard single-choice list (`select1`)." }
          choices { value: "forest" label { text: "Forest" } }
          choices { value: "agroforestry" label { text: "Agroforestry" } }
          choices { value: "cropland" label { text: "Cropland" } }
          choices { value: "wetland" label { text: "Wetland" } }
        }
      }
      components {
        control {
          field_ref: "single_select_dropdown"
          type: CONTROL_SELECT_ONE
          label { text: "Single Choice Dropdown (Select1 Minimal)" }
          hint { text: "Dropdown backed by a secondary instance (`appearance=\"minimal\"`)." }
          appearance: "minimal"
          itemset { instance_id: "shade_species" value_ref: "name" label_ref: "label" }
        }
      }
      components {
        control {
          field_ref: "likert_rating"
          type: CONTROL_SELECT_ONE
          label { text: "Likert Scale (Select1 Likert)" }
          hint { text: "5-point Likert rating scale (`appearance=\"likert\"`)." }
          appearance: "likert"
          itemset { instance_id: "likert_options" value_ref: "name" label_ref: "label" }
        }
      }
      components {
        control {
          field_ref: "multi_select_checkboxes"
          type: CONTROL_SELECT_MULTIPLE
          label { text: "Multiple Choice (Checkboxes)" }
          hint { text: "Select any number of options (`select`)." }
          itemset { instance_id: "multi_options" value_ref: "name" label_ref: "label" }
        }
      }
      components {
        control {
          field_ref: "ordered_rank"
          type: CONTROL_RANK
          label { text: "Priority Ranking (Ordered Rank Control)" }
          hint { text: "Reorder items from highest to lowest priority (`rank`)." }
          choices { value: "biodiversity" label { text: "Biodiversity Protection" } }
          choices { value: "watershed" label { text: "Watershed Restoration" } }
          choices { value: "soil_carbon" label { text: "Soil Carbon Retention" } }
        }
      }
      components {
        control {
          field_ref: "location_point"
          type: CONTROL_INPUT
          label { text: "Point Location (GeoPoint — Map Pan Allowed, No GPS Block)" }
          hint { text: "Tap the map or use GPS with no accuracy threshold (`geopoint`)." }
          appearance: "placement-map"
        }
      }
      components {
        control {
          field_ref: "trace_line"
          type: CONTROL_INPUT
          label { text: "Line / Path (GeoTrace — Draw or Walk, No GPS Block)" }
          hint { text: "Draw or walk a polyline with no accuracy threshold (`geotrace`)." }
          appearance: "walk-or-draw placement-map"
        }
      }
      components {
        control {
          field_ref: "area_polygon"
          type: CONTROL_INPUT
          label { text: "Area / Boundary (GeoShape — Draw or Walk, No GPS Block)" }
          hint { text: "Draw or walk a polygon with no accuracy threshold (`geoshape`)." }
          appearance: "walk-or-draw placement-map"
        }
      }
      components {
        control {
          field_ref: "photo_upload"
          type: CONTROL_UPLOAD
          label { text: "Photo Capture / Upload (Image)" }
          hint { text: "Take or choose a photo (`mediatype=\"image/*\"`)." }
          media_type: "image/*"
        }
      }
      components {
        control {
          field_ref: "ack_trigger"
          type: CONTROL_TRIGGER
          label { text: "Acknowledgement Button (Trigger Control)" }
          hint { text: "Optional tap-to-acknowledge control (`trigger`)." }
        }
      }
      components {
        control {
          field_ref: "calculated_summary"
          type: CONTROL_INPUT
          label { text: "Calculated Summary (Read-Only Calculate)" }
          hint {
            text: "Automatically updates from Short Text, Whole Number, and Slider (`calculate`)."
          }
        }
      }
      components {
        control {
          field_ref: "taxon_genus"
          type: CONTROL_SELECT_MULTIPLE
          label { text: "Genus" }
          hint { text: "Select one or more genera, or Other to type a custom name." }
          itemset { instance_id: "taxon_genus" value_ref: "name" label_ref: "label" }
        }
      }
      components {
        control { field_ref: "taxon_genus_other" type: CONTROL_INPUT label { text: "Other Genus" } }
      }
      components {
        control {
          field_ref: "taxon_species"
          type: CONTROL_SELECT_MULTIPLE
          label { text: "Species" }
          hint { text: "Filtered by the selected genus." }
          itemset {
            instance_id: "taxon_species"
            nodeset_filter: "string-length(parent_value) = 0 or selected(/data/taxon_genus, parent_value)"
            value_ref: "name"
            label_ref: "label"
          }
        }
      }
    }
    """
      .trimIndent()

  val VALIDATION_CHECKS_FORM_TEXTPROTO: String =
    """
    form_id: "validation_checks_showcase"
    title: "Validation Checks Showcase"
    version: "2026120901"
    model {
      primary_instance {
        record_schema {
          name: "data"
          title: "Validation Checks Showcase"
          fields { name: "intro_note" type: TYPE_STRING }
          fields { name: "site_code" type: TYPE_STRING }
          fields { name: "plot_tag" type: TYPE_STRING }
          fields { name: "contact_email" type: TYPE_STRING }
          fields { name: "tree_count" type: TYPE_INT32 }
          fields { name: "soil_ph" type: TYPE_DOUBLE }
          fields { name: "canopy_cover_pct" type: TYPE_INT32 }
          fields { name: "min_height_m" type: TYPE_DOUBLE }
          fields { name: "max_height_m" type: TYPE_DOUBLE }
          fields { name: "forest_share_pct" type: TYPE_INT32 }
          fields { name: "cropland_share_pct" type: TYPE_INT32 }
          fields { name: "start_date" type: TYPE_DATE }
          fields { name: "end_date" type: TYPE_DATE }
          fields { name: "observed_threats" type: TYPE_SELECT_MULTIPLE }
          fields { name: "disturbance_flags" type: TYPE_SELECT_MULTIPLE }
          fields { name: "parcel_polygon" type: TYPE_GEOSHAPE }
          fields { name: "transect_line" type: TYPE_GEOTRACE }
          fields { name: "has_permit" type: TYPE_SELECT_ONE }
          fields { name: "permit_number" type: TYPE_STRING }
        }
      }
      bindings { field_path: "intro_note" type: TYPE_STRING read_only: true }
      bindings {
        field_path: "site_code"
        type: TYPE_STRING
        constraint_expression: "string-length(.) >= 3 and string-length(.) <= 12"
        constraint_message: "Site code must be between 3 and 12 characters long."
      }
      bindings {
        field_path: "plot_tag"
        type: TYPE_STRING
        constraint_expression: "regex(., '^[A-Z]{2,3}-[0-9]{3,4}$')"
        constraint_message: "Plot tag must match 2–3 uppercase letters, a hyphen, and 3–4 digits (e.g., KE-1042)."
      }
      bindings {
        field_path: "contact_email"
        type: TYPE_STRING
        constraint_expression: "regex(., '^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$')"
        constraint_message: "Enter a valid email address (e.g., collector@example.org)."
      }
      bindings {
        field_path: "tree_count"
        type: TYPE_INT32
        constraint_expression: ". >= 1 and . <= 500"
        constraint_message: "Tree count must be between 1 and 500."
      }
      bindings {
        field_path: "soil_ph"
        type: TYPE_DOUBLE
        constraint_expression: ". >= 3.5 and . <= 9.5"
        constraint_message: "Soil pH must be between 3.5 and 9.5."
      }
      bindings {
        field_path: "canopy_cover_pct"
        type: TYPE_INT32
        constraint_expression: ". >= 10 and . <= 90"
        constraint_message: "Canopy cover must be between 10% and 90%."
      }
      bindings {
        field_path: "min_height_m"
        type: TYPE_DOUBLE
        constraint_expression: ". > 0"
        constraint_message: "Minimum height must be greater than 0 m."
      }
      bindings {
        field_path: "max_height_m"
        type: TYPE_DOUBLE
        constraint_expression: "string-length(/data/min_height_m) = 0 or . >= /data/min_height_m"
        constraint_message: "Maximum height must be greater than or equal to minimum height."
      }
      bindings {
        field_path: "forest_share_pct"
        type: TYPE_INT32
        constraint_expression: ". >= 0 and . <= 100"
        constraint_message: "Forest share must be between 0% and 100%."
      }
      bindings {
        field_path: "cropland_share_pct"
        type: TYPE_INT32
        constraint_expression: ". >= 0 and . <= 100 and (string-length(/data/forest_share_pct) = 0 or . + /data/forest_share_pct <= 100)"
        constraint_message: "Cropland share must be 0–100% and Forest % + Cropland % cannot exceed 100%."
      }
      bindings {
        field_path: "start_date"
        type: TYPE_DATE
        constraint_expression: ". <= today()"
        constraint_message: "Start date cannot be in the future."
      }
      bindings {
        field_path: "end_date"
        type: TYPE_DATE
        constraint_expression: "string-length(/data/start_date) = 0 or . >= /data/start_date"
        constraint_message: "End date must be on or after the start date."
      }
      bindings {
        field_path: "observed_threats"
        type: TYPE_SELECT_MULTIPLE
        constraint_expression: "count-selected(.) >= 2 and count-selected(.) <= 3"
        constraint_message: "Select between 2 and 3 threats."
      }
      bindings {
        field_path: "disturbance_flags"
        type: TYPE_SELECT_MULTIPLE
        constraint_expression: "not(selected(., 'none')) or count-selected(.) = 1"
        constraint_message: "'None observed' cannot be combined with other disturbance types."
      }
      bindings {
        field_path: "parcel_polygon"
        type: TYPE_GEOSHAPE
        constraint_expression: "not(intersects(.)) and area(.) >= 100 and area(.) <= 10000000"
        constraint_message: "Polygon must not self-intersect and must have an area between 100 m² and 1,000 ha."
      }
      bindings {
        field_path: "transect_line"
        type: TYPE_GEOTRACE
        constraint_expression: "distance(.) >= 10"
        constraint_message: "Transect line must be at least 10 meters long."
      }
      bindings { field_path: "has_permit" type: TYPE_SELECT_ONE }
      bindings {
        field_path: "permit_number"
        type: TYPE_STRING
        relevant_expression: "/data/has_permit = 'yes'"
        constraint_expression: "regex(., '^PRM-[0-9]{4}$')"
        constraint_message: "Permit number must match PRM-1234."
      }
    }
    view {
      components {
        control {
          field_ref: "intro_note"
          type: CONTROL_INPUT
          label { text: "Validation Checks Showcase" }
          hint {
            text: "No field is required and no GPS accuracy rule is enforced. Leave fields blank to skip, or enter out-of-bounds values to trigger each validation check."
          }
        }
      }
      components {
        control {
          field_ref: "site_code"
          type: CONTROL_INPUT
          label { text: "Site Code (Text Length: 3–12 chars)" }
          hint { text: "Try 'AB' (too short) vs 'SITE-01' (valid)." }
        }
      }
      components {
        control {
          field_ref: "plot_tag"
          type: CONTROL_INPUT
          label { text: "Plot Tag (Regex: XX-0000)" }
          hint {
            text: "Must match 2–3 uppercase letters, a hyphen, and 3–4 digits (e.g., KE-1042)."
          }
        }
      }
      components {
        control {
          field_ref: "contact_email"
          type: CONTROL_INPUT
          label { text: "Contact Email (Email Regex)" }
          hint { text: "Must look like collector@example.org." }
        }
      }
      components {
        control {
          field_ref: "tree_count"
          type: CONTROL_INPUT
          label { text: "Tree Count (Integer Range: 1–500)" }
          hint { text: "Try `0` or `501` to trigger the constraint." }
        }
      }
      components {
        control {
          field_ref: "soil_ph"
          type: CONTROL_INPUT
          label { text: "Soil pH (Decimal Range: 3.5–9.5)" }
          hint { text: "Try `2.0` or `11.5` to trigger the constraint." }
        }
      }
      components {
        control {
          field_ref: "canopy_cover_pct"
          type: CONTROL_RANGE
          label { text: "Canopy Cover % (Slider Range + 10–90% Constraint)" }
          hint { text: "Slider spans 0–100%, but values below 10% or above 90% fail validation." }
          range_config { end: 100.0 step: 5.0 }
        }
      }
      components {
        control {
          field_ref: "min_height_m"
          type: CONTROL_INPUT
          label { text: "Minimum Tree Height in m (Must be > 0)" }
          hint { text: "Cross-checked against Maximum Tree Height below." }
        }
      }
      components {
        control {
          field_ref: "max_height_m"
          type: CONTROL_INPUT
          label { text: "Maximum Tree Height in m (Cross-Field: >= Min Height)" }
          hint {
            text: "Enter a value smaller than Minimum Tree Height to trigger the cross-field check."
          }
        }
      }
      components {
        control {
          field_ref: "forest_share_pct"
          type: CONTROL_INPUT
          label { text: "Forest Cover Share % (0–100%)" }
          hint { text: "Combined with Cropland Share % below (total must be <= 100%)." }
        }
      }
      components {
        control {
          field_ref: "cropland_share_pct"
          type: CONTROL_INPUT
          label { text: "Cropland Share % (Cross-Field Sum <= 100%)" }
          hint { text: "Try values where Forest % + Cropland % exceeds 100%." }
        }
      }
      components {
        control {
          field_ref: "start_date"
          type: CONTROL_INPUT
          label { text: "Survey Start Date (Not in Future: <= today)" }
          hint { text: "Pick a future date to trigger the date bound check." }
        }
      }
      components {
        control {
          field_ref: "end_date"
          type: CONTROL_INPUT
          label { text: "Survey End Date (Cross-Field: >= Start Date)" }
          hint {
            text: "Pick a date earlier than Start Date to trigger the cross-field date check."
          }
        }
      }
      components {
        control {
          field_ref: "observed_threats"
          type: CONTROL_SELECT_MULTIPLE
          label { text: "Observed Threats (Multi-Select Count: 2–3 selections)" }
          hint { text: "Select 1 or 4 options to trigger `count-selected(.)` validation." }
          choices { value: "logging" label { text: "Illegal Logging" } }
          choices { value: "wildfire" label { text: "Wildfire" } }
          choices { value: "encroachment" label { text: "Agricultural Encroachment" } }
          choices { value: "invasive" label { text: "Invasive Species" } }
          choices { value: "erosion" label { text: "Erosion" } }
        }
      }
      components {
        control {
          field_ref: "disturbance_flags"
          type: CONTROL_SELECT_MULTIPLE
          label { text: "Disturbance Flags (Mutually Exclusive 'None')" }
          hint { text: "Selecting 'None observed' together with another option fails validation." }
          choices { value: "none" label { text: "None observed" } }
          choices { value: "fire" label { text: "Fire scars" } }
          choices { value: "logging" label { text: "Selective logging" } }
          choices { value: "grazing" label { text: "Livestock grazing" } }
        }
      }
      components {
        control {
          field_ref: "parcel_polygon"
          type: CONTROL_INPUT
          label { text: "Parcel Polygon (Area 100 m²–1,000 ha & No Self-Intersection)" }
          hint {
            text: "Map drawing allowed with no GPS accuracy check. Validates `not(intersects(.))` and `area(.)`."
          }
          appearance: "walk-or-draw placement-map"
        }
      }
      components {
        control {
          field_ref: "transect_line"
          type: CONTROL_INPUT
          label { text: "Transect Line (Minimum Length >= 10 m)" }
          hint {
            text: "Map drawing allowed with no GPS accuracy check. Validates `distance(.) >= 10`."
          }
          appearance: "walk-or-draw placement-map"
        }
      }
      components {
        control {
          field_ref: "has_permit"
          type: CONTROL_SELECT_ONE
          label { text: "Does this site have a harvesting permit? (Conditional Reveal)" }
          hint { text: "Select 'Yes' to reveal the Permit Number field with pattern validation." }
          choices { value: "yes" label { text: "Yes" } }
          choices { value: "no" label { text: "No" } }
        }
      }
      components {
        control {
          field_ref: "permit_number"
          type: CONTROL_INPUT
          label { text: "Permit Number (Conditional Regex: PRM-0000)" }
          hint {
            text: "Shown only when 'Yes' is selected above; must match PRM- followed by 4 digits (e.g., PRM-1234)."
          }
        }
      }
    }
    """
      .trimIndent()
}
