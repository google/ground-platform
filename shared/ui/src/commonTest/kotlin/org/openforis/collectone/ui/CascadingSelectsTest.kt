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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.core.forms.model.ResolvedChoiceOption
import org.openforis.collectone.core.forms.model.ResolvedLabel
import org.openforis.collectone.core.forms.serialization.TextProtoSerializer
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.ui.choice.CascadingSelects

class CascadingSelectsTest {

  /**
   * Country (select one) → regions (select multiple) → district (select one), with parent values
   * patched onto the choices the way the form editor stores them.
   */
  private fun cascadeForm(
    parentKeys: Map<String, String> = mapOf("regions" to "country", "district" to "regions")
  ): FormDef {
    val formTextProto =
      """
      form_id: "cascade"
      title: "Cascade"
      model {
        primary_instance {
          record_schema {
            name: "data"
            title: "Cascade"
            fields { name: "country" type: DATA_TYPE_SELECT_ONE }
            fields { name: "regions" type: DATA_TYPE_SELECT_MULTIPLE }
            fields { name: "district" type: DATA_TYPE_SELECT_ONE }
          }
        }
        bindings { field_path: "country" type: DATA_TYPE_SELECT_ONE }
        bindings { field_path: "regions" type: DATA_TYPE_SELECT_MULTIPLE }
        bindings { field_path: "district" type: DATA_TYPE_SELECT_ONE }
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
            field_ref: "regions"
            type: CONTROL_TYPE_SELECT_MULTIPLE
            label { text: "Regions" }
            choices { value: "nairobi" label { text: "Nairobi" } }
            choices { value: "coast" label { text: "Coast" } }
            choices { value: "central" label { text: "Central" } }
            choices { value: "anywhere" label { text: "Anywhere" } }
          }
        }
        components {
          control {
            field_ref: "district"
            type: CONTROL_TYPE_SELECT_ONE
            label { text: "District" }
            choices { value: "westlands" label { text: "Westlands" } }
            choices { value: "kilifi" label { text: "Kilifi" } }
          }
        }
      }
      """
        .trimIndent()
    val parentValues =
      mapOf(
        "nairobi" to "kenya",
        "coast" to "kenya",
        "central" to "uganda",
        "westlands" to "nairobi",
        "kilifi" to "coast",
      )
    val base = TextProtoSerializer.deserializeFormDef(formTextProto)
    val components =
      base.view!!.components.map { component ->
        val control = component.control ?: return@map component
        val parentKey = parentKeys[control.field_ref] ?: return@map component
        component.copy(
          control =
            control.copy(
              parent_question_key = parentKey,
              choices =
                control.choices.map { choice ->
                  parentValues[choice.value_]?.let { choice.copy(parent_value = it) } ?: choice
                },
            )
        )
      }
    return base.copy(view = base.view!!.copy(components = components))
  }

  private fun FormRunnerViewModel.values(path: String): List<String> =
    CascadingSelects.selectedValues(formState.findFieldState(path))

  @Test
  fun selectedValues_splitsSpaceSeparatedSelectAnswers() {
    val controller = FormRunnerViewModel(formDef = cascadeForm(parentKeys = emptyMap()))

    controller.updateString("/data/regions", " nairobi  coast ")

    assertEquals(listOf("nairobi", "coast"), controller.values("/data/regions"))
  }

  @Test
  fun selectedValues_isEmptyForUnansweredOrMissingFields() {
    val controller = FormRunnerViewModel(formDef = cascadeForm())

    assertEquals(emptyList(), controller.values("/data/regions"))
    assertEquals(emptyList(), CascadingSelects.selectedValues(null))
  }

  @Test
  fun multiSelectChild_keepsOnlyChoicesTheNewParentAllows() {
    val controller = FormRunnerViewModel(formDef = cascadeForm())
    controller.updateString("/data/country", "kenya")
    controller.updateMultiSelect("/data/regions", listOf("nairobi", "central", "anywhere"))

    controller.updateString("/data/country", "uganda")

    // "nairobi" belongs to Kenya; "anywhere" has no parent value, so it always stays.
    assertEquals(listOf("central", "anywhere"), controller.values("/data/regions"))
  }

  @Test
  fun multiSelectChild_isClearedWhenNoChoiceSurvives() {
    val controller = FormRunnerViewModel(formDef = cascadeForm())
    controller.updateString("/data/country", "kenya")
    controller.updateMultiSelect("/data/regions", listOf("nairobi", "coast"))

    controller.updateString("/data/country", "uganda")

    assertEquals(emptyList(), controller.values("/data/regions"))
  }

