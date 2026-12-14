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
package org.openforis.collectone.app.domain.importer

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.app.data.seed.FormEditorSamples
import org.openforis.collectone.app.data.seed.SampleSurveysData
import org.openforis.collectone.app.data.seed.SurveyEditorSamples
import org.openforis.collectone.app.domain.exporter.publishedForm
import org.openforis.collectone.app.domain.exporter.toEditorDataset
import org.openforis.collectone.app.domain.exporter.xforms.EditorXFormsGenerator
import org.openforis.collectone.app.domain.model.editor.ChoiceSource
import org.openforis.collectone.app.domain.model.editor.DateRule
import org.openforis.collectone.app.domain.model.editor.EditorChoiceImage
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.RelevanceOperator
import org.openforis.collectone.app.domain.model.editor.SurveyEditorForm
import org.openforis.collectone.app.domain.model.editor.TextPattern
import org.openforis.collectone.app.domain.validation.FormEditorValidator
import org.openforis.collectone.core.forms.media.ChoiceImages
import org.openforis.collectone.ui.WorkbenchExampleForm

/** `EditorForm` → published form definition → [FormImport] → the same Form. */
class FormImportRoundTripTest {
  private fun roundTrip(form: EditorForm): EditorForm {
    val draft = SurveyEditorSamples.draft()
    val entry = SurveyEditorForm("f1", form)
    val published = draft.copy(forms = listOf(entry)).publishedForm(entry)
    return assertNotNull(FormImport.fromFormDefinition(published, form.formId)).form
  }

  /** [form] compiled on its own (without a survey's datasets) and imported back. */
  private fun compileAndImport(form: EditorForm): EditorForm =
    assertNotNull(FormImport.fromFormDefinition(EditorXFormsGenerator.compile(form), form.formId))
      .form

  private fun assertSameQuestions(expected: EditorForm, actual: EditorForm) {
    assertEquals(expected.formId, actual.formId)
    assertEquals(expected.title, actual.title)
    assertEquals(expected.questions.map { it.name }, actual.questions.map { it.name })
    assertEquals(expected.questions.map { it.label }, actual.questions.map { it.label })
    assertEquals(expected.questions.map { it.type }, actual.questions.map { it.type })
    assertEquals(expected.questions.map { it.required }, actual.questions.map { it.required })
    assertEquals(
      expected.questions.map { it.choiceDatasetId },
      actual.questions.map { it.choiceDatasetId },
    )
    assertEquals(
      expected.questions.map { it.allowAddEntity },
      actual.questions.map { it.allowAddEntity },
    )
    assertEquals(
      expected.questions.map { q -> q.choices.map { it.value to it.label } },
      actual.questions.map { q -> q.choices.map { it.value to it.label } },
    )
    assertEquals(
      expected.questions.map { q -> q.choices.map { it.colorHex } },
      actual.questions.map { q -> q.choices.map { it.colorHex } },
    )
    assertEquals(
      expected.questions.map { q -> q.choices.map { it.image } },
      actual.questions.map { q -> q.choices.map { it.image } },
    )
  }

  @Test
  fun shadeTreeVisit_survivesTheRoundTrip() {
    val expected = FormEditorSamples.shadeTreeVisit()
    val actual = roundTrip(expected)
    assertSameQuestions(expected, actual)
    // Relevance is re-linked by question name → key.
    val byName = actual.questions.associateBy { it.name }
    val count = byName.getValue("shade_tree_count")
    assertEquals(byName.getValue("has_shade_trees").key, count.relevance?.sourceQuestionKey)
    assertEquals(RelevanceOperator.EQUALS, count.relevance?.operator)
    assertEquals("yes", count.relevance?.value)
    val pestNotes = byName.getValue("pest_notes")
    assertEquals(byName.getValue("observed_issues").key, pestNotes.relevance?.sourceQuestionKey)
    assertEquals(RelevanceOperator.INCLUDES, pestNotes.relevance?.operator)
    assertEquals("pests", pestNotes.relevance?.value)
    assertNull(byName.getValue("visit_date").relevance)
    assertEquals("Stand near the center of the plot.", byName.getValue("farm_location").hint)
  }

