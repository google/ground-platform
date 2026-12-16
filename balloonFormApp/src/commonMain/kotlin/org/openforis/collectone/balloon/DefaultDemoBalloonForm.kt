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
@file:OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)

package org.openforis.collectone.balloon

import org.openforis.collectone.proto.forms.ChoiceItem
import org.openforis.collectone.proto.forms.ControlDef
import org.openforis.collectone.proto.forms.ControlType
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.FieldBinding
import org.openforis.collectone.proto.forms.FieldDefinition
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.LabelDef
import org.openforis.collectone.proto.forms.ModelDef
import org.openforis.collectone.proto.forms.PreloadType
import org.openforis.collectone.proto.forms.PrimaryInstance
import org.openforis.collectone.proto.forms.RecordSchema
import org.openforis.collectone.proto.forms.ViewComponent
import org.openforis.collectone.proto.forms.ViewDef

/**
 * Built-in demo form used when `balloon-form.html` is opened directly without an embedded survey
 * `FormDef` payload.
 */
fun defaultDemoBalloonForm(): BalloonFormEntry {
  val formDef =
    FormDef(
      form_id = "plot_interpretation_form",
      title = DEMO_FORM_TITLE,
      version = "1",
      model = demoFormModel(),
      view = demoFormView(),
    )
  return BalloonFormEntry(
    id = formDef.form_id,
    title = formDef.title,
    version = formDef.version,
    formDef = formDef,
  )
}

private const val DEMO_FORM_TITLE = "Plot Land Cover & Deforestation Assessment"

private fun demoFormModel(): ModelDef =
  ModelDef(
    primary_instance =
      PrimaryInstance(
        record_schema =
          RecordSchema(
            name = "data",
            title = DEMO_FORM_TITLE,
            fields =
              listOf(
                FieldDefinition(
                  name = "meta",
                  type = DataType.DATA_TYPE_MESSAGE,
                  fields =
                    listOf(FieldDefinition(name = "instanceID", type = DataType.DATA_TYPE_STRING)),
                ),
                FieldDefinition(name = "land_use_class", type = DataType.DATA_TYPE_STRING),
                FieldDefinition(name = "canopy_cover_pct", type = DataType.DATA_TYPE_INT32),
                FieldDefinition(name = "deforestation_free", type = DataType.DATA_TYPE_STRING),
                FieldDefinition(name = "disturbance_drivers", type = DataType.DATA_TYPE_STRING),
                FieldDefinition(name = "interpreter_notes", type = DataType.DATA_TYPE_STRING),
              ),
          )
      ),
    bindings =
      listOf(
        FieldBinding(
          field_path = "/data/meta/instanceID",
          type = DataType.DATA_TYPE_STRING,
          preload = PreloadType.PRELOAD_TYPE_UID,
        ),
        FieldBinding(
          field_path = "/data/land_use_class",
          type = DataType.DATA_TYPE_STRING,
          required_expression = "true()",
        ),
        FieldBinding(
          field_path = "/data/canopy_cover_pct",
          type = DataType.DATA_TYPE_INT32,
          required_expression = "true()",
          constraint_expression = ". >= 0 and . <= 100",
          constraint_message = "Enter a canopy percentage between 0 and 100.",
        ),
        FieldBinding(
          field_path = "/data/deforestation_free",
          type = DataType.DATA_TYPE_STRING,
          required_expression = "true()",
        ),
        FieldBinding(
          field_path = "/data/disturbance_drivers",
          type = DataType.DATA_TYPE_STRING,
          relevant_expression = "/data/deforestation_free != 'yes'",
        ),
        FieldBinding(
          field_path = "/data/interpreter_notes",
          type = DataType.DATA_TYPE_STRING,
        ),
      ),
  )

private fun demoFormView(): ViewDef =
  ViewDef(
    components =
      listOf(
        ViewComponent(
          control =
            ControlDef(
              field_ref = "/data/land_use_class",
              type = ControlType.CONTROL_TYPE_SELECT_ONE,
              label = LabelDef(text = "IPCC Land Use Category"),
              hint =
                LabelDef(text = "Classify the primary land use visible inside the plot boundary."),
              choices =
                listOf(
                  coloredChoice("forest", "Forest land (≥10% canopy)", "#1B5E20"),
                  coloredChoice("agroforestry", "Shade agroforestry / perennial crop", "#689F38"),
                  coloredChoice("cropland", "Annual cropland", "#FBC02D"),
                  coloredChoice("grassland", "Grassland / pasture", "#F37C22"),
                  coloredChoice("wetland", "Wetland / riparian", "#0288D1"),
                  coloredChoice("settlement", "Settlement / infrastructure", "#D13135"),
                ),
            )
        ),
        ViewComponent(
          control =
            ControlDef(
              field_ref = "/data/canopy_cover_pct",
              type = ControlType.CONTROL_TYPE_INPUT,
              label = LabelDef(text = "Tree Canopy Cover (%)"),
              hint = LabelDef(text = "Estimated crown cover from 0 to 100%."),
            )
        ),
        ViewComponent(
          control =
            ControlDef(
              field_ref = "/data/deforestation_free",
              type = ControlType.CONTROL_TYPE_SELECT_ONE,
              label = LabelDef(text = "Deforestation-Free Since 2020 Cutoff?"),
              choices =
                listOf(
                  coloredChoice("yes", "Yes — intact or established prior to 2020", "#2E7D32"),
                  coloredChoice("no", "No — clearing detected after 2020", "#C62828"),
                  coloredChoice(
                    "uncertain",
                    "Uncertain — cloud cover / needs field check",
                    "#F9A825",
                  ),
                ),
            )
        ),
        ViewComponent(
          control =
            ControlDef(
              field_ref = "/data/disturbance_drivers",
              type = ControlType.CONTROL_TYPE_SELECT_MULTIPLE,
              label = LabelDef(text = "Observed Disturbance Drivers"),
              choices =
                listOf(
                  coloredChoice("agricultural_expansion", "Agricultural expansion", "#F9A825"),
                  coloredChoice("selective_logging", "Selective logging", "#8D6E63"),
                  coloredChoice("fire", "Fire / burn scar", "#D84315"),
                  coloredChoice("road_access", "New road or track", "#5C6BC0"),
                ),
            )
        ),
        ViewComponent(
          control =
            ControlDef(
              field_ref = "/data/interpreter_notes",
              type = ControlType.CONTROL_TYPE_INPUT,
              appearance = "multiline",
              label = LabelDef(text = "Interpreter Notes"),
              hint = LabelDef(text = "Optional imagery date, sensor, or verification notes."),
            )
        ),
      )
  )

private fun coloredChoice(value: String, text: String, color: String): ChoiceItem =
  ChoiceItem(
    value_ = value,
    label = LabelDef(text = text),
    properties = mapOf("color" to color),
  )
