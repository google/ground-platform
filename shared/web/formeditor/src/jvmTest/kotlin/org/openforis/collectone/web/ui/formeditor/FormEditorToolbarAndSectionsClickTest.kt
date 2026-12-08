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

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.openforis.collectone.app.data.seed.FormEditorSamples
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.web.ui.surveyeditor.formEditorViewModel
import org.openforis.collectone.web.ui.surveyeditor.ui

/** Toolbar, preview, and section click interactions in the Form editor. */
@OptIn(ExperimentalTestApi::class)
class FormEditorToolbarAndSectionsClickTest {
  @Test
  fun previewOverlayTogglesDarkThemeAndScrollsLongFlowList() = withEditor { state ->
    runOnIdle {
      repeat(15) { i ->
        state.questions.addQuestion(EditorQuestionType.LONG_TEXT)
        val key = state.ui.selectedKey!!
        state.questions.updateQuestion(key) { it.copy(label = "Extra step ${i + 1}") }
      }
      state.preview.startPreview()
    }
    waitForIdle()

    // Mobile device preview frame starts in light theme and toggles to dark theme when clicked.
    onNodeWithText("Light").assertExists().performClick()
    waitForIdle()
    onNodeWithText("Dark").assertExists().performClick()
    waitForIdle()
    onNodeWithText("Light").assertExists()

    // Flow preview card keeps its footer buttons visible while scrolling its internal step list.
    onAllNodesWithText("Extra step 15").onLast().performScrollTo().performClick()
    waitForIdle()
    onNodeWithText("Back to editor").assertExists().performClick()
    waitForIdle()
    assertEquals(null, state.preview.previewController.value)
  }

  @Test
  fun previousAndNextButtonsAndOverflowMenuManageQuestionInPropertiesPanel() = withEditor { state ->
    val initialOrder = state.ui.form.questions.map { it.key }
    runOnIdle { state.editor.select("q1") }
    waitForIdle()
    assertEquals("q1", state.ui.selectedKey)

    onAllNodesWithText("Next").onLast().performClick()
    waitForIdle()
    assertEquals("q2", state.ui.selectedKey)
    assertEquals(initialOrder, state.ui.form.questions.map { it.key })

    onNodeWithText("Previous").performClick()
    waitForIdle()
    assertEquals("q1", state.ui.selectedKey)
    assertEquals(initialOrder, state.ui.form.questions.map { it.key })

    // Duplicate and Delete are in the question options overflow menu.
    val initialCount = state.ui.form.questions.size
    onNodeWithContentDescription("Question options").performClick()
    waitForIdle()
    onNodeWithText("Duplicate").performClick()
    waitForIdle()
    assertEquals(initialCount + 1, state.ui.form.questions.size)

    onNodeWithContentDescription("Question options").performClick()
    waitForIdle()
    onNodeWithText("Delete").performClick()
    waitForIdle()
    onNodeWithText("Delete question?").assertExists()
    onNodeWithText(
        "This question will be flagged as deleted. Users will no longer see it once their devices sync, and any data already collected will be preserved."
      )
      .assertExists()
    onNodeWithText("Delete").performClick()
    waitForIdle()
    assertEquals(initialCount, state.ui.form.questions.size)
  }

  @Test
  fun toolbarAddQuestionButtonAddsQuestionAndOverflowMenuConfirmsDeleteForm() =
    runDesktopComposeUiTest(width = 1600, height = 1000) {
      var deleted = false
      val state = formEditorViewModel(FormEditorSamples.shadeTreeVisit())
      setContent {
        MaterialTheme {
          val uiState by state.editor.uiState.collectAsState()
          FormEditorPage(
            viewModels = state,
            isDarkTheme = false,
            onDelete = { deleted = true },
          )
        }
      }
      val initialCount = state.ui.form.questions.size
      onNodeWithText("Add question").performClick()
      waitForIdle()
      onAllNodesWithText("Number").onLast().performClick()
      waitForIdle()
      assertEquals(initialCount + 1, state.ui.form.questions.size)

      // Delete form is inside the More options menu and asks for confirmation.
      onNodeWithContentDescription("More options").performClick()
      waitForIdle()
      onNodeWithText("Download XForms XML").assertExists()
      onNodeWithText("Delete form").performClick()
      waitForIdle()
      onNodeWithText("Delete form?").assertExists()
      onNodeWithText("Cancel").performClick()
      waitForIdle()
      assertEquals(false, deleted)

      onNodeWithContentDescription("More options").performClick()
      waitForIdle()
      onNodeWithText("Delete form").performClick()
      waitForIdle()
      onAllNodesWithText("Delete form").onLast().performClick()
      waitForIdle()
      assertEquals(true, deleted)
    }

