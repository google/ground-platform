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
package org.openforis.collectone.v2.web.ui.formeditor

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.MutableStateFlow
import org.openforis.collectone.v2.app.domain.model.CodeListItem
import org.openforis.collectone.v2.app.domain.model.ConceptAggregation
import org.openforis.collectone.v2.app.domain.model.ConceptDataType
import org.openforis.collectone.v2.app.domain.model.ConceptLink
import org.openforis.collectone.v2.app.domain.model.LibraryConcept
import org.openforis.collectone.v2.app.domain.model.LibraryStatus
import org.openforis.collectone.v2.app.domain.model.LocalizedText
import org.openforis.collectone.v2.app.domain.model.Organization
import org.openforis.collectone.v2.app.domain.model.editor.ChoiceSource
import org.openforis.collectone.v2.app.domain.model.editor.EditorChoice
import org.openforis.collectone.v2.app.domain.model.editor.EditorForm
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.v2.app.domain.usecase.ResolvedLibrary
import org.openforis.collectone.v2.web.domain.model.editor.ImportMatch
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.formeditor_error_enter_label
import org.openforis.collectone.v2.web.resources.formeditor_error_notes_cant_be_linked
import org.openforis.collectone.v2.web.resources.formeditor_error_question_not_found
import org.openforis.collectone.v2.web.ui.surveyeditor.ui

/**
 * What the Form editor puts in a dictionary concept made from a question, and which concepts it
 * offers for the questions of an imported Form.
 */
class FormEditorDictionaryRulesTest {
  private val orgId = "kfs"

  private fun concept(id: String, label: String, type: ConceptDataType) =
    LibraryConcept(
      id = id,
      organizationId = Organization.ALL_USERS_ID,
      label = LocalizedText.en(label),
      dataType = type,
      status = LibraryStatus.STABLE,
    )

  private val plotArea = concept("core.plot_area", "Plot area", ConceptDataType.DECIMAL)
  private val plotName = concept("core.plot_name", "Plot name", ConceptDataType.TEXT)
  private val farmerName = concept("core.farmer_name", "Farmer name", ConceptDataType.TEXT)

  private val library =
    MutableStateFlow(
      FormLibraryContext(
        library =
          ResolvedLibrary(
            organizationId = orgId,
            concepts = listOf(plotArea, plotName, farmerName),
          ),
        organizationName = "Kahawa Farmers",
        canAddToDictionary = true,
      )
    )

  private val added = mutableListOf<LibraryConcept>()

  private var addError: String? = null

  private fun editor(vararg questions: EditorQuestion): FormEditorViewModels =
    FormEditorViewModels.create(
      formKey = FormEditorViewModel.DEFAULT_STANDALONE_FORM_KEY,
      draftEditing =
        StandaloneSurveyDraftEditingRepository(EditorForm("visit", "Visit", questions.toList())),
      libraryFlow = library,
      addOrganizationConcept = { concept ->
        added += concept
        addError
      },
    )

  private fun FormEditorViewModels.question(key: String): EditorQuestion =
    ui.form.questions.first { it.key == key }

  @Test
  fun addLabelToDictionary_numberQuestion_makesASummedConceptDescribedByTheHint() {
    val vm =
      editor(
        EditorQuestion(
          "q1",
          "trees",
          EditorQuestionType.NUMBER,
          "  Trees planted (2024) ",
          hint = " Count every seedling ",
        ),
        EditorQuestion("q2", "area", EditorQuestionType.NUMBER, "Area", decimalPlaces = 2),
      )

    assertNull(vm.conceptLinks.addLabelToDictionary("q1"))
    assertNull(vm.conceptLinks.addLabelToDictionary("q2"))

    assertEquals(
      LibraryConcept(
        id = "org.kfs.trees_planted_2024",
        organizationId = orgId,
        label = LocalizedText.en("Trees planted (2024)"),
        dataType = ConceptDataType.INTEGER,
        description = LocalizedText.en("Count every seedling"),
        aggregation = ConceptAggregation.SUM,
        status = LibraryStatus.DRAFT,
      ),
      added[0],
    )
    assertEquals(ConceptDataType.DECIMAL, added[1].dataType)
    assertEquals(LocalizedText(), added[1].description)
    assertEquals(ConceptLink.to(added[0]), vm.question("q1").conceptLink)
  }

  @Test
  fun addLabelToDictionary_textQuestion_isNotAggregated() {
    val vm = editor(EditorQuestion("q1", "owner", EditorQuestionType.TEXT, "Owner"))

    assertNull(vm.conceptLinks.addLabelToDictionary("q1"))

    assertEquals(ConceptDataType.TEXT, added.single().dataType)
    assertEquals(ConceptAggregation.NONE, added.single().aggregation)
    assertTrue(added.single().codeList.isEmpty())
  }

  @Test
  fun addLabelToDictionary_selectQuestion_codesEachChoiceInOrder() {
    val vm =
      editor(
        EditorQuestion(
          "q1",
          "season",
          EditorQuestionType.SELECT_MULTIPLE,
          "Season",
          choices =
            listOf(
              EditorChoice("main", "Main crop", code = "MAIN"),
              EditorChoice("Fly Crop!", ""),
              EditorChoice("", "Off season"),
              EditorChoice("", ""),
            ),
        )
      )

    assertNull(vm.conceptLinks.addLabelToDictionary("q1"))

    val concept = added.single()
    assertEquals(ConceptDataType.SELECT_MULTIPLE, concept.dataType)
    assertEquals(ConceptAggregation.COUNT_BY_CODE, concept.aggregation)
    assertEquals(
      listOf(
        CodeListItem("MAIN", LocalizedText.en("Main crop")),
        CodeListItem("fly_crop", LocalizedText.en("Fly Crop!")),
        CodeListItem("off_season", LocalizedText.en("Off season")),
        CodeListItem("value", LocalizedText.en("")),
      ),
      concept.codeList,
    )
    assertEquals(
      listOf("MAIN", "fly_crop", "off_season", "value"),
      vm.question("q1").choices.map { it.code },
    )
  }

