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
package org.openforis.collectone.web.ui.formeditor

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.openforis.collectone.app.domain.model.editor.ChoiceSource
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EditorChoice
import org.openforis.collectone.app.domain.model.editor.EditorDataset
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.EditorRelevance
import org.openforis.collectone.app.domain.model.editor.FlowEdge
import org.openforis.collectone.app.domain.model.editor.FlowEdgeKind
import org.openforis.collectone.app.domain.model.editor.FormFlowGraph
import org.openforis.collectone.app.domain.model.editor.RelevanceOperator
import org.openforis.collectone.app.domain.model.editor.estimatedMinutes
import org.openforis.collectone.app.domain.model.editor.longestPathQuestionCount
import org.openforis.collectone.app.domain.usecase.ChoiceListImporter
import org.openforis.collectone.web.ui.surveyeditor.ui

class FormEditorViewModelTest {

  @Test
  fun emptyFormHasZeroLongestPathAndZeroEstimatedMinutes() {
    val emptyForm = EditorForm(formId = "empty", title = "Empty", questions = emptyList())
    assertEquals(0, FormFlowGraph.longestPathQuestionCount(emptyForm))
    assertEquals(0, FormFlowGraph.estimatedMinutes(emptyForm))

    val uiState = FormEditorUiState(form = emptyForm)
    assertEquals(0, uiState.longestPathQuestionCount)
    assertEquals(0, uiState.estimatedCompletionMinutes)
    assertFalse(uiState.isFatigueWarning)
  }

  @Test
  fun linearAndConditionalFormsComputeLongestPathAndMinutesAtTwoMinutesPerQuestion() {
    val q1 =
      EditorQuestion(
        key = "q1",
        name = "has_trees",
        type = EditorQuestionType.SELECT_ONE,
        label = "Are trees present?",
        choices = listOf(EditorChoice("yes", "Yes"), EditorChoice("no", "No")),
      )
    val q2 =
      EditorQuestion(
        key = "q2",
        name = "tree_count",
        type = EditorQuestionType.NUMBER,
        label = "How many trees?",
        relevance = EditorRelevance("q1", RelevanceOperator.EQUALS, "yes"),
      )
    val q3 =
      EditorQuestion(
        key = "q3",
        name = "notes",
        type = EditorQuestionType.TEXT,
        label = "Additional notes",
      )
    val form = EditorForm(formId = "f1", title = "Tree survey", questions = listOf(q1, q2, q3))

    assertEquals(3, FormFlowGraph.longestPathQuestionCount(form))
    assertEquals(6, FormFlowGraph.estimatedMinutes(form))

    // Custom DAG edges where slot 2 is bypassed (0 -> 1 -> 3 -> 4) visits only 2 questions.
    val bypassEdges =
      listOf(
        FlowEdge(from = 0, to = 1, kind = FlowEdgeKind.NEXT),
        FlowEdge(from = 1, to = 3, kind = FlowEdgeKind.SKIP),
        FlowEdge(from = 3, to = 4, kind = FlowEdgeKind.NEXT),
      )
    assertEquals(2, FormFlowGraph.longestPathQuestionCount(form, bypassEdges))
    assertEquals(4, FormFlowGraph.estimatedMinutes(form, bypassEdges))
  }