  @Test
  fun toolbarUndoAndRedoButtonsRewindAndReplayFormEdits() = withEditor { state ->
    val initialCount = state.ui.form.questions.size
    assertEquals(false, state.ui.canUndo)
    assertEquals(false, state.ui.canRedo)

    onNodeWithText("Add question").performClick()
    waitForIdle()
    onAllNodesWithText("Number").onLast().performClick()
    waitForIdle()
    assertEquals(initialCount + 1, state.ui.form.questions.size)
    assertEquals(true, state.ui.canUndo)
    assertEquals(false, state.ui.canRedo)

    onNodeWithContentDescription("Undo").performClick()
    waitForIdle()
    assertEquals(initialCount, state.ui.form.questions.size)
    assertEquals(false, state.ui.canUndo)
    assertEquals(true, state.ui.canRedo)

    onNodeWithContentDescription("Redo").performClick()
    waitForIdle()
    assertEquals(initialCount + 1, state.ui.form.questions.size)
    assertEquals(true, state.ui.canUndo)
    assertEquals(false, state.ui.canRedo)
  }

  @Test
  fun toolbarLanguageSelectorSwitchesActiveLanguageAndEditsLocalizedLabels() =
    runDesktopComposeUiTest(width = 1600, height = 1000) {
      val state =
        formEditorViewModel(
          form = FormEditorSamples.shadeTreeVisit(),
          library =
            org.openforis.collectone.web.ui.formeditor.FormLibraryContext(
              language = "en",
              supportedLanguages = listOf("en", "es"),
            ),
        )
      setContent {
        MaterialTheme {
          val uiState by state.editor.uiState.collectAsState()
          FormEditorPage(
            viewModels = state,
            isDarkTheme = false,
          )
        }
      }
      waitForIdle()

      // Language selector shows English by default.
      onNodeWithContentDescription("Form language: English").assertExists().performClick()
      waitForIdle()
      onNodeWithText("English • Default").assertExists()
      onNodeWithText("Spanish").assertExists().performClick()
      waitForIdle()

      assertEquals("es", state.ui.activeLanguage)
      onNodeWithContentDescription("Form language: Spanish").assertExists()

      // Select Q3 ("has_shade_trees") and verify the properties panel prompts for Spanish labels.
      runOnIdle {
        state.editor.select("q3")
        state.questions.updateQuestionLabel("q3", "¿Hay árboles de sombra?")
        state.choices.updateChoiceLabel("q3", 0, "Sí")
      }
      waitForIdle()

      onAllNodesWithText("¿Hay árboles de sombra?").onFirst().assertExists()
      assertEquals("Are shade trees present?", state.ui.form.find("q3")?.label)
      assertEquals("¿Hay árboles de sombra?", state.ui.form.find("q3")?.labelIn("es", "en"))
      assertEquals("Yes", state.ui.form.find("q3")?.choices?.first()?.label)
      assertEquals("Sí", state.ui.form.find("q3")?.choices?.first()?.labelIn("es", "en"))
    }

  @Test
  fun previewTargetToggleAndFloatingAddQuestionWorkAcrossMobileAndWeb() = withEditor { state ->
    val initialCount = state.ui.form.questions.size
    // Switch to Web layout via the preview header's Mobile/Web toggle.
    onNodeWithText("Web").performClick()
    waitForIdle()
    onNodeWithText("${initialCount} questions • Web layout").assertExists()

    // Floating "Add question" button remains accessible in Web preview mode.
    onNodeWithText("Add question").performClick()
    waitForIdle()
    onAllNodesWithText("Number").onLast().performClick()
    waitForIdle()
    assertEquals(initialCount + 1, state.ui.form.questions.size)
    onNodeWithText("${initialCount + 1} questions • Web layout").assertExists()

    // Switch back to Mobile flow canvas via the preview header's toggle.
    onNodeWithText("Mobile").performClick()
    waitForIdle()
    onNodeWithText("${initialCount + 1} screens •", substring = true).assertExists()
  }

  @Test
  fun singleClickOnGhostQuestionCardAppendsQuestion() =
    withEditor(
      form =
        EditorForm(
          formId = "f_ghost_test",
          title = "Ghost Card Test Form",
          questions =
            listOf(
              EditorQuestion(
                key = "q1",
                name = "q1",
                type = EditorQuestionType.TEXT,
                label = "First question",
              )
            ),
        )
    ) { state ->
      val initialCount = state.ui.form.questions.size
      onNodeWithContentDescription("Add a question at end of flow").performClick()
      waitForIdle()
      onAllNodesWithText("Number").onLast().performClick()
      waitForIdle()
      assertEquals(initialCount + 1, state.ui.form.questions.size)
      assertEquals(EditorQuestionType.NUMBER, state.ui.form.questions.last().type)
    }