  @Test
  fun addLabelToDictionary_choicesFromADataset_makeNoCodeList_andKeepTheChoices() {
    val choices = listOf(EditorChoice("a", "A", code = "x"))
    val vm =
      editor(
        EditorQuestion(
          "q1",
          "species",
          EditorQuestionType.SELECT_ONE,
          "Species",
          choices = choices,
          choiceDatasetId = "species",
          choiceSource = ChoiceSource.DATA_TABLE,
        )
      )

    assertNull(vm.conceptLinks.addLabelToDictionary("q1"))

    assertTrue(added.single().codeList.isEmpty())
    assertEquals(ConceptAggregation.COUNT_BY_CODE, added.single().aggregation)
    assertEquals(choices, vm.question("q1").choices)
  }

  @Test
  fun addLabelToDictionary_refusesUnknownQuestionsBlankLabelsAndNotes() {
    val vm =
      editor(
        EditorQuestion("q1", "text", EditorQuestionType.TEXT, "   "),
        EditorQuestion("q2", "note", EditorQuestionType.NOTE, "Read this"),
      )

    assertEquals(
      FormEditorMessage.Resource(Res.string.formeditor_error_question_not_found),
      vm.conceptLinks.addLabelToDictionary("missing"),
    )
    assertEquals(
      FormEditorMessage.Resource(Res.string.formeditor_error_enter_label),
      vm.conceptLinks.addLabelToDictionary("q1"),
    )
    assertEquals(
      FormEditorMessage.Resource(Res.string.formeditor_error_notes_cant_be_linked),
      vm.conceptLinks.addLabelToDictionary("q2"),
    )
    assertTrue(added.isEmpty())
  }

  @Test
  fun addLabelToDictionary_whenTheDictionaryRefusesTheConcept_showsItsErrorAndLinksNothing() {
    addError = "Already exists"
    val vm = editor(EditorQuestion("q1", "owner", EditorQuestionType.TEXT, "Owner"))

    assertEquals(
      FormEditorMessage.Text("Already exists"),
      vm.conceptLinks.addLabelToDictionary("q1"),
    )

    assertNull(vm.question("q1").conceptLink)
  }

  @Test
  fun unlinkConcept_alsoDropsTheChoiceCodes() {
    val vm =
      editor(
        EditorQuestion(
          "q1",
          "season",
          EditorQuestionType.SELECT_ONE,
          "Season",
          choices = listOf(EditorChoice("main", "Main", code = "main"), EditorChoice("fly", "Fly")),
          conceptLink = ConceptLink(plotName.id),
        )
      )

    vm.conceptLinks.unlinkConcept("q1")

    assertNull(vm.question("q1").conceptLink)
    assertEquals(listOf(null, null), vm.question("q1").choices.map { it.code })
  }

  @Test
  fun suggestImportMatches_skipsNotes_fallsBackToTheDataName_andOffersAConceptOnce() {
    val vm =
      editor(
        EditorQuestion("q1", "note", EditorQuestionType.NOTE, "Plot name"),
        EditorQuestion("q2", "farmer_name", EditorQuestionType.TEXT, "Zzyzx qwv"),
        EditorQuestion("q3", "name", EditorQuestionType.TEXT, "Farmer name"),
        EditorQuestion("q4", "plot", EditorQuestionType.TEXT, "Plot name"),
      )

    vm.conceptLinks.suggestImportMatches()

    assertEquals(
      listOf(
        ImportMatch(
          questionKey = "q2",
          questionLabel = "Zzyzx qwv",
          concept = farmerName,
          sourceLabel = library.value.sourceLabel(farmerName),
          isStrong = true,
        ),
        ImportMatch(
          questionKey = "q4",
          questionLabel = "Plot name",
          concept = plotName,
          sourceLabel = library.value.sourceLabel(plotName),
          isStrong = true,
        ),
      ),
      vm.conceptLinks.uiState.value.importMatches,
    )
  }

  @Test
  fun linkImportMatches_linksEveryCheckedQuestionInOneUndoableEdit() {
    val vm =
      editor(
        EditorQuestion("q1", "text", EditorQuestionType.TEXT, "Plot name"),
        EditorQuestion("q2", "text_2", EditorQuestionType.TEXT, "Farmer name"),
        EditorQuestion("q3", "plot_name", EditorQuestionType.TEXT, "Other"),
      )
    vm.conceptLinks.suggestImportMatches()

    vm.conceptLinks.linkImportMatches()

    assertEquals(
      listOf(ConceptLink(plotName.id), ConceptLink(farmerName.id), null),
      vm.ui.form.questions.map { it.conceptLink },
    )
    assertEquals(
      listOf("plot_name_2", "farmer_name", "plot_name"),
      vm.ui.form.questions.map { it.name },
    )
    assertTrue(vm.conceptLinks.uiState.value.importMatches.isEmpty())
    vm.editor.undo()
    assertEquals(listOf(null, null, null), vm.ui.form.questions.map { it.conceptLink })
  }
}