  @Test
  fun pruning_cascadesToGrandchildren() {
    val controller = FormRunnerViewModel(formDef = cascadeForm())
    controller.updateString("/data/country", "kenya")
    controller.updateMultiSelect("/data/regions", listOf("nairobi"))
    controller.updateString("/data/district", "westlands")

    // Uganda drops Nairobi, so Westlands (a Nairobi district) must go too.
    controller.updateString("/data/country", "uganda")

    assertEquals(emptyList(), controller.values("/data/regions"))
    assertEquals(emptyList(), controller.values("/data/district"))
  }

  @Test
  fun pruning_leavesAnswersThatAreNotInTheChildsOptions() {
    val controller = FormRunnerViewModel(formDef = cascadeForm())
    controller.updateString("/data/country", "kenya")
    // A value with no matching option (for example from an older form version) is kept.
    controller.updateString("/data/district", "legacy_code")

    controller.updateMultiSelect("/data/regions", listOf("coast"))

    assertEquals(listOf("legacy_code"), controller.values("/data/district"))
  }

  @Test
  fun pruning_stopsOnCyclicParentKeys() {
    // Misconfigured: country and regions name each other as parents.
    val controller =
      FormRunnerViewModel(
        formDef = cascadeForm(parentKeys = mapOf("regions" to "country", "country" to "regions"))
      )
    controller.updateString("/data/country", "kenya")
    controller.updateMultiSelect("/data/regions", listOf("nairobi"))

    // Uganda drops Nairobi; the emptied regions then clear country, whose pruning is not
    // re-entered.
    controller.updateString("/data/country", "uganda")

    assertEquals(emptyList(), controller.values("/data/regions"))
    assertEquals(emptyList(), controller.values("/data/country"))
  }

  @Test
  fun parentQuestionInfo_reportsMultiSelectParentSelections() {
    val controller = FormRunnerViewModel(formDef = cascadeForm())
    val district =
      controller.steps.filterIsInstance<FormWizardStep.QuestionStep>().first {
        it.control.canonicalPath == "/data/district"
      }
    controller.updateString("/data/country", "kenya")
    controller.updateMultiSelect("/data/regions", listOf("nairobi", "coast"))

    val info = controller.parentQuestionInfoFor(district.control)

    assertEquals("/data/regions", info?.path)
    assertEquals("Regions", info?.label)
    assertEquals(listOf("nairobi", "coast"), info?.selectedValues)
    assertTrue(info?.isAnswered == true)
  }

  @Test
  fun parentQuestionInfo_isNullForQuestionsWithoutAParent() {
    val controller = FormRunnerViewModel(formDef = cascadeForm())
    val country =
      controller.steps.filterIsInstance<FormWizardStep.QuestionStep>().first {
        it.control.canonicalPath == "/data/country"
      }

    assertNull(controller.parentQuestionInfoFor(country.control))
  }

  @Test
  fun allowedOptions_keepsUnfilteredChoicesAndChoicesOfTheSelectedParents() {
    val options =
      listOf(option("nairobi", "kenya"), option("kampala", "uganda"), option("anywhere", ""))

    assertEquals(
      listOf("nairobi", "anywhere"),
      CascadingSelects.allowedOptions(options, listOf("kenya")).map { it.value },
    )
    assertEquals(
      listOf("nairobi", "kampala", "anywhere"),
      CascadingSelects.allowedOptions(options, listOf("kenya", "uganda")).map { it.value },
    )
  }

  @Test
  fun allowedOptions_listsEveryOptionWhenTheQuestionHasNoParent() {
    val options = listOf(option("nairobi", "kenya"), option("kampala", "uganda"))

    assertEquals(options, CascadingSelects.allowedOptions(options, null))
  }

  /**
   * XLSForm `choice_filter` cascade: the engine filters the city itemset by the country answer, and
   * the city question has no parent key.
   */
  private fun choiceFilterForm(cityAppearance: String = ""): FormDef =
    TextProtoSerializer.deserializeFormDef(
      CHOICE_FILTER_FORM.replace("CITY_APPEARANCE", cityAppearance)
    )