  @Test
  fun parcelBoundaryCheck_survivesTheRoundTrip() {
    val expected = FormEditorSamples.parcelBoundaryCheck()
    assertSameQuestions(expected, roundTrip(expected))
  }

  @Test
  fun videoAndAudioUploads_importAsPhotoQuestionsWithANote() {
    // Forms saved before video and audio questions were removed still open in the editor.
    val formTextProto =
      """
      form_id: "old_media"
      title: "Old media"
      model {
        primary_instance {
          record_schema {
            name: "data"
            title: "Old media"
            fields { name: "clip" type: TYPE_BINARY }
            fields { name: "note" type: TYPE_BINARY }
            fields { name: "leaf" type: TYPE_BINARY }
          }
        }
        bindings { field_path: "clip" type: TYPE_BINARY }
        bindings { field_path: "note" type: TYPE_BINARY }
        bindings { field_path: "leaf" type: TYPE_BINARY }
      }
      view {
        components {
          control {
            field_ref: "clip"
            type: CONTROL_UPLOAD
            label { text: "Clip" }
            media_type: "video/*"
          }
        }
        components {
          control {
            field_ref: "note"
            type: CONTROL_UPLOAD
            label { text: "Voice note" }
            media_type: "audio/*"
          }
        }
        components {
          control {
            field_ref: "leaf"
            type: CONTROL_UPLOAD
            label { text: "Leaf" }
            media_type: "image/*"
          }
        }
      }
      """
        .trimIndent()

    val imported = assertNotNull(importFormTextProto(formTextProto, "old_media"))

    assertEquals(listOf("clip", "note", "leaf"), imported.form.questions.map { it.name })
    assertTrue(imported.form.questions.all { it.type == EditorQuestionType.PHOTO })
    assertEquals(
      listOf(
        "\"Clip\" uploads \"video/*\", which isn't supported; imported as Photo.",
        "\"Voice note\" uploads \"audio/*\", which isn't supported; imported as Photo.",
      ),
      imported.notes,
    )
  }

  @Test
  fun derivedSampleForms_areStableAcrossPublishAndImport() {
    for (survey in SampleSurveysData.defaultSampleSurveys()) {
      for (form in SampleSurveysData.formsForSurvey(survey.id)) {
        val def = SampleSurveysData.builtInFallbackFormForForm(form)
        val imported =
          assertNotNull(FormImport.fromFormDefinition(def, form.id, form.title), form.id).form
        assertSameQuestions(imported, roundTrip(imported))
      }
    }
  }

  @Test
  fun datasetBackedSelectOneAndSelectMultiple_importWithChoiceDatasetIdAndRoundTrip() {
    val draft = SurveyEditorSamples.draft()
    val base = FormEditorSamples.shadeTreeVisit()
    val withDatasetChoices =
      base.copy(
        questions =
          base.questions.map { q ->
            when (q.name) {
              "has_shade_trees" ->
                q.copy(choiceDatasetId = "farmers", allowAddEntity = true, choices = emptyList())
              "observed_issues" -> q.copy(choiceDatasetId = "tree_species", choices = emptyList())
              else -> q
            }
          }
      )
    val entry = SurveyEditorForm("f1", withDatasetChoices)
    val catalog = draft.datasets.map { it.toEditorDataset(entry.key) }
    val published = draft.copy(forms = listOf(entry)).publishedForm(entry)
    val imported =
      assertNotNull(FormImport.fromFormDefinition(published, withDatasetChoices.formId)).form
    val byName = imported.questions.associateBy { it.name }
    assertEquals("farmers", byName.getValue("has_shade_trees").choiceDatasetId)
    assertEquals(true, byName.getValue("has_shade_trees").allowAddEntity)
    assertEquals(
      ChoiceSource.DATA_TABLE,
      byName.getValue("has_shade_trees").effectiveChoiceSource(catalog),
    )
    assertEquals("tree_species", byName.getValue("observed_issues").choiceDatasetId)
    assertEquals(false, byName.getValue("observed_issues").allowAddEntity)
    assertEquals(
      ChoiceSource.DATA_TABLE,
      byName.getValue("observed_issues").effectiveChoiceSource(catalog),
    )
  }

