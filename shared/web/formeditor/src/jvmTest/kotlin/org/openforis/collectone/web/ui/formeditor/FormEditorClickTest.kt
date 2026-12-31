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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontStyle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.openforis.collectone.app.data.seed.FormEditorSamples
import org.openforis.collectone.app.domain.model.editor.ChoiceSource
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.DateRule
import org.openforis.collectone.app.domain.model.editor.EditorDataset
import org.openforis.collectone.app.domain.model.editor.EditorDatasetRow
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.friendlyDate
import org.openforis.collectone.web.ui.formeditor.properties.AdvancedDisclosure
import org.openforis.collectone.web.ui.surveyeditor.formEditorViewModel
import org.openforis.collectone.web.ui.surveyeditor.ui

/** Every interactive element of the Form editor must respond to a single click or tap. */
@OptIn(ExperimentalTestApi::class)
class FormEditorClickTest {
  @Test
  fun buttonLabelShowsTheFormTitleAsAnItalicHint() = withEditor { state ->
    runOnIdle { state.editor.selectFormSettings() }
    onNodeWithText("Button label").performClick()
    waitForIdle()
    val field = hasSetTextAction() and hasAnyDescendant(hasText("Button label"))
    val hint =
      onNode(hasText("Shade Tree Farm Visit") and hasAnyAncestor(field), useUnmergedTree = true)
    val layouts = mutableListOf<TextLayoutResult>()
    hint.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
    assertEquals(FontStyle.Italic, layouts.single().layoutInput.style.fontStyle)

    onNodeWithText("Button label").performTextInput("Record visit")
    hint.assertDoesNotExist()
    assertEquals("Record visit", state.ui.form.collectDataButtonLabel)
  }

  @Test
  fun singleClickOnScreenCardSelectsQuestion() = withEditor { state ->
    onAllNodesWithText("Are shade trees present?", substring = true, useUnmergedTree = true)
      .onFirst()
      .performClick()
    waitForIdle()
    assertEquals("q3", state.ui.selectedKey)
  }

  @Test
  fun singleClickOnStartNodeOpensFormSettings() = withEditor { state ->
    runOnIdle { state.editor.select("q1") }
    waitForIdle()
    onNodeWithContentDescription("Start: Shade Tree Farm Visit").performClick()
    waitForIdle()
    assertTrue(state.ui.isFormSettingsSelected)

    runOnIdle {
      state.editor.updateCollectDataButtonLabel("Record farm visit")
      state.editor.select("q1")
    }
    waitForIdle()
    onNodeWithContentDescription("Start: Record farm visit").performClick()
    waitForIdle()
    assertTrue(state.ui.isFormSettingsSelected)
  }

  @Test
  fun singleClickOnFormSettingsButtonOpensFormSettings() = withEditor { state ->
    onNodeWithText("Form settings").performClick()
    waitForIdle()
    assertTrue(state.ui.isFormSettingsSelected)
  }

  @Test
  fun singleTapOnAddQuestionAffordanceOpensMenu() = withEditor { state ->
    // Touch input has no hover, so every "+" must already be hit-testable before the first tap.
    onAllNodesWithContentDescription("Add question here")
      .assertCountEquals(state.ui.form.questions.size + 1)
    onAllNodesWithContentDescription("Add question here").onFirst().performTouchInput { click() }
    waitForIdle()
    // The menu popup is composed last; earlier matches are screen cards.
    onAllNodesWithText("Paragraph").onLast().performClick()
    waitForIdle()
    assertEquals(EditorQuestionType.LONG_TEXT, state.ui.form.questions.first().type)
  }

  @Test
  fun clickDuringAutoScrollStillSelects() = withEditor { state ->
    mainClock.autoAdvance = false
    // Selecting an off-screen screen scrolls the canvas to it; a click that lands while that
    // scroll is still running must not be swallowed by the scroll container.
    runOnIdle { state.editor.select("q7") }
    mainClock.advanceTimeByFrame()
    mainClock.advanceTimeByFrame()
    mainClock.advanceTimeBy(32)
    onAllNodesWithText("Observed issues", substring = true, useUnmergedTree = true)
      .onFirst()
      .performTouchInput { click() }
    mainClock.advanceTimeBy(1_000)
    assertEquals("q6", state.ui.selectedKey)
  }

