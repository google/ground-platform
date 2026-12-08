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
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.EditorSection

class FormEditorSectionsViewModelTest {
  @Test
  fun sections_addUpdateDeleteAndAssignQuestions() {
    val q1 =
      EditorQuestion(
        key = "q1",
        name = "species",
        label = "Species",
        type = EditorQuestionType.TEXT,
      )
    val q2 =
      EditorQuestion(
        key = "q2",
        name = "height",
        label = "Height",
        type = EditorQuestionType.NUMBER,
      )
    val formFlow =
      MutableStateFlow(
        EditorForm(formId = "sec_test", title = "Sec Test", questions = listOf(q1, q2))
      )
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    try {
      val vm = FormEditorViewModels.standalone(initialForm = formFlow.value)

      // Add section
      val secId = vm.questions.addSection("Trees", repeatable = true)
      assertEquals(1, vm.editor.uiState.value.form.sections.size)
      val sec = vm.editor.uiState.value.form.sections[0]
      assertEquals(secId, sec.id)
      assertEquals("Trees", sec.title)
      assertTrue(sec.repeatable)

      // Assign questions to section
      vm.questions.setQuestionSection(0, secId)
      vm.questions.setQuestionSection("q2", secId)
      assertEquals(secId, vm.editor.uiState.value.form.questions[0].sectionId)
      assertEquals(secId, vm.editor.uiState.value.form.questions[1].sectionId)

      // Update section
      vm.questions.updateSection(secId) { it.copy(repeatCountExpression = "5") }
      assertEquals("5", vm.editor.uiState.value.form.sections[0].repeatCountExpression)

      // Delete section -> unassigns questions
      vm.questions.deleteSection(secId)
      assertEquals(0, vm.editor.uiState.value.form.sections.size)
      assertEquals("", vm.editor.uiState.value.form.questions[0].sectionId)
      assertEquals("", vm.editor.uiState.value.form.questions[1].sectionId)
    } finally {
      scope.cancel()
    }
  }

  @Test
  fun moveQuestion_updatesSectionIdContiguously() {
    val q1 =
      EditorQuestion(
        key = "q1",
        name = "q1",
        label = "Q1",
        type = EditorQuestionType.TEXT,
        sectionId = "",
      )
    val q2 =
      EditorQuestion(
        key = "q2",
        name = "q2",
        label = "Q2",
        type = EditorQuestionType.TEXT,
        sectionId = "sec1",
      )
    val q3 =
      EditorQuestion(
        key = "q3",
        name = "q3",
        label = "Q3",
        type = EditorQuestionType.TEXT,
        sectionId = "sec1",
      )
    val q4 =
      EditorQuestion(
        key = "q4",
        name = "q4",
        label = "Q4",
        type = EditorQuestionType.TEXT,
        sectionId = "",
      )
    val sec = EditorSection(id = "sec1", title = "Section 1")
    val formFlow =
      MutableStateFlow(
        EditorForm(
          formId = "f1",
          title = "F1",
          questions = listOf(q1, q2, q3, q4),
          sections = listOf(sec),
        )
      )
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    try {
      val vm = FormEditorViewModels.standalone(initialForm = formFlow.value)

      // Move q4 into section (move from index 3 up to index 2, delta = -1)
      vm.questions.moveQuestion("q4", -1)
      val q4Moved = vm.editor.uiState.value.form.questions.first { it.key == "q4" }
      assertEquals("sec1", q4Moved.sectionId)

      // Move q2 out of section (move from index 1 to index 0, delta = -1)
      vm.questions.moveQuestion("q2", -1)
      val q2Moved = vm.editor.uiState.value.form.questions.first { it.key == "q2" }
      assertEquals("", q2Moved.sectionId)
    } finally {
      scope.cancel()
    }
  }

  @Test
  fun sections_selectAndDeselectSection() {
    val sec = EditorSection(id = "sec1", title = "Section 1")
    val q1 =
      EditorQuestion(
        key = "q1",
        name = "q1",
        label = "Q1",
        type = EditorQuestionType.TEXT,
        sectionId = "sec1",
      )
    val formFlow =
      MutableStateFlow(
        EditorForm(formId = "f1", title = "F1", questions = listOf(q1), sections = listOf(sec))
      )
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    try {
      val vm = FormEditorViewModels.standalone(initialForm = formFlow.value)

      // Select section
      vm.editor.selectSection("sec1")
      assertEquals("sec1", vm.editor.uiState.value.selectedSectionId)
      assertEquals("sec1", vm.editor.uiState.value.selectedSection?.id)
      assertEquals(null, vm.editor.uiState.value.selectedKey)
      assertFalse(vm.editor.uiState.value.isFormSelected)

      // Select question clears section selection
      vm.editor.select("q1")
      assertEquals(null, vm.editor.uiState.value.selectedSectionId)
      assertEquals("q1", vm.editor.uiState.value.selectedKey)

      // Select section again, then deselect
      vm.editor.selectSection("sec1")
      assertEquals("sec1", vm.editor.uiState.value.selectedSectionId)
      vm.editor.selectSection(null)
      assertEquals(null, vm.editor.uiState.value.selectedSectionId)
      assertTrue(vm.editor.uiState.value.isFormSelected)
    } finally {
      scope.cancel()
    }
  }