  @Test
  fun choiceFilterChild_isClearedWhenTheParentFiltersItsAnswerOut() {
    val controller = FormRunnerViewModel(formDef = choiceFilterForm())
    controller.updateString("/data/country", "kenya")
    controller.updateString("/data/city", "nairobi")
    controller.updateString("/data/street", "moi_avenue")

    controller.updateString("/data/country", "uganda")

    // Nairobi isn't a Ugandan city, and Moi Avenue (a Nairobi street) goes with it.
    assertEquals(emptyList(), controller.values("/data/city"))
    assertEquals(emptyList(), controller.values("/data/street"))
  }

  @Test
  fun choiceFilterChild_keepsAnAnswerTheNewParentStillAllows() {
    val controller = FormRunnerViewModel(formDef = choiceFilterForm())
    controller.updateString("/data/country", "kenya")
    controller.updateString("/data/city", "border")

    controller.updateString("/data/country", "uganda")

    assertEquals(listOf("border"), controller.values("/data/city"))
  }

  @Test
  fun choiceFilterChild_thatAllowsAddingChoices_isNotPruned() {
    val controller = FormRunnerViewModel(formDef = choiceFilterForm(cityAppearance = "add-entity"))
    controller.updateString("/data/country", "kenya")
    controller.updateString("/data/city", "nairobi")

    controller.updateString("/data/country", "uganda")

    assertEquals(listOf("nairobi"), controller.values("/data/city"))
  }

  /**
   * Form Designer published cascade: `ControlDef.parent_question_key` AND an `itemset` filtered by
   * `string-length(parent_value) = 0 or selected(<parent>, parent_value)`, across three levels
   * (`country` -> multi-select `regions` -> `district`).
   */
  @Test
  fun itemsetBackedEditorChild_prunesFilteredOutChoicesAndKeepsUnfilteredOnes() {
    val base = TextProtoSerializer.deserializeFormDef(itemsetBackedEditorChildForm)
    val parentKeys = mapOf("regions" to "country", "district" to "regions")
    val components =
      base.view!!.components.map { component ->
        val control = component.control ?: return@map component
        val parentKey = parentKeys[control.field_ref] ?: return@map component
        component.copy(control = control.copy(parent_question_key = parentKey))
      }
    val controller =
      FormRunnerViewModel(formDef = base.copy(view = base.view!!.copy(components = components)))

    controller.updateString("/data/country", "kenya")
    controller.updateMultiSelect("/data/regions", listOf("nairobi", "other"))
    controller.updateString("/data/district", "westlands")

    // Switching to Uganda removes "nairobi" from the itemset options, pruning it and cascading to
    // clear "westlands", while keeping the unfiltered "other" choice.
    controller.updateString("/data/country", "uganda")

    assertEquals(listOf("other"), controller.values("/data/regions"))
    assertEquals(emptyList(), controller.values("/data/district"))
  }

  private fun option(value: String, parentValue: String) =
    ResolvedChoiceOption(
      value = value,
      label = ResolvedLabel(text = value),
      properties = emptyMap(),
      parentValue = parentValue,
    )
}

private val itemsetBackedEditorChildForm =
  """
  form_id: "published_cascade"
  title: "Published Cascade"
  model {
    primary_instance {
      record_schema {
        name: "data"
        title: "Published Cascade"
        fields { name: "country" type: DATA_TYPE_SELECT_ONE }
        fields { name: "regions" type: DATA_TYPE_SELECT_MULTIPLE }
        fields { name: "district" type: DATA_TYPE_SELECT_ONE }
      }
    }
    secondary_instances {
      id: "regions"
      rows {
        fields { key: "name" value { scalar_value { string_value: "nairobi" } } }
        fields { key: "label" value { scalar_value { string_value: "Nairobi" } } }
        fields { key: "parent_value" value { scalar_value { string_value: "kenya" } } }
      }
      rows {
        fields { key: "name" value { scalar_value { string_value: "central" } } }
        fields { key: "label" value { scalar_value { string_value: "Central" } } }
        fields { key: "parent_value" value { scalar_value { string_value: "uganda" } } }
      }
      rows {
        fields { key: "name" value { scalar_value { string_value: "other" } } }
        fields { key: "label" value { scalar_value { string_value: "Other" } } }
      }
    }
    secondary_instances {
      id: "district"
      rows {
        fields { key: "name" value { scalar_value { string_value: "westlands" } } }
        fields { key: "label" value { scalar_value { string_value: "Westlands" } } }
        fields { key: "parent_value" value { scalar_value { string_value: "nairobi" } } }
      }
      rows {
        fields { key: "name" value { scalar_value { string_value: "wakiso" } } }
        fields { key: "label" value { scalar_value { string_value: "Wakiso" } } }
        fields { key: "parent_value" value { scalar_value { string_value: "central" } } }
      }
    }
    bindings { field_path: "country" type: DATA_TYPE_SELECT_ONE }
    bindings { field_path: "regions" type: DATA_TYPE_SELECT_MULTIPLE }
    bindings { field_path: "district" type: DATA_TYPE_SELECT_ONE }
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
        field_ref: "regions"
        type: CONTROL_TYPE_SELECT_MULTIPLE
        label { text: "Regions" }
        itemset {
          instance_id: "regions"
          nodeset_filter: "(string-length(parent_value) = 0 or selected(/data/country, parent_value))"
          value_ref: "name"
          label_ref: "label"
        }
      }
    }
    components {
      control {
        field_ref: "district"
        type: CONTROL_TYPE_SELECT_ONE
        label { text: "District" }
        itemset {
          instance_id: "district"
          nodeset_filter: "(string-length(parent_value) = 0 or selected(/data/regions, parent_value))"
          value_ref: "name"
          label_ref: "label"
        }
      }
    }
  }
  """
    .trimIndent()

