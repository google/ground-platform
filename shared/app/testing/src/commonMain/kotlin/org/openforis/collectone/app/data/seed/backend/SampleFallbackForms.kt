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
package org.openforis.collectone.app.data.seed.backend

import org.openforis.collectone.app.domain.model.FormPreviewItem
import org.openforis.collectone.app.domain.repository.FallbackFormProvider
import org.openforis.collectone.core.forms.media.ChoiceImages
import org.openforis.collectone.core.forms.model.FormDefinition
import org.openforis.collectone.core.forms.model.secondaryInstanceRow
import org.openforis.collectone.proto.forms.ControlDef
import org.openforis.collectone.proto.forms.ControlType
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.FieldBinding
import org.openforis.collectone.proto.forms.FieldDefinition
import org.openforis.collectone.proto.forms.FieldValue
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.ItemsetDef
import org.openforis.collectone.proto.forms.LabelDef
import org.openforis.collectone.proto.forms.ModelDef
import org.openforis.collectone.proto.forms.PreloadType
import org.openforis.collectone.proto.forms.PrimaryInstance
import org.openforis.collectone.proto.forms.RecordNode
import org.openforis.collectone.proto.forms.RecordSchema
import org.openforis.collectone.proto.forms.SecondaryInstance
import org.openforis.collectone.proto.forms.TypedValue
import org.openforis.collectone.proto.forms.ViewComponent
import org.openforis.collectone.proto.forms.ViewDef

/**
 * Form definitions of the sample forms, for sample data and tests: the workbench example forms for
 * the five example surveys, and a generated form (with choice questions per sample form) for every
 * other form.
 */
