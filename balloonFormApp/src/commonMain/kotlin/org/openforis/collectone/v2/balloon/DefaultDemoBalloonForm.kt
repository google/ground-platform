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

package org.openforis.collectone.v2.balloon

import openforis.collectone.v1.forms.ChoiceItem
import openforis.collectone.v1.forms.ControlDef
import openforis.collectone.v1.forms.ControlType
import openforis.collectone.v1.forms.DataType
import openforis.collectone.v1.forms.FieldBinding
import openforis.collectone.v1.forms.FieldDefinition
import openforis.collectone.v1.forms.FormDef
import openforis.collectone.v1.forms.LabelDef
import openforis.collectone.v1.forms.ModelDef
import openforis.collectone.v1.forms.PreloadType
import openforis.collectone.v1.forms.PrimaryInstance
import openforis.collectone.v1.forms.RecordSchema
import openforis.collectone.v1.forms.ViewComponent
import openforis.collectone.v1.forms.ViewDef

/**
 * Built-in demo form used when `balloon-form.html` is opened directly without an embedded survey
 * `FormDef` payload.
 */
fun defaultDemoBalloonForm(): BalloonFormEntry {
  val formDef =
    FormDef(
      form_id = "plot_interpretation_form",
      title = "Plot Land Cover & Deforestation Assessment",
      version = "1",
      model =
        ModelDef(
          primary_instance =
            PrimaryInstance(
              record_schema =
                RecordSchema(
                  name = "data",
                  title = "Plot Land Cover & Deforestation Assessment",
                  fields =
                    listOf(
                      FieldDefinition(
                        name = "meta",
                        type = DataType.TYPE_MESSAGE,
                        fields =
                          listOf(FieldDefinition(name = "instanceID", type = DataType.TYPE_STRING)),
                      ),
                      FieldDefinition(name = "land_use_class", type = DataType.TYPE_STRING),
                      FieldDefinition(name = "canopy_cover_pct", type = DataType.TYPE_INT32),
                      FieldDefinition(name = "deforestation_free", type = DataType.TYPE_STRING),
                      FieldDefinition(name = "disturbance_drivers", type = DataType.TYPE_STRING),
                      FieldDefinition(name = "interpreter_notes", type = DataType.TYPE_STRING),
                    ),
                )
            ),
          bindings =
            listOf(
              FieldBinding(
                field_path = "/data/meta/instanceID",
                type = DataType.TYPE_STRING,
                preload = PreloadType.PRELOAD_UID,
              ),
              FieldBinding(
                field_path = "/data/land_use_class",
                type = DataType.TYPE_STRING,
                required_expression = "true()",
              ),
              FieldBinding(
                field_path = "/data/canopy_cover_pct",
                type = DataType.TYPE_INT32,
                required_expression = "true()",
                constraint_expression = ". >= 0 and . <= 100",
                constraint_message = "Enter a canopy percentage between 0 and 100.",
              ),
              FieldBinding(
                field_path = "/data/deforestation_free",
                type = DataType.TYPE_STRING,
                required_expression = "true()",
              ),
              FieldBinding(
                field_path = "/data/disturbance_drivers",
                type = DataType.TYPE_STRING,
                relevant_expression = "/data/deforestation_free != 'yes'",
              ),
              FieldBinding(
                field_path = "/data/interpreter_notes",
                type = DataType.TYPE_STRING,
              ),
            ),
        ),
      view =
        ViewDef(
          components =
            listOf(
              ViewComponent(
                control =
                  ControlDef(
                    field_ref = "/data/land_use_class",
                    type = ControlType.CONTROL_SELECT_ONE,
                    label = LabelDef(text = "IPCC Land Use Category"),
                    hint =
                      LabelDef(
                        text = "Classify the primary land use visible inside the plot boundary."
                      ),
                    choices =
                      listOf(
                        ChoiceItem(
                          value_ = "forest",
                          label = LabelDef(text = "Forest land (≥10% canopy)"),
                          properties = mapOf("color" to "#1B5E20"),
                        ),
                        ChoiceItem(
                          value_ = "agroforestry",
                          label = LabelDef(text = "Shade agroforestry / perennial crop"),
                          properties = mapOf("color" to "#689F38"),
                        ),
                        ChoiceItem(
                          value_ = "cropland",
                          label = LabelDef(text = "Annual cropland"),
                          properties = mapOf("color" to "#FBC02D"),
                        ),
                        ChoiceItem(
                          value_ = "grassland",
                          label = LabelDef(text = "Grassland / pasture"),
                          properties = mapOf("color" to "#F37C22"),
                        ),
                        ChoiceItem(
                          value_ = "wetland",
                          label = LabelDef(text = "Wetland / riparian"),
                          properties = mapOf("color" to "#0288D1"),
                        ),
                        ChoiceItem(
                          value_ = "settlement",
                          label = LabelDef(text = "Settlement / infrastructure"),
                          properties = mapOf("color" to "#D13135"),
                        ),
                      ),
                  )
              ),
              ViewComponent(
                control =
                  ControlDef(
                    field_ref = "/data/canopy_cover_pct",
                    type = ControlType.CONTROL_INPUT,
                    label = LabelDef(text = "Tree Canopy Cover (%)"),
                    hint = LabelDef(text = "Estimated crown cover from 0 to 100%."),
                  )
              ),
              ViewComponent(
                control =
                  ControlDef(
                    field_ref = "/data/deforestation_free",
                    type = ControlType.CONTROL_SELECT_ONE,
                    label = LabelDef(text = "Deforestation-Free Since 2020 Cutoff?"),
                    choices =
                      listOf(
                        ChoiceItem(
                          value_ = "yes",
                          label = LabelDef(text = "Yes — intact or established prior to 2020"),
                          properties = mapOf("color" to "#2E7D32"),
                        ),
                        ChoiceItem(
                          value_ = "no",
                          label = LabelDef(text = "No — clearing detected after 2020"),
                          properties = mapOf("color" to "#C62828"),
                        ),
                        ChoiceItem(
                          value_ = "uncertain",
                          label = LabelDef(text = "Uncertain — cloud cover / needs field check"),
                          properties = mapOf("color" to "#F9A825"),
                        ),
                      ),
                  )
              ),
              ViewComponent(
                control =
                  ControlDef(
                    field_ref = "/data/disturbance_drivers",
                    type = ControlType.CONTROL_SELECT_MULTIPLE,
                    label = LabelDef(text = "Observed Disturbance Drivers"),
                    choices =
                      listOf(
                        ChoiceItem(
                          value_ = "agricultural_expansion",
                          label = LabelDef(text = "Agricultural expansion"),
                          properties = mapOf("color" to "#F9A825"),
                        ),
                        ChoiceItem(
                          value_ = "selective_logging",
                          label = LabelDef(text = "Selective logging"),
                          properties = mapOf("color" to "#8D6E63"),
                        ),
                        ChoiceItem(
                          value_ = "fire",
                          label = LabelDef(text = "Fire / burn scar"),
                          properties = mapOf("color" to "#D84315"),
                        ),
                        ChoiceItem(
                          value_ = "road_access",
                          label = LabelDef(text = "New road or track"),
                          properties = mapOf("color" to "#5C6BC0"),
                        ),
                      ),
                  )
              ),
              ViewComponent(
                control =
                  ControlDef(
                    field_ref = "/data/interpreter_notes",
                    type = ControlType.CONTROL_INPUT,
                    appearance = "multiline",
                    label = LabelDef(text = "Interpreter Notes"),
                    hint = LabelDef(text = "Optional imagery date, sensor, or verification notes."),
                  )
              ),
            )
        ),
    )
  return BalloonFormEntry(
    id = formDef.form_id,
    title = formDef.title,
    version = formDef.version,
    formDef = formDef,
  )
}