  @Test
  fun fatigueWarningTriggersOnlyWhenLongestPathExceedsTenQuestions() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    try {
      val initialQuestions =
        (1..10).map { i ->
          EditorQuestion(
            key = "q$i",
            name = "field_$i",
            type = EditorQuestionType.TEXT,
            label = "Question $i",
          )
        }
      val formFlow =
        MutableStateFlow(
          EditorForm(formId = "fatigue_test", title = "Survey", questions = initialQuestions)
        )
      val vm = FormEditorViewModels.standalone(initialForm = formFlow.value)

      // Exactly 10 questions -> 20 minutes -> no fatigue warning.
      assertEquals(10, vm.editor.uiState.value.longestPathQuestionCount)
      assertEquals(20, vm.editor.uiState.value.estimatedCompletionMinutes)
      assertFalse(vm.editor.uiState.value.isFatigueWarning)

      // Adding an 11th question -> 22 minutes -> triggers fatigue warning (> 10 questions).
      vm.questions.addQuestion(EditorQuestionType.TEXT)
      assertEquals(11, vm.editor.uiState.value.longestPathQuestionCount)
      assertEquals(22, vm.editor.uiState.value.estimatedCompletionMinutes)
      assertTrue(vm.editor.uiState.value.isFatigueWarning)
    } finally {
      scope.cancel()
    }
  }

  @Test
  fun createDatasetForChoiceQuestion_updatesQuestionBindingAndDatasetKind() {
    val q1 =
      EditorQuestion(
        key = "q1",
        name = "tree_species",
        type = EditorQuestionType.SELECT_ONE,
        label = "Tree Species",
      )
    val formFlow =
      MutableStateFlow(
        EditorForm(formId = "species_form", title = "Species", questions = listOf(q1))
      )
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    try {
      val vm = FormEditorViewModels.standalone(initialForm = formFlow.value)

      vm.choices.createDatasetForChoiceQuestion(0, DatasetKind.MAP_LAYER)
      val updatedQ = vm.editor.uiState.value.form.questions[0]
      assertEquals(ChoiceSource.MAP_LAYER, updatedQ.choiceSource)
      assertEquals("new_dataset", updatedQ.choiceDatasetId)

      vm.choices.createDatasetForChoiceQuestion("q1", DatasetKind.DATA_TABLE)
      val updatedQ2 = vm.editor.uiState.value.form.questions[0]
      assertEquals(ChoiceSource.DATA_TABLE, updatedQ2.choiceSource)
      assertEquals("new_dataset", updatedQ2.choiceDatasetId)
    } finally {
      scope.cancel()
    }
  }

  @Test
  fun cascadingSelects_updatesParentQuestionKeyAndChoiceParentValue() {
    val q1 =
      EditorQuestion(
        key = "country",
        name = "country",
        type = EditorQuestionType.SELECT_ONE,
        label = "Country",
        choices = listOf(EditorChoice("us", "United States"), EditorChoice("ca", "Canada")),
      )
    val q2 =
      EditorQuestion(
        key = "region",
        name = "region",
        type = EditorQuestionType.SELECT_ONE,
        label = "Region",
        choices =
          listOf(
            EditorChoice("ca_state", "California"),
            EditorChoice("on_prov", "Ontario"),
          ),
      )
    val formFlow =
      MutableStateFlow(
        EditorForm(formId = "geo_form", title = "Geography", questions = listOf(q1, q2))
      )
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    try {
      val vm = FormEditorViewModels.standalone(initialForm = formFlow.value)

      // Set parent question key
      vm.choices.updateQuestionParentKey(1, "country")
      assertEquals("country", vm.editor.uiState.value.form.questions[1].parentQuestionKey)

      // Set choice parent value by index
      vm.choices.updateChoiceParentValue(1, 0, "us")
      assertEquals("us", vm.editor.uiState.value.form.questions[1].choices[0].parentValue)

      // Set choice parent value by key
      vm.choices.updateChoiceParentValue("region", 1, "ca")
      assertEquals("ca", vm.editor.uiState.value.form.questions[1].choices[1].parentValue)
    } finally {
      scope.cancel()
    }
  }

  @Test
  fun importQuestionChoices_replacesAndAppendsChoices() {
    val q1 =
      EditorQuestion(
        key = "q1",
        name = "items",
        type = EditorQuestionType.SELECT_ONE,
        label = "Items",
        choices = listOf(EditorChoice("item_1", "Item 1")),
      )
    val formFlow =
      MutableStateFlow(EditorForm(formId = "import_form", title = "Import", questions = listOf(q1)))
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    try {
      val vm = FormEditorViewModels.standalone(initialForm = formFlow.value)

      val importedChoices =
        listOf(
          EditorChoice("apple", "Apple", parentValue = "fruit"),
          EditorChoice("carrot", "Carrot", parentValue = "vegetable"),
        )

      // Append = false -> Replaces choices
      vm.choices.importQuestionChoices(0, importedChoices, append = false)
      assertEquals(2, vm.editor.uiState.value.form.questions[0].choices.size)
      assertEquals("apple", vm.editor.uiState.value.form.questions[0].choices[0].value)
      assertEquals("fruit", vm.editor.uiState.value.form.questions[0].choices[0].parentValue)
      assertEquals("carrot", vm.editor.uiState.value.form.questions[0].choices[1].value)

      // Append = true -> Appends choices
      val additionalChoices = listOf(EditorChoice("banana", "Banana", parentValue = "fruit"))
      vm.choices.importQuestionChoices("q1", additionalChoices, append = true)
      assertEquals(3, vm.editor.uiState.value.form.questions[0].choices.size)
      assertEquals("banana", vm.editor.uiState.value.form.questions[0].choices[2].value)
    } finally {
      scope.cancel()
    }
  }

  @Test
  fun flowLayout_positionsConditionalQuestionsOnBranchLanes() {
    val q1 =
      EditorQuestion(
        key = "q1",
        name = "has_trees",
        label = "Has trees?",
        type = EditorQuestionType.SELECT_ONE,
      )
    val q2 =
      EditorQuestion(
        key = "q2",
        name = "species",
        label = "Species",
        type = EditorQuestionType.TEXT,
        relevance = EditorRelevance("q1", RelevanceOperator.EQUALS, "yes"),
      )
    val q3 =
      EditorQuestion(
        key = "q3",
        name = "notes",
        label = "Notes",
        type = EditorQuestionType.TEXT,
      )
    val form = EditorForm(formId = "f", title = "F", questions = listOf(q1, q2, q3))
    val edges = FormFlowGraph.edges(form)

    val layout =
      org.openforis.collectone.web.ui.formeditor.canvas.FlowLayout(
        form.questions.size,
        edges,
        form,
      )
    // q1 is unconditional: slot 1, row 0
    assertEquals(0, layout.slotRow(1))
    // q2 is conditional on q1: slot 2, branches to row > 0
    assertTrue(layout.slotRow(2) > 0)
    // q3 is unconditional: slot 3, on main trunk row 0
    assertEquals(0, layout.slotRow(3))

    // Layout exposes slotPosition, slotX, slotY, totalWidth, totalHeight
    val pos = layout.slotPosition(1)
    assertEquals(layout.slotX(1), pos.x)
    assertEquals(layout.slotY(1), pos.y)
    assertTrue(layout.totalWidth > layout.slotX(layout.endSlot))
    assertTrue(layout.totalHeight > layout.slotY(2))
  }

  @Test
  fun choiceSourceSwitch_manualToMapLayerToDataTableToManual() {
    val q1 =
      EditorQuestion(
        key = "q1",
        name = "choice_q",
        label = "Choice Question",
        type = EditorQuestionType.SELECT_ONE,
        choices = listOf(EditorChoice("c1", "Choice 1"), EditorChoice("c2", "Choice 2")),
      )
    val mapLayer =
      EditorDataset(
        id = "layer_1",
        displayName = "Farms Layer",
        isMapLayer = true,
        keyProperty = "id",
        labelProperty = "name",
        properties = emptyList(),
      )
    val dataTable =
      EditorDataset(
        id = "table_1",
        displayName = "Species Table",
        isMapLayer = false,
        keyProperty = "id",
        labelProperty = "name",
        properties = emptyList(),
      )
    val formFlow = MutableStateFlow(EditorForm(formId = "f1", title = "F1", questions = listOf(q1)))
    val datasetsFlow = MutableStateFlow(listOf(mapLayer, dataTable))
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    try {
      val vm =
        FormEditorViewModels.standalone(initialForm = formFlow.value, datasets = datasetsFlow.value)

      // Initial: MANUAL
      assertEquals(
        ChoiceSource.MANUAL,
        vm.editor.uiState.value.form.questions[0].effectiveChoiceSource(datasetsFlow.value),
      )
      assertEquals(null, vm.editor.uiState.value.form.questions[0].choiceDatasetId)

      // Switch to MAP_LAYER
      vm.choices.setChoiceSource("q1", ChoiceSource.MAP_LAYER)
      val qMap = vm.editor.uiState.value.form.questions[0]
      assertEquals(ChoiceSource.MAP_LAYER, qMap.choiceSource)
      assertEquals("layer_1", qMap.choiceDatasetId)
      assertEquals(ChoiceSource.MAP_LAYER, qMap.effectiveChoiceSource(datasetsFlow.value))
      assertTrue(qMap.usesDatasetChoices)

      // Switch to DATA_TABLE
      vm.choices.setChoiceSource("q1", ChoiceSource.DATA_TABLE)
      val qTable = vm.editor.uiState.value.form.questions[0]
      assertEquals(ChoiceSource.DATA_TABLE, qTable.choiceSource)
      assertEquals("table_1", qTable.choiceDatasetId)
      assertEquals(ChoiceSource.DATA_TABLE, qTable.effectiveChoiceSource(datasetsFlow.value))
      assertTrue(qTable.usesDatasetChoices)

      // Switch BACK to MANUAL (bug fix verification!)
      vm.choices.setChoiceSource("q1", ChoiceSource.MANUAL)
      val qManual = vm.editor.uiState.value.form.questions[0]
      assertEquals(ChoiceSource.MANUAL, qManual.choiceSource)
      assertEquals(null, qManual.choiceDatasetId)
      assertEquals(ChoiceSource.MANUAL, qManual.effectiveChoiceSource(datasetsFlow.value))
      assertFalse(qManual.usesDatasetChoices)
    } finally {
      scope.cancel()
    }
  }

  @Test
  fun choiceImport_fromCsvAndTxtWithRealContent() {
    val q1 =
      EditorQuestion(
        key = "q1",
        name = "tree_species",
        label = "Tree Species",
        type = EditorQuestionType.SELECT_ONE,
        choices = listOf(EditorChoice("oak", "Oak")),
      )
    val formFlow = MutableStateFlow(EditorForm(formId = "f1", title = "F1", questions = listOf(q1)))
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    try {
      val vm = FormEditorViewModels.standalone(initialForm = formFlow.value)

      // Real CSV content with headers: value, label, parent
      val csvContent =
        """
        value,label,parent
        pine,Pine Tree,evergreen
        maple,Maple Tree,deciduous
        birch,Birch Tree,deciduous
        """
          .trimIndent()
      val csvParsed = ChoiceListImporter.parseChoices(csvContent, "trees.csv")
      assertEquals(3, csvParsed.size)
      assertEquals("pine", csvParsed[0].value)
      assertEquals("Pine Tree", csvParsed[0].label)
      assertEquals("evergreen", csvParsed[0].parentValue)

      // Replace choices (append = false)
      vm.choices.importQuestionChoices("q1", csvParsed, append = false)
      val qAfterReplace = vm.editor.uiState.value.form.questions[0]
      assertEquals(3, qAfterReplace.choices.size)
      assertEquals("pine", qAfterReplace.choices[0].value)
      assertEquals("maple", qAfterReplace.choices[1].value)
      assertEquals("birch", qAfterReplace.choices[2].value)

      // Real plain text content (one item per line)
      val txtContent =
        """
        Cedar
        Spruce
        """
          .trimIndent()
      val txtParsed = ChoiceListImporter.parseChoices(txtContent, "additional.txt")
      assertEquals(2, txtParsed.size)
      assertEquals("cedar", txtParsed[0].value)
      assertEquals("Cedar", txtParsed[0].label)

      // Append choices (append = true)
      vm.choices.importQuestionChoices("q1", txtParsed, append = true)
      val qAfterAppend = vm.editor.uiState.value.form.questions[0]
      assertEquals(5, qAfterAppend.choices.size)
      assertEquals("cedar", qAfterAppend.choices[3].value)
      assertEquals("spruce", qAfterAppend.choices[4].value)
    } finally {
      scope.cancel()
    }
  }

  @Test
  fun importQuestionChoices_replacesDefaultPlaceholdersEvenOnAppend() {
    val q =
      EditorQuestion(
        key = "q_select",
        name = "q_select",
        label = "Select Question",
        type = EditorQuestionType.SELECT_ONE,
        choices =
          listOf(
            org.openforis.collectone.app.domain.model.editor.EditorChoice(
              "option_1",
              "Option 1",
            ),
            org.openforis.collectone.app.domain.model.editor.EditorChoice(
              "option_2",
              "Option 2",
            ),
          ),
      )
    val formFlow = MutableStateFlow(EditorForm(formId = "f1", title = "F1", questions = listOf(q)))
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    try {
      val vm = FormEditorViewModels.standalone(initialForm = formFlow.value)

      val imported =
        listOf(
          org.openforis.collectone.app.domain.model.editor.EditorChoice("apple", "Apple"),
          org.openforis.collectone.app.domain.model.editor.EditorChoice("banana", "Banana"),
        )
      // Even with append = true, placeholder choices option_1 and option_2 are replaced cleanly
      vm.choices.importQuestionChoices("q_select", imported, append = true)
      val updatedChoices = vm.editor.uiState.value.form.questions.first().choices
      assertEquals(2, updatedChoices.size)
      assertEquals("apple", updatedChoices[0].value)
      assertEquals("banana", updatedChoices[1].value)
    } finally {
      scope.cancel()
    }
  }
}