/** The choice filter form; `CITY_APPEARANCE` stands for the `city` question's appearance. */
private const val CHOICE_FILTER_FORM =
  """
    form_id: "choice_filter"
    title: "Choice filter"
    model {
      primary_instance {
        record_schema {
          name: "data"
          title: "Choice filter"
          fields { name: "country" type: DATA_TYPE_SELECT_ONE }
          fields { name: "city" type: DATA_TYPE_SELECT_ONE }
          fields { name: "street" type: DATA_TYPE_SELECT_ONE }
        }
      }
      secondary_instances {
        id: "cities"
        rows {
          fields { key: "name" value { scalar_value { string_value: "nairobi" } } }
          fields { key: "label" value { scalar_value { string_value: "Nairobi" } } }
          fields { key: "country" value { scalar_value { string_value: "kenya" } } }
        }
        rows {
          fields { key: "name" value { scalar_value { string_value: "mombasa" } } }
          fields { key: "label" value { scalar_value { string_value: "Mombasa" } } }
          fields { key: "country" value { scalar_value { string_value: "kenya" } } }
        }
        rows {
          fields { key: "name" value { scalar_value { string_value: "kampala" } } }
          fields { key: "label" value { scalar_value { string_value: "Kampala" } } }
          fields { key: "country" value { scalar_value { string_value: "uganda" } } }
        }
        rows {
          fields { key: "name" value { scalar_value { string_value: "border" } } }
          fields { key: "label" value { scalar_value { string_value: "Border post" } } }
          fields { key: "country" value { scalar_value { string_value: "any" } } }
        }
      }
      secondary_instances {
        id: "streets"
        rows {
          fields { key: "name" value { scalar_value { string_value: "moi_avenue" } } }
          fields { key: "label" value { scalar_value { string_value: "Moi Avenue" } } }
          fields { key: "city" value { scalar_value { string_value: "nairobi" } } }
        }
        rows {
          fields { key: "name" value { scalar_value { string_value: "kampala_road" } } }
          fields { key: "label" value { scalar_value { string_value: "Kampala Road" } } }
          fields { key: "city" value { scalar_value { string_value: "kampala" } } }
        }
      }
      bindings { field_path: "country" type: DATA_TYPE_SELECT_ONE }
      bindings { field_path: "city" type: DATA_TYPE_SELECT_ONE }
      bindings { field_path: "street" type: DATA_TYPE_SELECT_ONE }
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
          field_ref: "city"
          type: CONTROL_TYPE_SELECT_ONE
          label { text: "City" }
          appearance: "CITY_APPEARANCE"
          itemset {
            instance_id: "cities"
            nodeset_filter: "country = /data/country or country = 'any'"
            value_ref: "name"
            label_ref: "label"
          }
        }
      }
      components {
        control {
          field_ref: "street"
          type: CONTROL_TYPE_SELECT_ONE
          label { text: "Street" }
          itemset {
            instance_id: "streets"
            nodeset_filter: "city = /data/city"
            value_ref: "name"
            label_ref: "label"
          }
        }
      }
    }
  """