  @Test
  fun addQuestionMenuOffersSectionAndCreatesSectionContainer() =
    withEditor(
      form =
        EditorForm(
          formId = "f_section_test",
          title = "Section Test Form",
          questions =
            listOf(
              EditorQuestion(
                key = "q1",
                name = "q1",
                type = EditorQuestionType.TEXT,
                label = "First question",
              )
            ),
        )
    ) { state ->
      val initialCount = state.ui.form.questions.size
      val initialSections = state.ui.form.sections.size
      onNodeWithText("Add question").performClick()
      waitForIdle()
      onAllNodesWithText("Section").onLast().performClick()
      waitForIdle()
      // Section starts empty without auto-added dummy questions
      assertEquals(initialCount, state.ui.form.questions.size)
      assertEquals(initialSections + 1, state.ui.form.sections.size)
      val newSection = state.ui.form.sections.last()
      assertEquals(newSection.id, state.ui.selectedSectionId)
      onNodeWithText("Group of questions in the form flow").assertExists()
      onNodeWithText("Section title").assertExists()

      // Inner ghost card is rendered inside the empty section container, and clicking it adds
      // question with sectionId set
      onNodeWithContentDescription("Add question inside ${newSection.title.ifBlank { "section" }}")
        .assertExists()
        .performClick()
      waitForIdle()
      onAllNodesWithText("Number").onLast().performClick()
      waitForIdle()
      assertEquals(initialCount + 1, state.ui.form.questions.size)
      val addedQuestion = state.ui.form.questions.last()
      assertEquals(newSection.id, addedQuestion.sectionId)
    }

  @Test
  fun singleClickOnSectionContainerSelectsSectionProperties() = withEditor { state ->
    var secId = ""
    runOnIdle {
      secId = state.questions.addSection("Farm Details", repeatable = true)
      state.questions.setQuestionSection("q1", secId)
      state.editor.select("q2")
    }
    waitForIdle()
    assertEquals(null, state.ui.selectedSectionId)
    onAllNodesWithText("Repeated section: Farm Details", substring = true).onFirst().performClick()
    waitForIdle()
    assertEquals(secId, state.ui.selectedSectionId)
    onAllNodesWithText("Repeated section").onFirst().assertExists()
    onNodeWithText("Collectors can add multiple entries.").assertExists()
  }

  @Test
  fun addRepeatedSectionConfigureConditionAndAssignQuestionsInDesigner() = withEditor { state ->
    // Add a Repeated section directly from the Add question menu.
    onNodeWithText("Add question").performClick()
    waitForIdle()
    onAllNodesWithText("Repeated section").onLast().performClick()
    waitForIdle()

    assertEquals(1, state.ui.form.sections.size)
    val secId = state.ui.form.sections.single().id
    assertTrue(state.ui.form.section(secId)!!.repeatable)
    assertEquals(secId, state.ui.selectedSectionId)

    // Assign q4 into the repeated section via the question's Section dropdown.
    runOnIdle { state.editor.select("q4") }
    waitForIdle()
    onNodeWithText("No section").performScrollTo().performClick()
    waitForIdle()
    onAllNodesWithText("Repeated section: Section").onLast().performClick()
    waitForIdle()
    assertEquals(secId, state.ui.form.find("q4")!!.sectionId)

    // Select the section, enable its group condition, and verify the summary renders.
    runOnIdle { state.editor.selectSection(secId) }
    waitForIdle()
    assertEquals(null, state.ui.form.section(secId)!!.relevance)
    runOnIdle { state.questions.enableSectionRelevance(secId) }
    waitForIdle()
    assertTrue(state.ui.form.section(secId)!!.isConditional)
    onNodeWithText("Section only shown when condition met.").assertExists()
    onNodeWithText("Conditional", useUnmergedTree = true).assertExists()

    // Select q4 inside the conditional section and click the link to jump back to its section.
    runOnIdle {
      state.questions.disableRelevance("q4")
      state.editor.select("q4")
    }
    waitForIdle()
    onNodeWithText("Also hidden when its section \"Section\" is hidden.")
      .performScrollTo()
      .performClick()
    waitForIdle()
    assertEquals(secId, state.ui.selectedSectionId)
  }
}
