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
package org.openforis.collectone.ui

/** Forms shared by the runner UI tests. */
internal object RunnerTestForms {

  /** A required species question followed by an optional notes question. */
  fun speciesAndNotes(): FormRunnerViewModel =
    formController(
      """
      form_id: "trees"
      title: "Tree Survey"
      version: "1"
      model {
        primary_instance {
          record_schema {
            name: "data"
            title: "Tree Survey"
            fields { name: "species" type: DATA_TYPE_STRING }
            fields { name: "notes" type: DATA_TYPE_STRING }
          }
        }
        bindings {
          field_path: "species"
          type: DATA_TYPE_STRING
          required_expression: "true()"
          required_message: "Species is required"
        }
        bindings { field_path: "notes" type: DATA_TYPE_STRING }
      }
      view {
        components {
          control { field_ref: "species" type: CONTROL_TYPE_INPUT label { text: "Tree species" } }
        }
        components { control { field_ref: "notes" type: CONTROL_TYPE_INPUT label { text: "Notes" } } }
      }
      """
        .trimIndent()
    )

  /**
   * A cascading select matching the Form Designer's published shape (`parent_question_key` +
   * filtered `itemset`): Country (`Kenya` / `Uganda`) → Region (`Nairobi` / `Kampala` / `Other`).
   */
  fun cascadingCountryRegion(): FormRunnerViewModel {
    val base =
      org.openforis.collectone.core.forms.serialization.TextProtoSerializer.deserializeFormDef(
        """
        form_id: "locations"
        title: "Location Survey"
        version: "1"
        model {
          primary_instance {
            record_schema {
              name: "data"
              title: "Location Survey"
              fields { name: "country" type: DATA_TYPE_SELECT_ONE }
              fields { name: "region" type: DATA_TYPE_SELECT_ONE }
            }
          }
          secondary_instances {
            id: "region"
            rows {
              fields { key: "name" value { scalar_value { string_value: "nairobi" } } }
              fields { key: "label" value { scalar_value { string_value: "Nairobi" } } }
              fields { key: "parent_value" value { scalar_value { string_value: "kenya" } } }
            }
            rows {
              fields { key: "name" value { scalar_value { string_value: "kampala" } } }
              fields { key: "label" value { scalar_value { string_value: "Kampala" } } }
              fields { key: "parent_value" value { scalar_value { string_value: "uganda" } } }
            }
            rows {
              fields { key: "name" value { scalar_value { string_value: "other" } } }
              fields { key: "label" value { scalar_value { string_value: "Other" } } }
            }
          }
          bindings { field_path: "country" type: DATA_TYPE_SELECT_ONE }
          bindings { field_path: "region" type: DATA_TYPE_SELECT_ONE }
        }
        view {
          components {
            control {
              field_ref: "country"
              type: CONTROL_TYPE_SELECT_ONE
              label { text: "Country" }
              choices { value: "kenya" label { text: "Kenya" } }
              choices { value: "uganda" label { text: "Uganda" } }
            }
          }
          components {
            control {
              field_ref: "region"
              type: CONTROL_TYPE_SELECT_ONE
              label { text: "Region" }
              itemset {
                instance_id: "region"
                nodeset_filter: "(string-length(parent_value) = 0 or selected(/data/country, parent_value))"
                value_ref: "name"
                label_ref: "label"
              }
            }
          }
        }
        """
          .trimIndent()
      )
    val components =
      base.view!!.components.map { comp ->
        val ctrl = comp.control
        if (ctrl?.field_ref == "region") {
          comp.copy(control = ctrl.copy(parent_question_key = "country"))
        } else {
          comp
        }
      }
    return FormRunnerViewModel(
      formDef = base.copy(view = base.view!!.copy(components = components))
    )
  }
}
