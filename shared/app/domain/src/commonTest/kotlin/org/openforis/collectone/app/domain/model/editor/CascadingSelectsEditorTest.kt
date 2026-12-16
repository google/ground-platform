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
package org.openforis.collectone.app.domain.model.editor

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.openforis.collectone.app.data.seed.SurveyEditorSamples
import org.openforis.collectone.app.domain.exporter.publishedForm
import org.openforis.collectone.app.domain.exporter.xforms.EditorXFormsGenerator
import org.openforis.collectone.app.domain.importer.FormImport
import org.openforis.collectone.app.domain.importer.importFormTextProto
import org.openforis.collectone.app.domain.model.messageKey
import org.openforis.collectone.app.domain.validation.FormEditorValidator
import org.openforis.collectone.core.forms.engine.FormSession
import org.openforis.collectone.core.forms.model.FormState
import org.openforis.collectone.core.forms.model.allControls
import org.openforis.collectone.proto.forms.ControlDef

/**
 * Cascading selects in the Form editor: authoring helpers, validation, the XForms the editor
 * publishes (and how the form engine filters it), and the round trip back into the editor.
 */
class CascadingSelectsEditorTest {
  private val country =
    EditorQuestion(
      key = "q1",
      name = "country",
      label = "Country",
      type = EditorQuestionType.SELECT_ONE,
      choices = listOf(EditorChoice("kenya", "Kenya"), EditorChoice("uganda", "Uganda")),
    )

  private val region =
    EditorQuestion(
      key = "q2",
      name = "region",
      label = "Region",
      type = EditorQuestionType.SELECT_ONE,
      parentQuestionKey = "q1",
      choices =
        listOf(
          EditorChoice("nairobi", "Nairobi", parentValue = "kenya"),
          EditorChoice("coast", "Coast", parentValue = "kenya"),
          EditorChoice("central", "Central", parentValue = "uganda"),
          EditorChoice("other", "Other"),
        ),
    )

  private fun form(vararg questions: EditorQuestion) =
    EditorForm(formId = "cascade", title = "Cascade", questions = questions.toList())

  private fun issues(form: EditorForm) =
    FormEditorValidator.validate(form).filter { it.questionKey == region.key }

  private fun session(form: EditorForm) = FormSession(EditorXFormsGenerator.compile(form).proto)

  private fun FormState.optionValues(path: String): List<String> =
    assertNotNull(controls.firstOrNull { it.canonicalPath == path }, path).options.map {
      it.value
    }

  private fun compiledControl(form: EditorForm, name: String): ControlDef =
    EditorXFormsGenerator.compile(form).proto.allControls().first {
      it.field_ref.substringAfterLast('/') == name
    }

  // Authoring helpers

  @Test
  fun eligibleCascadeParents_areTheEarlierChoiceQuestions() {
    val notes =
      EditorQuestion(key = "q0", name = "notes", label = "Notes", type = EditorQuestionType.TEXT)
    val district = region.copy(key = "q3", name = "district", parentQuestionKey = "q2")

    val parents = form(notes, country, region, district).eligibleCascadeParents("q3")

    assertEquals(listOf("q1", "q2"), parents.map { it.key })
    assertEquals(emptyList(), form(country, region).eligibleCascadeParents("q1"))
  }

  @Test
  fun cascadeParentOf_resolvesKeysAndImportedNamesButNotNonChoiceQuestions() {
    val byName = region.copy(parentQuestionKey = "country")
    val notes =
      EditorQuestion(key = "q9", name = "notes", label = "Notes", type = EditorQuestionType.TEXT)

    assertEquals(country, form(country, region).cascadeParentOf(region))
    assertEquals(country, form(country, byName).cascadeParentOf(byName))
    assertEquals(null, form(notes, region).cascadeParentOf(region.copy(parentQuestionKey = "q9")))
    assertEquals(null, form(region).cascadeParentOf(region))
  }

  @Test
  fun cascadeChildrenOf_listsTheQuestionsFilteredByTheParent() {
    val unrelated = country.copy(key = "q3", name = "language")

    assertEquals(
      listOf("q2"),
      form(country, region, unrelated).cascadeChildrenOf("q1").map { it.key },
    )
    assertEquals(emptyList(), form(country, region).cascadeChildrenOf("q2"))
  }

  // Validation

  @Test
  fun validCascade_hasNoIssues() {
    assertEquals(emptyList(), issues(form(country, region)))
  }

  @Test
  fun cascadeOnADeletedParent_isAnError() {
    val messages = issues(form(region)).map { it.message.messageKey to it.isWarning }

    assertEquals(listOf(EditorIssueMessage.CASCADE_PARENT_DELETED to false), messages)
  }