  @Test
  fun mouseClickRightAfterSelectingOffscreenScreenStillSelects() = withEditor { state ->
    mainClock.autoAdvance = false
    runOnIdle { state.editor.select("q7") }
    mainClock.advanceTimeByFrame()
    mainClock.advanceTimeByFrame()
    onNodeWithText("Form settings").performClick()
    mainClock.advanceTimeBy(1_000)
    assertTrue(state.ui.isFormSettingsSelected)
  }

  @Test
  fun singleClickOnChoiceColorSwatchAppliesColor() = withEditor { state ->
    runOnIdle { state.editor.select("q3") }
    waitForIdle()

    // In the "Text only" style, the choice's icon doesn't open a color palette.
    onAllNodesWithContentDescription("Text choice").onFirst().performClick()
    waitForIdle()
    onAllNodesWithContentDescription("Blue").assertCountEquals(0)

    // Switching to "Colors" gives every choice a color, and there's no "No color" option.
    onNodeWithText("Text only").performScrollTo().performClick()
    waitForIdle()
    onNodeWithText("Colors").performClick()
    waitForIdle()
    assertTrue(state.ui.form.find("q3")!!.choices.all { it.colorHex != null })

    onAllNodesWithContentDescription("Choice color: Orange").onFirst().performClick()
    waitForIdle()
    onNodeWithText("No color").assertDoesNotExist()
    onNodeWithContentDescription("Blue").performClick()
    waitForIdle()
    assertEquals("#2278CF", state.ui.form.find("q3")!!.choices[0].colorHex)
  }

  @Test
  fun singleClickOnAdvancedHeaderRevealsName() = withEditor { state ->
    runOnIdle { state.editor.select("q3") }
    waitForIdle()
    // Collapsed by default: the data column name is hidden.
    onAllNodesWithText("Name").assertCountEquals(0)
    onNodeWithContentDescription("Expand advanced").performScrollTo().performClick()
    waitForIdle()
    onNodeWithText("Name").assertExists()
    onNodeWithText("Data column name. Letters, digits, _ . -").assertExists()
    onNodeWithText("Minimum selections").assertDoesNotExist()
    onNodeWithText("Custom XPath rule (optional)").assertExists()
    onNodeWithContentDescription("Collapse advanced").performClick()
    waitForIdle()
    onAllNodesWithText("Name").assertCountEquals(0)
  }

  @Test
  fun advancedSectionAutoExpandsOnInvalidName() = withEditor { state ->
    runOnIdle {
      state.editor.select("q4")
      state.questions.updateQuestion("q4") { it.copy(name = "1 bad name") }
    }
    waitForIdle()
    onNodeWithText("Name").assertExists()
    onNodeWithContentDescription("Advanced settings have errors").assertExists()
    onNodeWithText("Minimum").assertExists()
  }

  @Test
  fun advancedSectionStaysOpenWhenSelectingAnotherQuestion() = withEditor { state ->
    runOnIdle { state.editor.select("q3") }
    waitForIdle()
    onNodeWithContentDescription("Expand advanced").performScrollTo().performClick()
    waitForIdle()
    assertTrue(state.ui.isAdvancedExpanded)
    runOnIdle { state.editor.select("q5") }
    waitForIdle()
    onNodeWithText("Name").assertExists()
    onNodeWithContentDescription("Collapse advanced").assertExists()
  }

  @Test
  fun datePickerStoresIsoDateAndShowsFriendlyDate() = withEditor { state ->
    runOnIdle {
      state.editor.select("q1")
      state.editor.setAdvancedExpanded(true)
      state.questions.updateValidation("q1") { it.copy(dateRule = DateRule.BETWEEN) }
    }
    waitForIdle()
    onNodeWithContentDescription("Pick Earliest date").performScrollTo().performClick()
    waitForIdle()
    // The picker opens on the current month; pick its 15th.
    onAllNodesWithText(" 15, ", substring = true, useUnmergedTree = true).onFirst().performClick()
    onNodeWithText("OK").performClick()
    waitForIdle()
    val expected = java.time.LocalDate.now().withDayOfMonth(15).toString()
    assertEquals(expected, state.ui.form.find("q1")!!.validation?.min)
    onNodeWithText(friendlyDate(expected), useUnmergedTree = true).assertExists()

    onNodeWithContentDescription("Clear Earliest date").performClick()
    waitForIdle()
    assertEquals(null, state.ui.form.find("q1")!!.validation?.min?.ifEmpty { null })
  }

