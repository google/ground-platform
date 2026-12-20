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
import org.openforis.collectone.core.forms.serialization.XFormsXmlSerializer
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
          "Every supported question type (text, multiline, note, int, decimal, range, boolean, date, time, dateTime, select1, dropdown, likert, multi-select, rank, geopoint, geotrace, geoshape, photo, video, audio, trigger, calculate, group, repeat, cascading select) with no required fields and no GPS accuracy or distance blocks.",
        version = "2026120901",
        targetDatasetId = "",
        targetDatasetName = "",
        questionCount = 26,
        collectDataButtonLabel = "Test All Question Types",
        requiresEntity = false,
        hasEntitySelectQuestion = false,
        openInGoogleEarth = false,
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
        collectDataButtonLabel = "Test Validation Checks",
        requiresEntity = false,
        hasEntitySelectQuestion = false,
        openInGoogleEarth = false,
      ),
    )

  val allQuestionTypesFormDefinition: FormDefinition by lazy {
    FormDefinition(XFormsXmlSerializer.deserializeFormDef(ALL_QUESTION_TYPES_XFORMS_XML))
  }

  val validationChecksFormDefinition: FormDefinition by lazy {
    FormDefinition(XFormsXmlSerializer.deserializeFormDef(VALIDATION_CHECKS_XFORMS_XML))
  }

  fun formDefinitionFor(formId: String): FormDefinition? =
    when (formId) {
      FORM_ALL_QUESTIONS_ID -> allQuestionTypesFormDefinition
      FORM_VALIDATION_CHECKS_ID -> validationChecksFormDefinition
      else -> null
    }

  val ALL_QUESTION_TYPES_XFORMS_XML: String =
    """
    <?xml version="1.0"?>
    <h:html xmlns="http://www.w3.org/2002/xforms"
            xmlns:h="http://www.w3.org/1999/xhtml"
            xmlns:jr="http://openrosa.org/javarosa"
            xmlns:orx="http://openrosa.org/xforms">
      <h:head>
        <h:title>All Question Types (Skippable)</h:title>
        <model orx:xforms-version="1.0.0">
          <instance>
            <data id="all_question_types_skippable" version="2026120901">
              <intro_note/>
              <short_text/>
              <long_text/>
              <integer_count/>
              <decimal_measurement/>
              <range_slider/>
              <boolean_toggle/>
              <calendar_date/>
              <local_time/>
              <date_and_time/>
              <single_select_radio/>
              <single_select_dropdown/>
              <likert_rating/>
              <multi_select_checkboxes/>
              <ordered_rank/>
              <location_point/>
              <trace_line/>
              <area_polygon/>
              <photo_upload/>
              <video_upload/>
              <audio_upload/>
              <ack_trigger/>
              <calculated_summary/>
              <field_list_group>
                <group_choice/>
                <group_notes/>
              </field_list_group>
              <repeat_items jr:template="">
                <item_label/>
                <item_value/>
              </repeat_items>
              <cascading_taxonomy>
                <taxon_genus/>
                <taxon_genus_other/>
                <taxon_species/>
              </cascading_taxonomy>
              <orx:meta>
                <orx:instanceID/>
              </orx:meta>
            </data>
          </instance>
          <instance id="shade_species">
            <root>
              <item>
                <name>erythrina_poeppigiana</name>
                <label>Erythrina poeppigiana (Mountain Immortelle)</label>
              </item>
              <item>
                <name>inga_edulis</name>
                <label>Inga edulis (Ice-cream-bean)</label>
              </item>
              <item>
                <name>cordia_alliodora</name>
                <label>Cordia alliodora (Spanish Elm)</label>
              </item>
              <item>
                <name>gliricidia_sepium</name>
                <label>Gliricidia sepium (Mother of Cocoa)</label>
              </item>
            </root>
          </instance>
          <instance id="likert_options">
            <root>
              <item>
                <name>very_poor</name>
                <label>1 - Very Poor</label>
                <color>#C62828</color>
              </item>
              <item>
                <name>poor</name>
                <label>2 - Poor</label>
                <color>#EF6C00</color>
              </item>
              <item>
                <name>moderate</name>
                <label>3 - Moderate</label>
                <color>#F9A825</color>
              </item>
              <item>
                <name>good</name>
                <label>4 - Good</label>
                <color>#558B2F</color>
              </item>
              <item>
                <name>excellent</name>
                <label>5 - Excellent</label>
                <color>#1B5E20</color>
              </item>
            </root>
          </instance>
          <instance id="multi_options">
            <root>
              <item>
                <name>rainforest_alliance</name>
                <label>Rainforest Alliance</label>
              </item>
              <item>
                <name>organic_eu</name>
                <label>Organic Certified</label>
              </item>
              <item>
                <name>fairtrade</name>
                <label>Fairtrade International</label>
              </item>
              <item>
                <name>carbon_verified</name>
                <label>Verified Carbon Standard</label>
              </item>
            </root>
          </instance>
          <instance id="taxon_genus">
            <root>
              <item>
                <name>coffea</name>
                <label>Coffea</label>
              </item>
              <item>
                <name>grevillea</name>
                <label>Grevillea</label>
              </item>
              <item>
                <name>other</name>
                <label>Other</label>
              </item>
            </root>
          </instance>
          <instance id="taxon_species">
            <root>
              <item>
                <name>coffea_arabica</name>
                <label>Coffea arabica</label>
                <parent_value>coffea</parent_value>
              </item>
              <item>
                <name>coffea_canephora</name>
                <label>Coffea canephora</label>
                <parent_value>coffea</parent_value>
              </item>
              <item>
                <name>grevillea_robusta</name>
                <label>Grevillea robusta</label>
                <parent_value>grevillea</parent_value>
              </item>
              <item>
                <name>other</name>
                <label>Other</label>
                <parent_value/>
              </item>
            </root>
          </instance>
          <bind nodeset="/data/intro_note" type="string" readonly="true()"/>
          <bind nodeset="/data/short_text" type="string"/>
          <bind nodeset="/data/long_text" type="string"/>
          <bind nodeset="/data/integer_count" type="int"/>
          <bind nodeset="/data/decimal_measurement" type="decimal"/>
          <bind nodeset="/data/range_slider" type="int"/>
          <bind nodeset="/data/boolean_toggle" type="boolean"/>
          <bind nodeset="/data/calendar_date" type="date"/>
          <bind nodeset="/data/local_time" type="time"/>
          <bind nodeset="/data/date_and_time" type="dateTime"/>
          <bind nodeset="/data/single_select_radio" type="select1"/>
          <bind nodeset="/data/single_select_dropdown" type="select1"/>
          <bind nodeset="/data/likert_rating" type="select1"/>
          <bind nodeset="/data/multi_select_checkboxes" type="select"/>
          <bind nodeset="/data/ordered_rank" type="rank"/>
          <bind nodeset="/data/location_point" type="geopoint"/>
          <bind nodeset="/data/trace_line" type="geotrace"/>
          <bind nodeset="/data/area_polygon" type="geoshape"/>
          <bind nodeset="/data/photo_upload" type="binary" orx:max-pixels="1600"/>
          <bind nodeset="/data/video_upload" type="binary"/>
          <bind nodeset="/data/audio_upload" type="binary"/>
          <bind nodeset="/data/ack_trigger" type="string"/>
          <bind nodeset="/data/calculated_summary"
                type="string"
                readonly="true()"
                calculate="concat('Text: ', /data/short_text, ' | Count: ', /data/integer_count, ' | Slider: ', /data/range_slider, '%')"/>
          <bind nodeset="/data/field_list_group/group_choice" type="select1"/>
          <bind nodeset="/data/field_list_group/group_notes" type="string"/>
          <bind nodeset="/data/repeat_items/item_label" type="string"/>
          <bind nodeset="/data/repeat_items/item_value" type="decimal"/>
          <bind nodeset="/data/cascading_taxonomy/taxon_genus" type="select"/>
          <bind nodeset="/data/cascading_taxonomy/taxon_genus_other" type="string" relevant="selected(/data/cascading_taxonomy/taxon_genus, 'other')"/>
          <bind nodeset="/data/cascading_taxonomy/taxon_species" type="select" relevant="string-length(/data/cascading_taxonomy/taxon_genus) &gt; 0"/>
        </model>
      </h:head>
      <h:body>
        <input ref="/data/intro_note">
          <label>All Question Types (Read-Only Note)</label>
          <hint>Every field in this form is optional and has no GPS accuracy or distance blocks — you can skip any or all fields.</hint>
        </input>
        <input ref="/data/short_text">
          <label>Short Text (String Input)</label>
          <hint>Single-line text input (`string`).</hint>
        </input>
        <input ref="/data/long_text" appearance="multiline">
          <label>Long Text (Multiline Textarea)</label>
          <hint>Multi-line text input (`appearance="multiline"`).</hint>
        </input>
        <input ref="/data/integer_count">
          <label>Whole Number (Integer Input)</label>
          <hint>Integer numeric input (`int`).</hint>
        </input>
        <input ref="/data/decimal_measurement">
          <label>Decimal Number (Decimal Input)</label>
          <hint>Floating-point numeric input (`decimal`).</hint>
        </input>
        <range ref="/data/range_slider" start="0" end="100" step="5">
          <label>Percentage Slider (Range Control)</label>
          <hint>Interactive slider from 0 to 100 in steps of 5 (`range`).</hint>
        </range>
        <input ref="/data/boolean_toggle">
          <label>Yes / No Switch (Boolean Toggle)</label>
          <hint>Boolean true/false toggle (`boolean`).</hint>
        </input>
        <input ref="/data/calendar_date">
          <label>Calendar Date (Date Picker)</label>
          <hint>ISO-8601 date (`date`).</hint>
        </input>
        <input ref="/data/local_time">
          <label>Time of Day (Time Picker)</label>
          <hint>Local time input (`time`).</hint>
        </input>
        <input ref="/data/date_and_time">
          <label>Date &amp; Time (Timestamp Picker)</label>
          <hint>Combined date and time input (`dateTime`).</hint>
        </input>
        <select1 ref="/data/single_select_radio">
          <label>Single Choice (Radio List)</label>
          <hint>Standard single-choice list (`select1`).</hint>
          <item>
            <label>Forest</label>
            <value>forest</value>
          </item>
          <item>
            <label>Agroforestry</label>
            <value>agroforestry</value>
          </item>
          <item>
            <label>Cropland</label>
            <value>cropland</value>
          </item>
          <item>
            <label>Wetland</label>
            <value>wetland</value>
          </item>
        </select1>
        <select1 ref="/data/single_select_dropdown" appearance="minimal">
          <label>Single Choice Dropdown (Select1 Minimal)</label>
          <hint>Dropdown backed by a secondary instance (`appearance="minimal"`).</hint>
          <itemset nodeset="instance('shade_species')/root/item">
            <value ref="name"/>
            <label ref="label"/>
          </itemset>
        </select1>
        <select1 ref="/data/likert_rating" appearance="likert">
          <label>Likert Scale (Select1 Likert)</label>
          <hint>5-point Likert rating scale (`appearance="likert"`).</hint>
          <itemset nodeset="instance('likert_options')/root/item">
            <value ref="name"/>
            <label ref="label"/>
          </itemset>
        </select1>
        <select ref="/data/multi_select_checkboxes">
          <label>Multiple Choice (Checkboxes)</label>
          <hint>Select any number of options (`select`).</hint>
          <itemset nodeset="instance('multi_options')/root/item">
            <value ref="name"/>
            <label ref="label"/>
          </itemset>
        </select>
        <rank ref="/data/ordered_rank">
          <label>Priority Ranking (Ordered Rank Control)</label>
          <hint>Reorder items from highest to lowest priority (`rank`).</hint>
          <item>
            <label>Biodiversity Protection</label>
            <value>biodiversity</value>
          </item>
          <item>
            <label>Watershed Restoration</label>
            <value>watershed</value>
          </item>
          <item>
            <label>Soil Carbon Retention</label>
            <value>soil_carbon</value>
          </item>
        </rank>
        <input ref="/data/location_point" appearance="placement-map">
          <label>Point Location (GeoPoint — Map Pan Allowed, No GPS Block)</label>
          <hint>Tap the map or use GPS with no accuracy threshold (`geopoint`).</hint>
        </input>
        <input ref="/data/trace_line" appearance="walk-or-draw placement-map">
          <label>Line / Path (GeoTrace — Draw or Walk, No GPS Block)</label>
          <hint>Draw or walk a polyline with no accuracy threshold (`geotrace`).</hint>
        </input>
        <input ref="/data/area_polygon" appearance="walk-or-draw placement-map">
          <label>Area / Boundary (GeoShape — Draw or Walk, No GPS Block)</label>
          <hint>Draw or walk a polygon with no accuracy threshold (`geoshape`).</hint>
        </input>
        <upload ref="/data/photo_upload" mediatype="image/*">
          <label>Photo Capture / Upload (Image)</label>
          <hint>Take or choose a photo (`mediatype="image/*"`).</hint>
        </upload>
        <upload ref="/data/video_upload" mediatype="video/*">
          <label>Video Capture / Upload (Video)</label>
          <hint>Record or choose a video (`mediatype="video/*"`).</hint>
        </upload>
        <upload ref="/data/audio_upload" mediatype="audio/*">
          <label>Audio Recording / Upload (Audio)</label>
          <hint>Record or choose an audio clip (`mediatype="audio/*"`).</hint>
        </upload>
        <trigger ref="/data/ack_trigger">
          <label>Acknowledgement Button (Trigger Control)</label>
          <hint>Optional tap-to-acknowledge control (`trigger`).</hint>
        </trigger>
        <input ref="/data/calculated_summary">
          <label>Calculated Summary (Read-Only Calculate)</label>
          <hint>Automatically updates from Short Text, Whole Number, and Slider (`calculate`).</hint>
        </input>
        <group ref="/data/field_list_group" appearance="field-list">
          <label>Grouped Fields (Field-List Group)</label>
          <select1 ref="/data/field_list_group/group_choice">
            <label>Moisture Regime</label>
            <item>
              <label>Dry</label>
              <value>dry</value>
            </item>
            <item>
              <label>Moist</label>
              <value>moist</value>
            </item>
            <item>
              <label>Saturated</label>
              <value>saturated</value>
            </item>
          </select1>
          <input ref="/data/field_list_group/group_notes" appearance="multiline">
            <label>Group Notes</label>
          </input>
        </group>
        <group ref="/data/repeat_items">
          <label>Repeating Measurements (Repeat Group)</label>
          <repeat nodeset="/data/repeat_items">
            <input ref="/data/repeat_items/item_label">
              <label>Item Tag</label>
            </input>
            <input ref="/data/repeat_items/item_value">
              <label>Measured Value</label>
            </input>
          </repeat>
        </group>
        <group ref="/data/cascading_taxonomy" appearance="field-list">
          <label>Cascading Multi-Select with Other</label>
          <select ref="/data/cascading_taxonomy/taxon_genus">
            <label>Genus</label>
            <hint>Select one or more genera, or Other to type a custom name.</hint>
            <itemset nodeset="instance('taxon_genus')/root/item">
              <value ref="name"/>
              <label ref="label"/>
            </itemset>
          </select>
          <input ref="/data/cascading_taxonomy/taxon_genus_other">
            <label>Other Genus</label>
          </input>
          <select ref="/data/cascading_taxonomy/taxon_species">
            <label>Species</label>
            <hint>Filtered by the selected genus.</hint>
            <itemset nodeset="instance('taxon_species')/root/item[string-length(parent_value) = 0 or selected(/data/cascading_taxonomy/taxon_genus, parent_value)]">
              <value ref="name"/>
              <label ref="label"/>
            </itemset>
          </select>
        </group>
      </h:body>
    </h:html>
    """
      .trimIndent()

  val VALIDATION_CHECKS_XFORMS_XML: String =
    """
    <?xml version="1.0"?>
    <h:html xmlns="http://www.w3.org/2002/xforms"
            xmlns:h="http://www.w3.org/1999/xhtml"
            xmlns:jr="http://openrosa.org/javarosa"
            xmlns:orx="http://openrosa.org/xforms">
      <h:head>
        <h:title>Validation Checks Showcase</h:title>
        <model orx:xforms-version="1.0.0">
          <instance>
            <data id="validation_checks_showcase" version="2026120901">
              <intro_note/>
              <site_code/>
              <plot_tag/>
              <contact_email/>
              <tree_count/>
              <soil_ph/>
              <canopy_cover_pct/>
              <min_height_m/>
              <max_height_m/>
              <forest_share_pct/>
              <cropland_share_pct/>
              <start_date/>
              <end_date/>
              <observed_threats/>
              <disturbance_flags/>
              <parcel_polygon/>
              <transect_line/>
              <has_permit/>
              <permit_number/>
              <orx:meta>
                <orx:instanceID/>
              </orx:meta>
            </data>
          </instance>
          <bind nodeset="/data/intro_note" type="string" readonly="true()"/>
          <bind nodeset="/data/site_code"
                type="string"
                constraint="string-length(.) &gt;= 3 and string-length(.) &lt;= 12"
                jr:constraintMsg="Site code must be between 3 and 12 characters long."/>
          <bind nodeset="/data/plot_tag"
                type="string"
                constraint="regex(., '^[A-Z]{2,3}-[0-9]{3,4}${'$'}')"
                jr:constraintMsg="Plot tag must match 2–3 uppercase letters, a hyphen, and 3–4 digits (e.g., KE-1042)."/>
          <bind nodeset="/data/contact_email"
                type="string"
                constraint="regex(., '^[^@\s]+@[^@\s]+\.[^@\s]+${'$'}')"
                jr:constraintMsg="Enter a valid email address (e.g., collector@example.org)."/>
          <bind nodeset="/data/tree_count"
                type="int"
                constraint=". &gt;= 1 and . &lt;= 500"
                jr:constraintMsg="Tree count must be between 1 and 500."/>
          <bind nodeset="/data/soil_ph"
                type="decimal"
                constraint=". &gt;= 3.5 and . &lt;= 9.5"
                jr:constraintMsg="Soil pH must be between 3.5 and 9.5."/>
          <bind nodeset="/data/canopy_cover_pct"
                type="int"
                constraint=". &gt;= 10 and . &lt;= 90"
                jr:constraintMsg="Canopy cover must be between 10% and 90%."/>
          <bind nodeset="/data/min_height_m"
                type="decimal"
                constraint=". &gt; 0"
                jr:constraintMsg="Minimum height must be greater than 0 m."/>
          <bind nodeset="/data/max_height_m"
                type="decimal"
                constraint="string-length(/data/min_height_m) = 0 or . &gt;= /data/min_height_m"
                jr:constraintMsg="Maximum height must be greater than or equal to minimum height."/>
          <bind nodeset="/data/forest_share_pct"
                type="int"
                constraint=". &gt;= 0 and . &lt;= 100"
                jr:constraintMsg="Forest share must be between 0% and 100%."/>
          <bind nodeset="/data/cropland_share_pct"
                type="int"
                constraint=". &gt;= 0 and . &lt;= 100 and (string-length(/data/forest_share_pct) = 0 or . + /data/forest_share_pct &lt;= 100)"
                jr:constraintMsg="Cropland share must be 0–100% and Forest % + Cropland % cannot exceed 100%."/>
          <bind nodeset="/data/start_date"
                type="date"
                constraint=". &lt;= today()"
                jr:constraintMsg="Start date cannot be in the future."/>
          <bind nodeset="/data/end_date"
                type="date"
                constraint="string-length(/data/start_date) = 0 or . &gt;= /data/start_date"
                jr:constraintMsg="End date must be on or after the start date."/>
          <bind nodeset="/data/observed_threats"
                type="select"
                constraint="count-selected(.) &gt;= 2 and count-selected(.) &lt;= 3"
                jr:constraintMsg="Select between 2 and 3 threats."/>
          <bind nodeset="/data/disturbance_flags"
                type="select"
                constraint="not(selected(., 'none')) or count-selected(.) = 1"
                jr:constraintMsg="'None observed' cannot be combined with other disturbance types."/>
          <bind nodeset="/data/parcel_polygon"
                type="geoshape"
                constraint="not(intersects(.)) and area(.) &gt;= 100 and area(.) &lt;= 10000000"
                jr:constraintMsg="Polygon must not self-intersect and must have an area between 100 m² and 1,000 ha."/>
          <bind nodeset="/data/transect_line"
                type="geotrace"
                constraint="distance(.) &gt;= 10"
                jr:constraintMsg="Transect line must be at least 10 meters long."/>
          <bind nodeset="/data/has_permit" type="select1"/>
          <bind nodeset="/data/permit_number"
                type="string"
                relevant="/data/has_permit = 'yes'"
                constraint="regex(., '^PRM-[0-9]{4}${'$'}')"
                jr:constraintMsg="Permit number must match PRM-1234."/>
        </model>
      </h:head>
      <h:body>
        <input ref="/data/intro_note">
          <label>Validation Checks Showcase</label>
          <hint>No field is required and no GPS accuracy rule is enforced. Leave fields blank to skip, or enter out-of-bounds values to trigger each validation check.</hint>
        </input>
        <input ref="/data/site_code">
          <label>Site Code (Text Length: 3–12 chars)</label>
          <hint>Try 'AB' (too short) vs 'SITE-01' (valid).</hint>
        </input>
        <input ref="/data/plot_tag">
          <label>Plot Tag (Regex: XX-0000)</label>
          <hint>Must match 2–3 uppercase letters, a hyphen, and 3–4 digits (e.g., KE-1042).</hint>
        </input>
        <input ref="/data/contact_email">
          <label>Contact Email (Email Regex)</label>
          <hint>Must look like collector@example.org.</hint>
        </input>
        <input ref="/data/tree_count">
          <label>Tree Count (Integer Range: 1–500)</label>
          <hint>Try `0` or `501` to trigger the constraint.</hint>
        </input>
        <input ref="/data/soil_ph">
          <label>Soil pH (Decimal Range: 3.5–9.5)</label>
          <hint>Try `2.0` or `11.5` to trigger the constraint.</hint>
        </input>
        <range ref="/data/canopy_cover_pct" start="0" end="100" step="5">
          <label>Canopy Cover % (Slider Range + 10–90% Constraint)</label>
          <hint>Slider spans 0–100%, but values below 10% or above 90% fail validation.</hint>
        </range>
        <input ref="/data/min_height_m">
          <label>Minimum Tree Height in m (Must be &gt; 0)</label>
          <hint>Cross-checked against Maximum Tree Height below.</hint>
        </input>
        <input ref="/data/max_height_m">
          <label>Maximum Tree Height in m (Cross-Field: &gt;= Min Height)</label>
          <hint>Enter a value smaller than Minimum Tree Height to trigger the cross-field check.</hint>
        </input>
        <input ref="/data/forest_share_pct">
          <label>Forest Cover Share % (0–100%)</label>
          <hint>Combined with Cropland Share % below (total must be &lt;= 100%).</hint>
        </input>
        <input ref="/data/cropland_share_pct">
          <label>Cropland Share % (Cross-Field Sum &lt;= 100%)</label>
          <hint>Try values where Forest % + Cropland % exceeds 100%.</hint>
        </input>
        <input ref="/data/start_date">
          <label>Survey Start Date (Not in Future: &lt;= today)</label>
          <hint>Pick a future date to trigger the date bound check.</hint>
        </input>
        <input ref="/data/end_date">
          <label>Survey End Date (Cross-Field: &gt;= Start Date)</label>
          <hint>Pick a date earlier than Start Date to trigger the cross-field date check.</hint>
        </input>
        <select ref="/data/observed_threats">
          <label>Observed Threats (Multi-Select Count: 2–3 selections)</label>
          <hint>Select 1 or 4 options to trigger `count-selected(.)` validation.</hint>
          <item>
            <label>Illegal Logging</label>
            <value>logging</value>
          </item>
          <item>
            <label>Wildfire</label>
            <value>wildfire</value>
          </item>
          <item>
            <label>Agricultural Encroachment</label>
            <value>encroachment</value>
          </item>
          <item>
            <label>Invasive Species</label>
            <value>invasive</value>
          </item>
          <item>
            <label>Erosion</label>
            <value>erosion</value>
          </item>
        </select>
        <select ref="/data/disturbance_flags">
          <label>Disturbance Flags (Mutually Exclusive 'None')</label>
          <hint>Selecting 'None observed' together with another option fails validation.</hint>
          <item>
            <label>None observed</label>
            <value>none</value>
          </item>
          <item>
            <label>Fire scars</label>
            <value>fire</value>
          </item>
          <item>
            <label>Selective logging</label>
            <value>logging</value>
          </item>
          <item>
            <label>Livestock grazing</label>
            <value>grazing</value>
          </item>
        </select>
        <input ref="/data/parcel_polygon" appearance="walk-or-draw placement-map">
          <label>Parcel Polygon (Area 100 m²–1,000 ha &amp; No Self-Intersection)</label>
          <hint>Map drawing allowed with no GPS accuracy check. Validates `not(intersects(.))` and `area(.)`.</hint>
        </input>
        <input ref="/data/transect_line" appearance="walk-or-draw placement-map">
          <label>Transect Line (Minimum Length &gt;= 10 m)</label>
          <hint>Map drawing allowed with no GPS accuracy check. Validates `distance(.) &gt;= 10`.</hint>
        </input>
        <select1 ref="/data/has_permit">
          <label>Does this site have a harvesting permit? (Conditional Reveal)</label>
          <hint>Select 'Yes' to reveal the Permit Number field with pattern validation.</hint>
          <item>
            <label>Yes</label>
            <value>yes</value>
          </item>
          <item>
            <label>No</label>
            <value>no</value>
          </item>
        </select1>
        <input ref="/data/permit_number">
          <label>Permit Number (Conditional Regex: PRM-0000)</label>
          <hint>Shown only when 'Yes' is selected above; must match PRM- followed by 4 digits (e.g., PRM-1234).</hint>
        </input>
      </h:body>
    </h:html>
    """
      .trimIndent()
}