  @Test
  fun forestStructureDisplayLogic_importsRelativeSelectedOnSelectOneWithoutWarnings() {
    val imported = assertNotNull(importFormTextProto(forestStructureDisplayLogicForm))
    assertEquals(emptyList(), imported.notes)
    assertEquals(emptyList(), FormEditorValidator.validate(imported.form))
    val byName = imported.form.questions.associateBy { it.name }

    val expectedRules =
      listOf(
        Triple("OtherHabitatDescription", "Habitat", "OTR"),
        Triple("EvidenceOfLoggingDescription", "EvidenceOfLogging", "Y"),
        Triple("EvidenceOfFireDescription", "EvidenceOfFire", "Y"),
        Triple("EvidenceOfGrazingDescription", "EvidenceOfGrazing", "Y"),
      )
    for ((targetName, sourceName, expectedValue) in expectedRules) {
      val relevance = byName.getValue(targetName).relevance
      assertEquals(byName.getValue(sourceName).key, relevance?.sourceQuestionKey)
      assertEquals(RelevanceOperator.EQUALS, relevance?.operator)
      assertEquals(expectedValue, relevance?.value)
    }
  }

  private val forestStructureDisplayLogicForm: String =
    """
    form_id: "ForestStructure"
    title: "Forest Structure Form"
    model {
      primary_instance {
        record_schema {
          name: "Data"
          title: "Forest Structure Form"
          fields { name: "Habitat" type: TYPE_SELECT_ONE }
          fields { name: "OtherHabitatDescription" type: TYPE_STRING }
          fields { name: "EvidenceOfLogging" type: TYPE_SELECT_ONE }
          fields { name: "EvidenceOfLoggingDescription" type: TYPE_STRING }
          fields { name: "EvidenceOfFire" type: TYPE_SELECT_ONE }
          fields { name: "EvidenceOfFireDescription" type: TYPE_STRING }
          fields { name: "EvidenceOfGrazing" type: TYPE_SELECT_ONE }
          fields { name: "EvidenceOfGrazingDescription" type: TYPE_STRING }
        }
      }
      bindings { field_path: "Habitat" type: TYPE_SELECT_ONE required_expression: "false()" }
      bindings {
        field_path: "OtherHabitatDescription"
        type: TYPE_STRING
        relevant_expression: "selected(../Habitat, 'OTR')"
        required_expression: "false()"
      }
      bindings {
        field_path: "EvidenceOfLogging"
        type: TYPE_SELECT_ONE
        required_expression: "false()"
      }
      bindings {
        field_path: "EvidenceOfLoggingDescription"
        type: TYPE_STRING
        relevant_expression: "selected(../EvidenceOfLogging, 'Y')"
        required_expression: "false()"
      }
      bindings { field_path: "EvidenceOfFire" type: TYPE_SELECT_ONE required_expression: "false()" }
      bindings {
        field_path: "EvidenceOfFireDescription"
        type: TYPE_STRING
        relevant_expression: "selected(../EvidenceOfFire, 'Y')"
        required_expression: "false()"
      }
      bindings {
        field_path: "EvidenceOfGrazing"
        type: TYPE_SELECT_ONE
        required_expression: "false()"
      }
      bindings {
        field_path: "EvidenceOfGrazingDescription"
        type: TYPE_STRING
        relevant_expression: "selected(../EvidenceOfGrazing, 'Y')"
        required_expression: "false()"
      }
    }
    view {
      components {
        control {
          field_ref: "Habitat"
          type: CONTROL_SELECT_ONE
          label {}
          choices { value: "OTR" label {} }
        }
      }
      components { control { field_ref: "OtherHabitatDescription" type: CONTROL_INPUT label {} } }
      components {
        control {
          field_ref: "EvidenceOfLogging"
          type: CONTROL_SELECT_ONE
          label {}
          choices { value: "Y" label {} }
          choices { value: "N" label {} }
        }
      }
      components {
        control { field_ref: "EvidenceOfLoggingDescription" type: CONTROL_INPUT label {} }
      }
      components {
        control {
          field_ref: "EvidenceOfFire"
          type: CONTROL_SELECT_ONE
          label {}
          choices { value: "Y" label {} }
          choices { value: "N" label {} }
        }
      }
      components { control { field_ref: "EvidenceOfFireDescription" type: CONTROL_INPUT label {} } }
      components {
        control {
          field_ref: "EvidenceOfGrazing"
          type: CONTROL_SELECT_ONE
          label {}
          choices { value: "Y" label {} }
          choices { value: "N" label {} }
        }
      }
      components {
        control { field_ref: "EvidenceOfGrazingDescription" type: CONTROL_INPUT label {} }
      }
    }
    """
      .trimIndent()