  @Test
  fun dateQuestionCalendarWidgetPicksAndClearsDateInFormRunner() = withEditor { state ->
    runOnIdle { state.preview.startPreview() }
    waitForIdle()

    onNodeWithContentDescription("Select date").performClick()
    waitForIdle()
    onAllNodesWithText(" 15, ", substring = true, useUnmergedTree = true).onFirst().performClick()
    onNodeWithText("OK").performClick()
    waitForIdle()

    val expectedDate = java.time.LocalDate.now().withDayOfMonth(15)
    val expectedIso = expectedDate.toString()
    onNodeWithText(expectedIso, useUnmergedTree = true).assertExists()

    val step =
      state.preview.previewController.value!!.currentStep
        as org.openforis.collectone.ui.FormWizardStep.QuestionStep
    val dateProto = step.control.fieldState.value?.scalar_value?.date_value
    assertEquals(expectedDate.year, dateProto?.year)
    assertEquals(expectedDate.monthValue, dateProto?.month)
    assertEquals(15, dateProto?.day)

    onNodeWithContentDescription("Clear date").performClick()
    waitForIdle()
    val clearedStep =
      state.preview.previewController.value!!.currentStep
        as org.openforis.collectone.ui.FormWizardStep.QuestionStep
    assertTrue(clearedStep.control.fieldState.isEmpty)
  }

  @Test
  fun clickWithSlightMouseMovementSelectsScreen() = withEditor { state ->
    // A real click rarely keeps the mouse perfectly still between press and release.
    onAllNodesWithText("Are shade trees present?", substring = true, useUnmergedTree = true)
      .onFirst()
      .performMouseInput {
        moveTo(center)
        press()
        moveBy(Offset(2f, 1f))
        release()
      }
    waitForIdle()
    assertEquals("q3", state.ui.selectedKey)
  }

  @Test
  fun singleClickOnScreenAfterTypingInLabelSelectsIt() = withEditor { state ->
    runOnIdle { state.editor.select("q1") }
    waitForIdle()
    onNodeWithText("Label").performClick()
    onNodeWithText("Label").performTextInput(" today")
    waitForIdle()
    onAllNodesWithText("Are shade trees present?", substring = true, useUnmergedTree = true)
      .onFirst()
      .performClick()
    waitForIdle()
    assertEquals("q3", state.ui.selectedKey)
  }

  @Test
  fun dragPastSlopStillReordersScreens() = withEditor { state ->
    val firstKey = state.ui.form.questions.first().key
    onAllNodesWithText(
        state.ui.form.questions.first().label,
        substring = true,
        useUnmergedTree = true,
      )
      .onFirst()
      .performMouseInput {
        moveTo(center)
        press()
        repeat(40) { moveBy(Offset(30f, 0f)) }
        release()
      }
    waitForIdle()
    // The first screen moved later.
    assertTrue(state.ui.form.questions.indexOfFirst { it.key == firstKey } > 0)
  }

  @Test
  fun advancedStatusMarkerToggleAndAddRuleWorkInFormProperties() = withEditor { state ->
    runOnIdle {
      AdvancedDisclosure.expanded = true
      state.editor.selectForm()
    }
    waitForIdle()
    assertTrue(!state.ui.form.saveTo.status.enabled)
    onNodeWithText("Set status marker").performScrollTo().performClick()
    waitForIdle()
    assertTrue(state.ui.form.saveTo.status.enabled)
    assertEquals(1, state.ui.form.saveTo.status.rules.size)
    assertEquals("Surveyed", state.ui.form.saveTo.status.rules.single().badge.label)
    assertEquals("Pending", state.ui.form.saveTo.status.defaultBadge.label)

    onNodeWithText("Add status rule").performScrollTo().performClick()
    waitForIdle()
    assertEquals(2, state.ui.form.saveTo.status.rules.size)
    runOnIdle { AdvancedDisclosure.expanded = null }
  }