  @Test
  fun cascadeOnALaterParent_isAnError() {
    val messages = issues(form(region, country)).map { it.message.messageKey }

    assertEquals(listOf(EditorIssueMessage.CASCADE_PARENT_LATER), messages)
  }

  @Test
  fun cascadeOnANonChoiceParent_isAnError() {
    val messages =
      issues(form(country.copy(type = EditorQuestionType.TEXT, choices = emptyList()), region))
        .map { it.message.messageKey }

    assertEquals(listOf(EditorIssueMessage.CASCADE_PARENT_NOT_CHOICE), messages)
  }

  @Test
  fun choicesTiedToUnknownParentValues_areAWarning() {
    val stale =
      region.copy(
        choices = region.choices + EditorChoice("dodoma", "Dodoma", parentValue = "tanzania")
      )

    val issue = issues(form(country, stale)).single()

    assertEquals(EditorIssueMessage.CASCADE_CHOICE_PARENT_VALUE_UNKNOWN, issue.message.messageKey)
    assertTrue(issue.isWarning)
  }

  // Published XForms and the form engine

  @Test
  fun publishedChild_filtersItsItemsetOnTheParentSelections() {
    val control = compiledControl(form(country, region), "region")

    assertEquals("country", control.parent_question_key)
    assertEquals(
      "(string-length(parent_value) = 0 or selected(/data/country, parent_value))",
      control.itemset?.nodeset_filter,
    )
  }

  @Test
  fun publishedChild_listsTheChoicesOfTheSelectedParent() {
    val session = session(form(country, region))

    session.updateString("/data/country", "uganda")

    assertEquals(listOf("central", "other"), session.state.optionValues("/data/region"))
  }

  @Test
  fun publishedChildOfAMultiSelectParent_listsTheChoicesOfEverySelectedParent() {
    val countries = country.copy(type = EditorQuestionType.SELECT_MULTIPLE)
    val session = session(form(countries, region))

    session.updateMultiSelect("/data/country", listOf("kenya", "uganda"))

    assertEquals(
      listOf("nairobi", "coast", "central", "other"),
      session.state.optionValues("/data/region"),
    )
  }

  @Test
  fun publishedChildWithABrokenParent_isNotFiltered() {
    val control = compiledControl(form(region), "region")

    assertEquals("", control.parent_question_key)
    assertEquals("", control.itemset?.nodeset_filter.orEmpty())
  }

  // Round trip

  private fun roundTrip(form: EditorForm): EditorForm {
    val entry = SurveyEditorForm("f1", form)
    val published = SurveyEditorSamples.draft().copy(forms = listOf(entry)).publishedForm(entry)
    return assertNotNull(FormImport.fromFormDefinition(published, form.formId)).form
  }

  @Test
  fun cascade_survivesPublishAndImport() {
    val actual = roundTrip(form(country, region))

    val byName = actual.questions.associateBy { it.name }
    val importedRegion = byName.getValue("region")
    assertEquals(byName.getValue("country").key, importedRegion.parentQuestionKey)
    assertEquals(
      region.choices.map { it.value to it.parentValue },
      importedRegion.choices.map { it.value to it.parentValue },
    )
    assertEquals(emptyList(), FormEditorValidator.validate(actual).filter { !it.isWarning })
  }

  @Test
  fun cascadeOnAMultiSelectParent_survivesPublishAndImport() {
    val countries = country.copy(type = EditorQuestionType.SELECT_MULTIPLE)

    val actual = roundTrip(form(countries, region))

    val byName = actual.questions.associateBy { it.name }
    assertEquals(EditorQuestionType.SELECT_MULTIPLE, byName.getValue("country").type)
    assertEquals(byName.getValue("country").key, byName.getValue("region").parentQuestionKey)
  }

  /**
   * A form written outside the editor, with the given `choice_filter` predicate on `city`;
   * [countrySelect] is `SELECT_ONE` or `SELECT_MULTIPLE`.
   */
  private fun externalForm(cityFilter: String, countrySelect: String = "SELECT_ONE") =
    """
    form_id: "external"
    title: "External"
    model {
      primary_instance {
        record_schema {
          name: "data"
          title: "External"
          fields { name: "country" type: DATA_TYPE_$countrySelect }
          fields { name: "city" type: DATA_TYPE_SELECT_ONE }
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
          fields { key: "name" value { scalar_value { string_value: "kampala" } } }
          fields { key: "label" value { scalar_value { string_value: "Kampala" } } }
          fields { key: "country" value { scalar_value { string_value: "uganda" } } }
        }
      }
      bindings { field_path: "country" type: DATA_TYPE_$countrySelect }
      bindings { field_path: "city" type: DATA_TYPE_SELECT_ONE }
    }
    view {
      components {
        control {
          field_ref: "country"
          type: CONTROL_$countrySelect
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
          itemset {
            instance_id: "cities"
            nodeset_filter: "$cityFilter"
            value_ref: "name"
            label_ref: "label"
          }
        }
      }
    }
    """
      .trimIndent()