  @Test
  fun validationAndCustomRootRelevance_importCleanlyAndRoundTrip() {
    val formTextProto = validationAndCustomRootRelevanceForm

    val imported = assertNotNull(importFormTextProto(formTextProto))
    assertEquals(emptyList(), imported.notes)
    val byName = imported.form.questions.associateBy { it.name }

    val codeVal = assertNotNull(byName.getValue("SurveyorCode").validation)
    assertEquals("2", codeVal.min)
    assertEquals("8", codeVal.max)
    assertEquals(TextPattern.CUSTOM, codeVal.pattern)
    assertEquals("[A-Za-z]{2}[0-9]{2}", codeVal.customPattern)
    assertEquals("Invalid code", codeVal.message)

    val idRel = assertNotNull(byName.getValue("SurveyorID").relevance)
    assertEquals(byName.getValue("SurveyorCode").key, idRel.sourceQuestionKey)
    assertEquals(RelevanceOperator.EQUALS, idRel.operator)
    assertEquals("", idRel.value)

    val ageVal = assertNotNull(byName.getValue("HeadOfHouseholdAge").validation)
    assertEquals("0", ageVal.min)
    assertEquals("120", ageVal.max)
    assertEquals("Age must be between 0 and 120.", ageVal.message)

    val dateVal = assertNotNull(byName.getValue("ChildBirthdate").validation)
    assertEquals(DateRule.NOT_IN_FUTURE, dateVal.dateRule)
    assertEquals("No future dates", dateVal.message)

    val colorsVal = assertNotNull(byName.getValue("ChildColors").validation)
    assertEquals("2", colorsVal.min)
    assertEquals("2", colorsVal.max)
    assertEquals("Pick 2 colors", colorsVal.message)

    val emailVal = assertNotNull(byName.getValue("Email").validation)
    assertEquals(TextPattern.EMAIL, emailVal.pattern)
  }

  @Test
  fun exampleFormsAndCustomChoices_preserveColorsAndImagesAcrossRoundTrip() {
    var totalChoicesWithColor = 0
    var totalChoicesWithImage = 0
    for (example in WorkbenchExampleForm.entries) {
      val imported =
        assertNotNull(
            FormImport.fromFormDefinition(example.formDefinition, example.id, example.title),
            example.id,
          )
          .form
      val manualChoiceQuestions =
        imported.questions.filter { it.type.hasChoices && !it.usesDatasetChoices }
      for (question in manualChoiceQuestions) {
        val hasColors = question.choices.any { it.colorHex != null }
        val hasImages = question.choices.any { it.image != null }
        assertTrue(
          !(hasColors && hasImages),
          "${example.id} question ${question.name} must not mix colors and images",
        )
        for (choice in question.choices) {
          assertTrue(
            choice.colorHex == null || choice.image == null,
            "${example.id} choice ${choice.value} must not have both color and image",
          )
          if (choice.colorHex != null) totalChoicesWithColor++
          if (choice.image != null) totalChoicesWithImage++
        }
      }
      val roundTripped = roundTrip(imported)
      assertSameQuestions(imported, roundTripped)
    }
    assertTrue(totalChoicesWithColor > 0, "Expected example forms to contain choices with color")
    assertTrue(totalChoicesWithImage > 0, "Expected example forms to contain choices with image")

    val sampleIcon = assertNotNull(ChoiceImages.lookup("jr://images/commodity_type-coffee.png"))
    val customImage = EditorChoiceImage(mimeType = sampleIcon.mimeType, base64 = sampleIcon.base64)
    val base = FormEditorSamples.shadeTreeVisit()
    val withVisualChoices =
      base.copy(
        questions =
          base.questions.map { q ->
            when (q.name) {
              "has_shade_trees" ->
                q.copy(
                  choices =
                    q.choices.mapIndexed { idx, c ->
                      c.copy(colorHex = if (idx == 0) "#2E7D32" else "#C62828", image = null)
                    }
                )
              "observed_issues" ->
                q.copy(
                  choices = q.choices.map { c -> c.copy(colorHex = null, image = customImage) }
                )
              else -> q
            }
          }
      )
    val roundTripped = roundTrip(withVisualChoices)
    assertSameQuestions(withVisualChoices, roundTripped)

    // Two forms with identical question and choice names carry independent custom images without
    // colliding through any shared global registry.
    val secondImage = EditorChoiceImage(mimeType = "image/jpeg", base64 = "/9j/4AAQSkZJRg==")
    val secondForm =
      withVisualChoices.copy(
        formId = "shade_tree_visit_v2",
        questions =
          withVisualChoices.questions.map { q ->
            if (q.name == "observed_issues") {
              q.copy(choices = q.choices.map { c -> c.copy(image = secondImage) })
            } else {
              q
            }
          },
      )
    val secondImported = compileAndImport(secondForm)
    val firstImportedAfterSecond = compileAndImport(withVisualChoices)
    assertSameQuestions(withVisualChoices, firstImportedAfterSecond)
    assertSameQuestions(secondForm, secondImported)
  }
}

