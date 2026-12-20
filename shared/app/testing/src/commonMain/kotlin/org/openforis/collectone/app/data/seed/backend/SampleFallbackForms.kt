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
import org.openforis.collectone.proto.forms.LanguageTranslation
import org.openforis.collectone.proto.forms.LocalizedString
import org.openforis.collectone.proto.forms.MediaRef
import org.openforis.collectone.proto.forms.ModelDef
import org.openforis.collectone.proto.forms.PreloadType
import org.openforis.collectone.proto.forms.PrimaryInstance
import org.openforis.collectone.proto.forms.RecordNode
import org.openforis.collectone.proto.forms.RecordSchema
import org.openforis.collectone.proto.forms.SecondaryInstance
import org.openforis.collectone.proto.forms.TranslationCatalog
import org.openforis.collectone.proto.forms.TypedValue
import org.openforis.collectone.proto.forms.ViewComponent
import org.openforis.collectone.proto.forms.ViewDef
import org.openforis.collectone.ui.WorkbenchExampleForm

/**
 * Form definitions of the sample forms, for sample data and tests: the workbench example forms for
 * the five example surveys, and a generated form (with choice questions per sample form) for every
 * other form.
 */
object SampleFallbackForms : FallbackFormProvider {
  override fun fallbackFormFor(form: FormPreviewItem): FormDefinition {
    BackendStaticTemplateSurveysData.compiledFormFor(form.id)?.let {
      return it
    }
    AllQuestionTypesShowcaseData.formDefinitionFor(form.id)?.let {
      return it
    }
    when (form.id) {
      "form-single-point-land-use" ->
        return WorkbenchExampleForm.SINGLE_POINT_LAND_USE.formDefinition
      "form-sample-plots-forest" ->
        return WorkbenchExampleForm.SAMPLE_PLOTS_FOREST_ASSESSMENT.formDefinition
      "form-commodity-perimeter-center" ->
        return WorkbenchExampleForm.COMMODITY_PERIMETER_AND_CENTER.formDefinition
      "form-household-past-individuals" ->
        return WorkbenchExampleForm.HOUSEHOLD_SURVEY_PAST_INDIVIDUALS.formDefinition
      "form-google-earth-interpretation" ->
        return WorkbenchExampleForm.GOOGLE_EARTH_PLOT_INTERPRETATION.formDefinition
      "form-coffee-parcel" -> return WorkbenchExampleForm.ALL_FIELD_TYPES.formDefinition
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
          q.options.mapIndexed { index, opt ->
            val cols = mutableMapOf("itextId" to "${q.name}-$index", "name" to opt.value)
            if (opt.colorHex.isNotBlank()) {
              cols["color"] = opt.colorHex
            }
            secondaryInstanceRow(cols)
          },
      )
    }
    val itextStrings = buildMap {
      choiceQuestions.forEach { q ->
        q.options.forEachIndexed { index, opt ->
          put(
            "${q.name}-$index",
            LocalizedString(
              value_ = opt.label,
              media = if (opt.imageUri.isNotBlank()) MediaRef(image_uri = opt.imageUri) else null,
            ),
          )
        }
      }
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
                label_ref = "jr:itext(itextId)",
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
            translations =
              TranslationCatalog(
                languages =
                  listOf(
                    LanguageTranslation(
                      language = "default",
                      is_default = true,
                      strings = itextStrings,
                    )
                  )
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
}