  @Test
  fun draggingSeparatorResizesRightHandPropertiesPanel() = withEditor { state ->
    val initialWidth = state.ui.sidePanelWidthDp
    // Dragging the separator left widens the right-hand panel.
    onNodeWithContentDescription("Resize side panel").performMouseInput {
      moveTo(center)
      press()
      repeat(5) { moveBy(Offset(-20f, 0f)) }
      release()
    }
    waitForIdle()
    val widenedWidth = state.ui.sidePanelWidthDp
    assertTrue(
      widenedWidth > initialWidth,
      "Expected dragging left to widen right-hand panel ($initialWidth -> $widenedWidth)",
    )

    // Dragging the separator right narrows the right-hand panel.
    onNodeWithContentDescription("Resize side panel").performMouseInput {
      moveTo(center)
      press()
      repeat(5) { moveBy(Offset(20f, 0f)) }
      release()
    }
    waitForIdle()
    assertTrue(
      state.ui.sidePanelWidthDp < widenedWidth,
      "Expected dragging right to narrow right-hand panel ($widenedWidth -> ${state.ui.sidePanelWidthDp})",
    )
  }

  @Test
  fun choiceSourceSegmentedButtonsSwitchBetweenManualAndMapLayer() =
    withEditor(
      datasets =
        listOf(
          EditorDataset(
            id = "sample_plots",
            displayName = "Sample plots",
            isMapLayer = true,
            keyProperty = "plot_id",
            labelProperty = "plot_name",
            properties = emptyList(),
            rows = listOf(EditorDatasetRow("P-1", "Plot 1")),
          )
        )
    ) { state ->
      runOnIdle { state.editor.select("q3") }
      waitForIdle()
      assertEquals(ChoiceSource.MANUAL, state.ui.form.find("q3")?.choiceSource)

      onNodeWithText("Manual list").performScrollTo().performClick()
      waitForIdle()
      onNodeWithText("Map layer").performClick()
      waitForIdle()
      assertEquals(ChoiceSource.MAP_LAYER, state.ui.form.find("q3")?.choiceSource)
      assertEquals("sample_plots", state.ui.form.find("q3")?.choiceDatasetId)

      onAllNodesWithText("Map layer").onFirst().performScrollTo().performClick()
      waitForIdle()
      onNodeWithText("Manual list").performClick()
      waitForIdle()
      assertEquals(ChoiceSource.MANUAL, state.ui.form.find("q3")?.choiceSource)
      assertEquals(null, state.ui.form.find("q3")?.choiceDatasetId)
    }

  @Test
  fun choosingMapLayerWithNoneAvailableOpensCreateFlowAndKeepsMapLayerSelected() =
    runDesktopComposeUiTest(width = 1600, height = 1000) {
      var createRequest: Pair<DatasetKind, String>? = null
      val state = formEditorViewModel(FormEditorSamples.shadeTreeVisit(), datasets = emptyList())
      setContent {
        MaterialTheme {
          val uiState by state.editor.uiState.collectAsState()
          FormEditorPage(
            viewModels = state,
            isDarkTheme = false,
            onCreateChoiceDataset = { kind, questionKey -> createRequest = kind to questionKey },
          )
        }
      }
      runOnIdle { state.editor.select("q3") }
      waitForIdle()

      onNodeWithText("Manual list").performScrollTo().performClick()
      waitForIdle()
      onNodeWithText("Map layer").performClick()
      waitForIdle()

      // Opens the create flow instead of reverting to "Manual list".
      assertEquals(DatasetKind.MAP_LAYER to "q3", createRequest)
      assertEquals(ChoiceSource.MAP_LAYER, state.ui.choiceSourceFor(state.ui.form.find("q3")!!))
      onNodeWithText("No map layers are available in this survey yet.").assertExists()
      onAllNodesWithText("New map layer").assertCountEquals(1)
    }