object SampleFallbackForms : FallbackFormProvider {
  override fun fallbackFormFor(form: FormPreviewItem): FormDefinition {
    AllQuestionTypesShowcaseData.formDefinitionFor(form.id)?.let {
      return it
    }
    if (form.id == "form-single-point-land-use") {
      return singlePointLandUseForm()
    }
    val safeFormId = form.id.replace('-', '_')
    val choiceQuestions = SampleFormChoiceQuestions.choiceQuestionsForForm(form.id)
    val choiceFields = choiceQuestions.map { q ->
      FieldDefinition(
        name = q.name,
        type =
          if (q.isMultiSelect) DataType.DATA_TYPE_SELECT_MULTIPLE
          else DataType.DATA_TYPE_SELECT_ONE,
      )
    }
    val choiceBindings = choiceQuestions.map { q ->
      FieldBinding(
        field_path = "/data/${q.name}",
        type =
          if (q.isMultiSelect) DataType.DATA_TYPE_SELECT_MULTIPLE
          else DataType.DATA_TYPE_SELECT_ONE,
        required_expression = "true()",
      )
    }
    val secondaryInstances = choiceQuestions.map { q ->
      SecondaryInstance(
        id = q.name,
        rows =
          q.options.map { opt ->
            val cols = mutableMapOf("name" to opt.value, "label" to opt.label)
            if (opt.colorHex.isNotBlank()) {
              cols["color"] = opt.colorHex
            }
            if (opt.imageUri.isNotBlank()) {
              cols[ChoiceImages.IMAGE_COLUMN] = opt.imageUri
            }
            secondaryInstanceRow(cols)
          },
      )
    }
    val choiceComponents = choiceQuestions.map { q ->
      ViewComponent(
        control =
          ControlDef(
            field_ref = "/data/${q.name}",
            type =
              if (q.isMultiSelect) ControlType.CONTROL_TYPE_SELECT_MULTIPLE
              else ControlType.CONTROL_TYPE_SELECT_ONE,
            label = LabelDef(text = q.label),
            hint = LabelDef(text = q.hint),
            itemset =
              ItemsetDef(
                instance_id = q.name,
                nodeset_path = "/root/item",
                value_ref = "name",
                label_ref = "label",
              ),
          )
      )
    }
    return FormDefinition(
      FormDef(
        form_id = safeFormId,
        title = form.title,
        version = form.version,
        model =
          ModelDef(
            primary_instance =
              PrimaryInstance(
                record_schema =
                  RecordSchema(
                    name = "data",
                    title = form.title,
                    fields =
                      listOf(
                        FieldDefinition(
                          name = "meta",
                          type = DataType.DATA_TYPE_MESSAGE,
                          fields =
                            listOf(
                              FieldDefinition(
                                name = "instanceID",
                                type = DataType.DATA_TYPE_STRING,
                              )
                            ),
                        ),
                        FieldDefinition(
                          name = "organizer_action_cta",
                          type = DataType.DATA_TYPE_STRING,
                        ),
                      ) +
                        choiceFields +
                        listOf(
                          FieldDefinition(
                            name = "collector_observation",
                            type = DataType.DATA_TYPE_STRING,
                          ),
                          FieldDefinition(
                            name = "canopy_or_parcel_metric",
                            type = DataType.DATA_TYPE_INT32,
                          ),
                        ),
                  ),
                default_values =
                  RecordNode(
                    fields =
                      mapOf(
                        "meta" to
                          FieldValue(
                            node_value =
                              RecordNode(
                                fields =
                                  mapOf(
                                    "instanceID" to
                                      FieldValue(scalar_value = TypedValue(string_value = ""))
                                  )
                              )
                          )
                      )
                  ),
              ),
            secondary_instances = secondaryInstances,
            bindings =
              listOf(
                FieldBinding(
                  field_path = "/data/meta/instanceID",
                  type = DataType.DATA_TYPE_STRING,
                  preload = PreloadType.PRELOAD_TYPE_UID,
                ),
                FieldBinding(
                  field_path = "/data/organizer_action_cta",
                  type = DataType.DATA_TYPE_STRING,
                  required_expression = "true()",
                ),
              ) +
                choiceBindings +
                listOf(
                  FieldBinding(
                    field_path = "/data/collector_observation",
                    type = DataType.DATA_TYPE_STRING,
                  ),
                  FieldBinding(
                    field_path = "/data/canopy_or_parcel_metric",
                    type = DataType.DATA_TYPE_INT32,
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
                      field_ref = "/data/organizer_action_cta",
                      type = ControlType.CONTROL_TYPE_INPUT,
                      label =
                        LabelDef(text = "Completed Form Action (${form.collectDataButtonLabel})"),
                    )
                )
              ) +
                choiceComponents +
                listOf(
                  ViewComponent(
                    control =
                      ControlDef(
                        field_ref = "/data/collector_observation",
                        type = ControlType.CONTROL_TYPE_INPUT,
                        label = LabelDef(text = "Field Observation Notes"),
                      )
                  ),
                  ViewComponent(
                    control =
                      ControlDef(
                        field_ref = "/data/canopy_or_parcel_metric",
                        type = ControlType.CONTROL_TYPE_INPUT,
                        label = LabelDef(text = "Measured Field Metric / Score (%)"),
                      )
                  ),
                )
          ),
      )
    )
  }

  private fun singlePointLandUseForm(): FormDefinition =
    FormDefinition(
      org.openforis.collectone.core.forms.serialization.TextProtoSerializer.deserializeFormDef(
        """
        form_id: "single_point_land_use"
        title: "Simple Point & Land Use Observation"
        version: "1"
        model {
          primary_instance {
            record_schema {
              name: "data"
              title: "Simple Point & Land Use Observation"
              fields { name: "sample_point" type: DATA_TYPE_GEOPOINT }
              fields { name: "land_use" type: DATA_TYPE_SELECT_ONE }
              fields { name: "observer_note" type: DATA_TYPE_STRING }
            }
          }
          bindings { field_path: "/data/sample_point" type: DATA_TYPE_GEOPOINT required_expression: "true()" entity_saveto: "geometry" }
          bindings { field_path: "/data/land_use" type: DATA_TYPE_SELECT_ONE required_expression: "true()" entity_saveto: "land_use" }
          bindings { field_path: "/data/observer_note" type: DATA_TYPE_STRING entity_saveto: "observer_note" }
          entities { dataset: "land_use_observations" create_condition: "true()" label_expression: "/data/land_use" }
        }
        view {
          components { control { field_ref: "/data/sample_point" type: CONTROL_TYPE_INPUT appearance: "placement-map" label { text: "Sample Point" } } }
          components {
            control {
              field_ref: "/data/land_use"
              type: CONTROL_TYPE_SELECT_ONE
              label { text: "Land Use" }
              choices { value: "primary_forest" label { text: "Primary Forest" } }
              choices { value: "agroforestry" label { text: "Agroforestry" } }
            }
          }
          components { control { field_ref: "/data/observer_note" type: CONTROL_TYPE_INPUT label { text: "Observer Note" } } }
        }
        """
      )
    )
}