  private fun importedCity(formTextProto: String): Pair<EditorQuestion, EditorQuestion> {
    val imported = assertNotNull(importFormTextProto(formTextProto, "external")).form
    val byName = imported.questions.associateBy { it.name }
    return byName.getValue("country") to byName.getValue("city")
  }

  @Test
  fun xlsFormEqualsChoiceFilter_importsAsACascade() {
    val (countryQ, city) = importedCity(externalForm("country = /data/country"))

    assertEquals(countryQ.key, city.parentQuestionKey)
    assertEquals(
      listOf("nairobi" to "kenya", "kampala" to "uganda"),
      city.choices.map { it.value to it.parentValue },
    )
  }

  @Test
  fun xlsFormSelectedChoiceFilter_importsAsACascade() {
    val (countryQ, city) =
      importedCity(
        externalForm("selected(/data/country, country)", countrySelect = "SELECT_MULTIPLE")
      )

    assertEquals(countryQ.key, city.parentQuestionKey)
    assertEquals(listOf("kenya", "uganda"), city.choices.map { it.parentValue })
  }

  @Test
  fun legacyEditorChoiceFilter_stillImportsAsACascade() {
    val (countryQ, city) =
      importedCity(externalForm("parent_value = /data/country or parent_value = ''"))

    assertEquals(countryQ.key, city.parentQuestionKey)
  }

  @Test
  fun choiceFilterAgainstALiteral_isNotACascade() {
    val (_, city) = importedCity(externalForm("country = 'kenya'"))

    assertEquals("", city.parentQuestionKey)
  }

  @Test
  fun datasetBackedCascade_filtersByMatchingParentColumnAndRoundTrips() {
    val villages =
      EditorDataset(
        id = "villages",
        displayName = "Villages",
        isMapLayer = false,
        keyProperty = "code",
        labelProperty = "name",
        properties =
          listOf(
            EditorDatasetProperty("code", "Code", EditorPropertyKind.TEXT),
            EditorDatasetProperty("name", "Name", EditorPropertyKind.TEXT),
            EditorDatasetProperty("country", "Country", EditorPropertyKind.TEXT),
          ),
        rows =
          listOf(
            EditorDatasetRow(
              name = "karen",
              label = "Karen",
              values = mapOf("code" to "karen", "name" to "Karen", "country" to "kenya"),
            ),
            EditorDatasetRow(
              name = "entebbe",
              label = "Entebbe",
              values = mapOf("code" to "entebbe", "name" to "Entebbe", "country" to "uganda"),
            ),
            EditorDatasetRow(
              name = "border",
              label = "Border Market",
              values = mapOf("code" to "border", "name" to "Border Market"),
            ),
          ),
      )
    val village =
      EditorQuestion(
        key = "q2",
        name = "village",
        label = "Village",
        type = EditorQuestionType.SELECT_ONE,
        choiceSource = ChoiceSource.DATA_TABLE,
        choiceDatasetId = "villages",
        parentQuestionKey = "q1",
      )
    val cascadeForm = form(country, village)
    assertEquals(emptyList(), FormEditorValidator.validate(cascadeForm, listOf(villages)))

    val compiled =
      EditorXFormsGenerator.compile(cascadeForm, inlineRows = true, datasets = listOf(villages))
        .proto
    val villageControl = compiled.allControls().first { it.field_ref == "village" }
    assertEquals("country", villageControl.parent_question_key)
    assertEquals(
      "(string-length(country) = 0 or selected(/data/country, country))",
      villageControl.itemset?.nodeset_filter,
    )

    val session = FormSession(compiled)
    session.updateString("/data/country", "kenya")
    assertEquals(listOf("karen", "border"), session.state.optionValues("/data/village"))
    session.updateString("/data/country", "uganda")
    assertEquals(listOf("entebbe", "border"), session.state.optionValues("/data/village"))

    val reimported = assertNotNull(FormImport.fromFormDef(compiled, cascadeForm.formId)).form
    val byName = reimported.questions.associateBy { it.name }
    assertEquals("villages", byName.getValue("village").choiceDatasetId)
    assertEquals(byName.getValue("country").key, byName.getValue("village").parentQuestionKey)
  }
}