  @Test
  fun allowAddEntityToggleAndCreateFormForDatasetInChoicesEditor() =
    runDesktopComposeUiTest(width = 1600, height = 1000) {
      var createdDatasetKey: String? = null
      val datasetsFlow =
        kotlinx.coroutines.flow.MutableStateFlow(
          listOf(
            EditorDataset(
              id = "tree_species",
              displayName = "Tree species",
              isMapLayer = true,
              keyProperty = "code",
              labelProperty = "common_name",
              properties = emptyList(),
              rows = listOf(EditorDatasetRow("grevillea", "Silky oak")),
              key = "d_species",
              linkedFormKey = null,
            )
          )
        )
      val state =
        formEditorViewModel(FormEditorSamples.shadeTreeVisit(), datasets = datasetsFlow.value)
      setContent {
        MaterialTheme {
          FormEditorPageWithDatasets(
            state = state,
            datasetsFlow = datasetsFlow,
            hostCallbacks =
              FormEditorHostCallbacks(
                onCreateFormForDataset = { dsKey ->
                  createdDatasetKey = dsKey
                  datasetsFlow.value =
                    datasetsFlow.value.map {
                      if (it.key == dsKey) {
                        it.copy(linkedFormKey = "f_species", linkedFormTitle = "Tree species form")
                      } else {
                        it
                      }
                    }
                }
              ),
          )
        }
      }
      runOnIdle { state.editor.select("q3") }
      waitForIdle()

      onNodeWithText("Manual list").performScrollTo().performClick()
      waitForIdle()
      onNodeWithText("Map layer").performClick()
      waitForIdle()
      assertEquals(false, state.ui.form.find("q3")?.allowAddEntity)

      onNodeWithText("Create form for Tree species").performScrollTo().performClick()
      waitForIdle()
      assertEquals("d_species", createdDatasetKey)
      assertEquals(true, state.ui.form.find("q3")?.allowAddEntity)
    }

  @Test
  fun formCreatedFromMapLayerShowsLinkedInToolbarAndFormProperties() =
    runDesktopComposeUiTest(width = 1600, height = 1000) {
      var openedDatasetId: String? = null
      var unlinkedDatasetKey: String? = null
      val datasetsFlow =
        kotlinx.coroutines.flow.MutableStateFlow(
          listOf(
            EditorDataset(
              id = "coffee_parcels",
              displayName = "Coffee parcels",
              isMapLayer = true,
              keyProperty = "parcel_id",
              labelProperty = "parcel_name",
              properties = emptyList(),
              rows = listOf(EditorDatasetRow("NYR-104", "Gatura Ridge")),
              isLinkedToThisForm = true,
              key = "d1",
              linkedFormKey = "f1",
              linkedFormTitle = "Coffee parcels form",
            )
          )
        )
      val state =
        formEditorViewModel(FormEditorSamples.shadeTreeVisit(), datasets = datasetsFlow.value)
      setContent {
        MaterialTheme {
          FormEditorPageWithDatasets(
            state = state,
            datasetsFlow = datasetsFlow,
            hostCallbacks =
              FormEditorHostCallbacks(
                onCreateDataset = {},
                onOpenDataset = { id -> openedDatasetId = id },
                onUnlinkDataset = { dsKey ->
                  unlinkedDatasetKey = dsKey
                  datasetsFlow.value =
                    datasetsFlow.value.map {
                      if (it.key == dsKey) it.copy(isLinkedToThisForm = false, linkedFormKey = null)
                      else it
                    }
                },
              ),
          )
        }
      }
      waitForIdle()
      // The toolbar shows neither "Create map layer" nor a "Linked to" chip; the link is shown in
      // Form settings.
      onNodeWithText("Create map layer").assertDoesNotExist()
      onAllNodesWithText("Linked to Coffee parcels").assertCountEquals(0)

      // Form properties shows the linked card with "Edit map layer" and "Unlink map layer".
      runOnIdle { state.editor.selectFormSettings() }
      waitForIdle()
      onNodeWithText("Edit map layer").performScrollTo().performClick()
      waitForIdle()
      assertEquals("coffee_parcels", openedDatasetId)

      onNodeWithText("Unlink map layer").performScrollTo().performClick()
      waitForIdle()
      assertEquals("d1", unlinkedDatasetKey)
      onNodeWithText("Create map layer").assertExists()
    }
}