private val validationAndCustomRootRelevanceForm =
  """
  form_id: "HouseholdSurvey1"
  title: "Household Survey"
  model {
    primary_instance {
      record_schema {
        name: "HouseholdSurvey"
        title: "Household Survey"
        fields { name: "SurveyorCode" type: TYPE_STRING }
        fields { name: "SurveyorID" type: TYPE_STRING }
        fields { name: "HeadOfHouseholdAge" type: TYPE_INT32 }
        fields { name: "ChildBirthdate" type: TYPE_DATE }
        fields { name: "ChildColors" type: TYPE_SELECT_MULTIPLE }
        fields { name: "Email" type: TYPE_STRING }
      }
    }
    bindings {
      field_path: "SurveyorCode"
      type: TYPE_STRING
      constraint_expression: "string-length(.) >= 2 and string-length(.) <= 8 and regex(., '[A-Za-z]{2}[0-9]{2}')"
      constraint_message: "Invalid code"
    }
    bindings {
      field_path: "SurveyorID"
      type: TYPE_STRING
      relevant_expression: "selected(/HouseholdSurvey/SurveyorCode, '')"
    }
    bindings {
      field_path: "HeadOfHouseholdAge"
      type: TYPE_INT32
      constraint_expression: ". >= 0 and . < 120"
      constraint_message: "Age must be between 0 and 120."
    }
    bindings {
      field_path: "ChildBirthdate"
      type: TYPE_DATE
      constraint_expression: ". <= today()"
      constraint_message: "No future dates"
    }
    bindings {
      field_path: "ChildColors"
      type: TYPE_SELECT_MULTIPLE
      constraint_expression: "count-selected(.) = 2"
      constraint_message: "Pick 2 colors"
    }
    bindings {
      field_path: "Email"
      type: TYPE_STRING
      constraint_expression: "regex(., '^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$')"
    }
  }
  view {
    components {
      control { field_ref: "SurveyorCode" type: CONTROL_INPUT label { text: "Surveyor Code" } }
    }
    components {
      control { field_ref: "SurveyorID" type: CONTROL_INPUT label { text: "Surveyor ID" } }
    }
    components {
      control { field_ref: "HeadOfHouseholdAge" type: CONTROL_INPUT label { text: "Age" } }
    }
    components {
      control { field_ref: "ChildBirthdate" type: CONTROL_INPUT label { text: "Birthdate" } }
    }
    components {
      control {
        field_ref: "ChildColors"
        type: CONTROL_SELECT_MULTIPLE
        label { text: "Colors" }
        choices { value: "red" label { text: "Red" } }
        choices { value: "blue" label { text: "Blue" } }
        choices { value: "green" label { text: "Green" } }
      }
    }
    components { control { field_ref: "Email" type: CONTROL_INPUT label { text: "Email" } } }
  }
  """
    .trimIndent()