  @Test
  fun moveQuestionTo_intoSection_updatesSectionIdAndKeepsContiguous() {
    val q1 =
      EditorQuestion(
        key = "q1",
        name = "q1",
        label = "Q1",
        type = EditorQuestionType.TEXT,
        sectionId = "",
      )
    val q2 =
      EditorQuestion(
        key = "q2",
        name = "q2",
        label = "Q2",
        type = EditorQuestionType.TEXT,
        sectionId = "sec1",
      )
    val q3 =
      EditorQuestion(
        key = "q3",
        name = "q3",
        label = "Q3",
        type = EditorQuestionType.TEXT,
        sectionId = "sec1",
      )
    val q4 =
      EditorQuestion(
        key = "q4",
        name = "q4",
        label = "Q4",
        type = EditorQuestionType.TEXT,
        sectionId = "",
      )
    val sec = EditorSection(id = "sec1", title = "Section 1")
    val formFlow =
      MutableStateFlow(
        EditorForm(
          formId = "f1",
          title = "F1",
          questions = listOf(q1, q2, q3, q4),
          sections = listOf(sec),
        )
      )
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    try {
      val vm = FormEditorViewModels.standalone(initialForm = formFlow.value)

      // Drag q4 into sec1 at target index 1
      vm.questions.moveQuestionTo("q4", 1, targetSectionId = "sec1")
      val questions = vm.editor.uiState.value.form.questions
      assertEquals(listOf("q1", "q4", "q2", "q3"), questions.map { it.key })
      assertEquals("sec1", questions.first { it.key == "q4" }.sectionId)
      // Check section members are contiguous
      val sec1Indices = questions.indices.filter { questions[it].sectionId == "sec1" }
      assertEquals(listOf(1, 2, 3), sec1Indices)
    } finally {
      scope.cancel()
    }
  }

  @Test
  fun moveQuestionTo_outOfSection_clearsSectionId() {
    val q1 =
      EditorQuestion(
        key = "q1",
        name = "q1",
        label = "Q1",
        type = EditorQuestionType.TEXT,
        sectionId = "sec1",
      )
    val q2 =
      EditorQuestion(
        key = "q2",
        name = "q2",
        label = "Q2",
        type = EditorQuestionType.TEXT,
        sectionId = "sec1",
      )
    val q3 =
      EditorQuestion(
        key = "q3",
        name = "q3",
        label = "Q3",
        type = EditorQuestionType.TEXT,
        sectionId = "",
      )
    val sec = EditorSection(id = "sec1", title = "Section 1")
    val formFlow =
      MutableStateFlow(
        EditorForm(
          formId = "f1",
          title = "F1",
          questions = listOf(q1, q2, q3),
          sections = listOf(sec),
        )
      )
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    try {
      val vm = FormEditorViewModels.standalone(initialForm = formFlow.value)

      // Move q1 out of section to end of form
      vm.questions.moveQuestionTo("q1", 2, targetSectionId = "")
      val questions = vm.editor.uiState.value.form.questions
      assertEquals(listOf("q2", "q3", "q1"), questions.map { it.key })
      assertEquals("", questions.first { it.key == "q1" }.sectionId)
      assertEquals("sec1", questions.first { it.key == "q2" }.sectionId)
    } finally {
      scope.cancel()
    }
  }

  @Test
  fun moveQuestionTo_reorderWithinSection_maintainsContiguity() {
    val q1 =
      EditorQuestion(
        key = "q1",
        name = "q1",
        label = "Q1",
        type = EditorQuestionType.TEXT,
        sectionId = "sec1",
      )
    val q2 =
      EditorQuestion(
        key = "q2",
        name = "q2",
        label = "Q2",
        type = EditorQuestionType.TEXT,
        sectionId = "sec1",
      )
    val q3 =
      EditorQuestion(
        key = "q3",
        name = "q3",
        label = "Q3",
        type = EditorQuestionType.TEXT,
        sectionId = "sec1",
      )
    val sec = EditorSection(id = "sec1", title = "Section 1")
    val formFlow =
      MutableStateFlow(
        EditorForm(
          formId = "f1",
          title = "F1",
          questions = listOf(q1, q2, q3),
          sections = listOf(sec),
        )
      )
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    try {
      val vm = FormEditorViewModels.standalone(initialForm = formFlow.value)

      // Reorder q1 to after q3
      vm.questions.moveQuestionTo("q1", 2, targetSectionId = "sec1")
      val questions = vm.editor.uiState.value.form.questions
      assertEquals(listOf("q2", "q3", "q1"), questions.map { it.key })
      assertTrue(questions.all { it.sectionId == "sec1" })
    } finally {
      scope.cancel()
    }
  }
}
