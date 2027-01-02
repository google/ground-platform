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
package org.openforis.collectone.web.ui.formeditor.webpreview

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.dragAndDrop
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.openforis.collectone.app.domain.model.FormAvailability
import org.openforis.collectone.app.domain.model.editor.EditorChoice
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.FormPreviewTarget
import org.openforis.collectone.ui.AppTheme
import org.openforis.collectone.web.ui.formeditor.FormEditorPage
import org.openforis.collectone.web.ui.formeditor.canvas.ScreenInlineEditActions
import org.openforis.collectone.web.ui.formeditor.withEditor
import org.openforis.collectone.web.ui.surveyeditor.formEditorViewModel
import org.openforis.collectone.web.ui.surveyeditor.ui

/** Verifies realistic web-form cards, inline editing, drag reordering, and focus sync. */
@OptIn(ExperimentalTestApi::class)
class WebLayoutInlineEditUiTest {

  private fun sampleWebChoiceForm(): EditorForm =
    EditorForm(
      formId = "web_cascades",
      title = "Cascades",
      availability = FormAvailability.BOTH,
      questions =
        listOf(
          EditorQuestion(
            key = "q1",
            name = "primary_color",
            type = EditorQuestionType.SELECT_ONE,
            label = "Red or yellow?",
            choices =
              listOf(
                EditorChoice("red", "Red"),
                EditorChoice("yellow", "Yellow"),
                EditorChoice("orange", "Orange"),
              ),
          ),
          EditorQuestion(
            key = "q2",
            name = "notes",
            type = EditorQuestionType.TEXT,
            label = "Field notes",
            hint = "Optional comment",
          ),
          EditorQuestion(
            key = "q3",
            name = "site_point",
            type = EditorQuestionType.LOCATION,
            label = "Observation point",
          ),
        ),
    )

  @Test
  fun webCards_renderRealisticWebWidgetsAndOmitQuestionNumberBadges() =
    withEditor(form = sampleWebChoiceForm()) { state ->
      runOnIdle { state.editor.selectPreviewTarget(FormPreviewTarget.WEB) }
      waitForIdle()

      onAllNodesWithText("Q1", useUnmergedTree = true).assertCountEquals(0)
      onAllNodesWithText("Q2", useUnmergedTree = true).assertCountEquals(0)
      onNodeWithText("Enter response...", useUnmergedTree = true).assertExists()
      onNodeWithText("0 / 255", useUnmergedTree = true).assertExists()
      onNodeWithText("No point yet", useUnmergedTree = true).assertExists()
      onNodeWithText("Draw on map", useUnmergedTree = true).assertExists()

      // Interactive "Adjust view" toggle on geometry questions remains functional.
      onNodeWithText("Adjust view", useUnmergedTree = true).performScrollTo().performClick()
      waitForIdle()
      onNodeWithText("Reset view", useUnmergedTree = true).assertExists()
    }

  @Test
  fun headerCard_verticallyCentersDragHandleAndLeftAlignsTypeAndCondition() =
    runDesktopComposeUiTest(width = 420, height = 420) {
      val form = sampleWebChoiceForm()
      setContent {
        AppTheme {
          WebWireframeQuestionCard(
            question = form.questions.first(),
            form = form,
            datasets = emptyList(),
            isSelected = true,
            hasIssues = false,
            isLinked = false,
            showDragHandle = true,
            onClick = {},
            inlineEdit =
              ScreenInlineEditActions(
                onChangeType = {},
                onUpdateLabel = {},
                onUpdateHint = {},
                onUpdateChoiceLabel = { _, _ -> },
                onAddChoice = {},
                onRemoveChoice = {},
                onMoveChoice = { _, _ -> },
              ),
          )
        }
      }

      val dragBounds =
        onNodeWithContentDescription("Drag to reorder", useUnmergedTree = true)
          .fetchSemanticsNode()
          .boundsInRoot
      val typeRowBounds =
        onNodeWithText("Select one", useUnmergedTree = true)
          .fetchSemanticsNode()
          .parent!!
          .boundsInRoot
      val conditionBounds =
        onNodeWithText("Always shown", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

      val expectedCenterY = (typeRowBounds.top + conditionBounds.bottom) / 2f
      assertTrue(
        abs(dragBounds.center.y - expectedCenterY) <= 3f,
        "Drag handle centerY=${dragBounds.center.y} should be near $expectedCenterY",
      )
      assertTrue(
        conditionBounds.left > dragBounds.right,
        "Condition left=${conditionBounds.left} should be right of drag handle right=${dragBounds.right}",
      )
      assertTrue(
        abs(conditionBounds.left - (typeRowBounds.left + 3f)) <= 2f,
        "Condition left=${conditionBounds.left} should align with type content start=${typeRowBounds.left + 3f}",
      )
    }

  @Test
  fun headerTypeDropdown_changesTypeAndRespectsAvailability() =
    runDesktopComposeUiTest(width = 1400, height = 900) {
      val state =
        formEditorViewModel(
          sampleWebChoiceForm().copy(availability = FormAvailability.BOTH, openInGoogleEarth = true)
        )
      state.editor.selectPreviewTarget(FormPreviewTarget.WEB)
      setContent { AppTheme { FormEditorPage(viewModels = state, isDarkTheme = false) } }

      onAllNodesWithText("Select one", useUnmergedTree = true).onFirst().performClick()
      waitForIdle()

      onAllNodesWithText("Point").onLast().assertIsNotEnabled()
      onAllNodesWithText("Select multiple", useUnmergedTree = true).onLast().performClick()
      waitForIdle()

      assertEquals("q1", state.ui.selectedKey)
      assertEquals(EditorQuestionType.SELECT_MULTIPLE, state.ui.form.find("q1")?.type)
    }

  @Test
  fun questionLabelAndHint_editInPlaceAndRevealAddHintOnHover() =
    withEditor(form = sampleWebChoiceForm()) { state ->
      runOnIdle { state.editor.selectPreviewTarget(FormPreviewTarget.WEB) }
      waitForIdle()

      onAllNodesWithText("Add hint…", useUnmergedTree = true).assertCountEquals(0)

      val focusedField = hasSetTextAction() and isFocused()
      onAllNodesWithText("Red or yellow?", useUnmergedTree = true).onFirst().performClick()
      waitForIdle()
      onNode(focusedField, useUnmergedTree = true).performTextReplacement("Pick a warm color")
      onNode(focusedField, useUnmergedTree = true).performKeyInput { pressKey(Key.Enter) }
      waitForIdle()
      assertEquals("Pick a warm color", state.ui.form.find("q1")?.label)

      onAllNodesWithText("Pick a warm color", useUnmergedTree = true).onFirst().performMouseInput {
        enter(center)
      }
      waitForIdle()
      onNodeWithText("Add hint…", useUnmergedTree = true).assertExists().performClick()
      waitForIdle()
      onNode(focusedField, useUnmergedTree = true).performTextInput("Choose the brightest tone")
      onNode(focusedField, useUnmergedTree = true).performKeyInput { pressKey(Key.Enter) }
      waitForIdle()
      assertEquals("Choose the brightest tone", state.ui.form.find("q1")?.hint)

      onAllNodesWithText("Optional comment", useUnmergedTree = true).onFirst().performClick()
      waitForIdle()
      onNode(focusedField, useUnmergedTree = true).performTextReplacement("Add field details")
      onNode(focusedField, useUnmergedTree = true).performKeyInput { pressKey(Key.Enter) }
      waitForIdle()
      assertEquals("Add field details", state.ui.form.find("q2")?.hint)
    }

  @Test
  fun multipleChoiceOptions_editAddDeleteAndReorderInPlace() =
    withEditor(form = sampleWebChoiceForm()) { state ->
      runOnIdle { state.editor.selectPreviewTarget(FormPreviewTarget.WEB) }
      waitForIdle()

      val focusedField = hasSetTextAction() and isFocused()
      onAllNodesWithText("Add option", useUnmergedTree = true).assertCountEquals(0)
      val initialDragHandles =
        onAllNodesWithContentDescription("Drag to reorder", useUnmergedTree = true)
          .fetchSemanticsNodes()
          .size
      val initialRemoveButtons =
        onAllNodesWithContentDescription("Remove choice", useUnmergedTree = true)
          .fetchSemanticsNodes()
          .size

      onAllNodesWithText("Red", useUnmergedTree = true).onFirst().performClick()
      waitForIdle()
      onNode(focusedField, useUnmergedTree = true).performTextReplacement("Crimson")
      onNode(focusedField, useUnmergedTree = true).performKeyInput { pressKey(Key.Enter) }
      waitForIdle()
      assertEquals("Crimson", state.ui.form.find("q1")?.choices?.get(0)?.label)

      onAllNodesWithText("Yellow", useUnmergedTree = true).onFirst().performMouseInput {
        enter(center)
      }
      waitForIdle()
      onAllNodesWithContentDescription("Drag to reorder", useUnmergedTree = true)
        .assertCountEquals(initialDragHandles + 1)
      onAllNodesWithContentDescription("Remove choice", useUnmergedTree = true)
        .assertCountEquals(initialRemoveButtons + 1)
      onAllNodesWithContentDescription("Remove choice", useUnmergedTree = true)
        .onFirst()
        .performClick()
      waitForIdle()
      assertEquals(listOf("Crimson", "Orange"), state.ui.form.find("q1")?.choices?.map { it.label })

      onAllNodesWithText("Red or yellow?", useUnmergedTree = true).onFirst().performMouseInput {
        moveTo(center)
      }
      waitForIdle()
      onNodeWithText("Add option", useUnmergedTree = true).performClick()
      waitForIdle()
      assertEquals(3, state.ui.form.find("q1")?.choices?.size)
      onNode(focusedField, useUnmergedTree = true).performTextInput("Amber")
      onNode(focusedField, useUnmergedTree = true).performKeyInput { pressKey(Key.Enter) }
      waitForIdle()
      assertEquals(
        listOf("Crimson", "Orange", "Amber"),
        state.ui.form.find("q1")?.choices?.map { it.label },
      )

      // Vertical drag on a choice row reorders choices without reordering the question cards.
      onAllNodesWithText("Crimson", useUnmergedTree = true).onFirst().performMouseInput {
        dragAndDrop(center, center + Offset(0f, 110f))
      }
      waitForIdle()
      assertEquals(
        listOf("Orange", "Amber", "Crimson"),
        state.ui.form.find("q1")?.choices?.map { it.label },
      )
      assertEquals(listOf("q1", "q2", "q3"), state.ui.form.questions.map { it.key })
    }

  @Test
  fun questionCardHeader_dragsVerticallyToReorderQuestions() =
    withEditor(
      form =
        EditorForm(
          formId = "web_reorder",
          title = "Reorder",
          availability = FormAvailability.BOTH,
          questions =
            listOf(
              EditorQuestion("q1", "first", EditorQuestionType.TEXT, "First question"),
              EditorQuestion("q2", "second", EditorQuestionType.TEXT, "Second question"),
              EditorQuestion("q3", "third", EditorQuestionType.TEXT, "Third question"),
            ),
        )
    ) { state ->
      runOnIdle { state.editor.selectPreviewTarget(FormPreviewTarget.WEB) }
      waitForIdle()

      onAllNodesWithContentDescription("Drag to reorder", useUnmergedTree = true)
        .onFirst()
        .performMouseInput { dragAndDrop(center, center + Offset(0f, 220f)) }
      waitForIdle()

      assertEquals(listOf("q2", "q1", "q3"), state.ui.form.questions.map { it.key })
      assertEquals("q1", state.ui.selectedKey)
    }

  @Test
  fun focusSyncsBetweenWebCanvasFieldsAndPropertiesPanel() =
    withEditor(form = sampleWebChoiceForm()) { state ->
      runOnIdle { state.editor.selectPreviewTarget(FormPreviewTarget.WEB) }
      waitForIdle()
      val focusedField = hasSetTextAction() and isFocused()

      onAllNodesWithText("Select one", useUnmergedTree = true).onFirst().performClick()
      waitForIdle()
      onNodeWithTag("synced-property-field-type", useUnmergedTree = true).assertExists()
      onAllNodesWithText("Select one", useUnmergedTree = true).onLast().performClick()
      waitForIdle()
      onNodeWithTag("synced-property-field-type", useUnmergedTree = true).assertDoesNotExist()

      onAllNodesWithText("Red or yellow?", useUnmergedTree = true).onFirst().performClick()
      waitForIdle()
      onNodeWithTag("synced-property-field-label", useUnmergedTree = true).assertExists()
      onNode(focusedField, useUnmergedTree = true).performKeyInput { pressKey(Key.Enter) }
      waitForIdle()
      onNodeWithTag("synced-property-field-label", useUnmergedTree = true).assertDoesNotExist()

      onAllNodesWithText("Optional comment", useUnmergedTree = true).onFirst().performClick()
      waitForIdle()
      onNodeWithTag("synced-property-field-hint", useUnmergedTree = true).assertExists()
      onNode(focusedField, useUnmergedTree = true).performKeyInput { pressKey(Key.Enter) }
      waitForIdle()
      onNodeWithTag("synced-property-field-hint", useUnmergedTree = true).assertDoesNotExist()

      onAllNodesWithText("Orange", useUnmergedTree = true).onFirst().performClick()
      waitForIdle()
      onNodeWithTag("synced-property-field-choice-2", useUnmergedTree = true).assertExists()
      onNode(focusedField, useUnmergedTree = true).performKeyInput { pressKey(Key.Enter) }
      waitForIdle()
      onNodeWithTag("synced-property-field-choice-2", useUnmergedTree = true).assertDoesNotExist()

      onNodeWithText("Hint (optional)").performScrollTo().performClick()
      waitForIdle()
      onNodeWithTag("synced-canvas-field-hint", useUnmergedTree = true).assertExists()

      onAllNodesWithText("Yellow", useUnmergedTree = true).onLast().performScrollTo().performClick()
      waitForIdle()
      onNodeWithTag("synced-canvas-field-choice-1", useUnmergedTree = true).assertExists()
    }

  @Test
  fun readOnlyWebCard_hidesInlineEditingAffordances() =
    runDesktopComposeUiTest(width = 420, height = 420) {
      val form = sampleWebChoiceForm()
      setContent {
        AppTheme {
          WebWireframeQuestionCard(
            question = form.questions.first(),
            form = form,
            datasets = emptyList(),
            isSelected = true,
            hasIssues = false,
            isLinked = false,
            showDragHandle = false,
            onClick = {},
            inlineEdit = null,
          )
        }
      }

      onNodeWithText("Red", useUnmergedTree = true).performMouseInput { enter(center) }
      waitForIdle()

      onAllNodesWithText("Add hint…", useUnmergedTree = true).assertCountEquals(0)
      onAllNodesWithText("Add option", useUnmergedTree = true).assertCountEquals(0)
      onAllNodesWithContentDescription("Remove choice", useUnmergedTree = true).assertCountEquals(0)
      onAllNodesWithContentDescription("Drag to reorder", useUnmergedTree = true)
        .assertCountEquals(0)

      onNodeWithText("Select one", useUnmergedTree = true).performClick()
      waitForIdle()
      onAllNodesWithText("Short text", useUnmergedTree = true).assertCountEquals(0)
      assertFalse(onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty())
    }

  @Test
  fun variableDragTargetIndex_handlesUnequalCardHeights() {
    val bounds = listOf(0f to 140f, 150f to 430f, 440f to 580f)
    // Short card 0 (bottom 140) dragged down by 100px -> bottom 240, still above tall card 1's
    // center (290).
    assertEquals(0, variableDragTargetIndex(from = 0, offset = 100f, bounds = bounds))
    // Dragged down by 160px -> bottom 300 > 290, swaps past tall card 1.
    assertEquals(1, variableDragTargetIndex(from = 0, offset = 160f, bounds = bounds))
    // Tall card 1 (bottom 430) dragged down by 90px -> bottom 520 > short card 2's center (510).
    assertEquals(2, variableDragTargetIndex(from = 1, offset = 90f, bounds = bounds))
    // Short card 2 (top 440) dragged up by -160px -> top 280 < 290, swaps above tall card 1.
    assertEquals(1, variableDragTargetIndex(from = 2, offset = -160f, bounds = bounds))
    // Dragged up by -380px -> top 60 < 70, swaps to index 0.
    assertEquals(0, variableDragTargetIndex(from = 2, offset = -380f, bounds = bounds))
  }

  @Test
  fun hoverWebCard_changesBorderWithoutDimmingCardContents() =
    runDesktopComposeUiTest(width = 400, height = 260) {
      val form = sampleWebChoiceForm()
      setContent {
        AppTheme(darkTheme = false) {
          WebWireframeQuestionCard(
            question = form.questions[1],
            form = form,
            datasets = emptyList(),
            isSelected = false,
            hasIssues = false,
            isLinked = false,
            showDragHandle = true,
            onClick = {},
            inlineEdit = null,
          )
        }
      }
      waitForIdle()
      val idleImage = onRoot().captureToImage().toAwtImage()

      onNodeWithText("Field notes", useUnmergedTree = true).performMouseInput { enter(center) }
      waitForIdle()
      val hoveredImage = onRoot().captureToImage().toAwtImage()

      // Interior card body background stays completely undimmed when hovered.
      assertEquals(idleImage.getRGB(360, 72), hoveredImage.getRGB(360, 72))

      // Card border changes to indicate hover state.
      assertNotEquals(idleImage.getRGB(1, 72), hoveredImage.getRGB(1, 72))
    }

  @Test
  fun exportWebInlinePreviewScreenshotsWhenRequested() {
    val exportDir = System.getenv("WEB_FORM_INLINE_PREVIEW_DIR")?.let(::File) ?: return
    exportDir.mkdirs()
    val form = sampleWebChoiceForm()
    for (dark in listOf(false, true)) {
      val suffix = if (dark) "dark" else "light"
      runDesktopComposeUiTest(width = 1360, height = 860) {
        val state = formEditorViewModel(form)
        state.editor.selectPreviewTarget(FormPreviewTarget.WEB)
        setContent {
          AppTheme(darkTheme = dark) { FormEditorPage(viewModels = state, isDarkTheme = dark) }
        }
        waitForIdle()
        ImageIO.write(
          onRoot().captureToImage().toAwtImage(),
          "png",
          File(exportDir, "web_inline_idle_$suffix.png"),
        )

        onAllNodesWithText("Field notes", useUnmergedTree = true).onFirst().performMouseInput {
          enter(center)
        }
        waitForIdle()
        ImageIO.write(
          onRoot().captureToImage().toAwtImage(),
          "png",
          File(exportDir, "web_inline_hover_unselected_$suffix.png"),
        )

        onAllNodesWithText("Yellow", useUnmergedTree = true).onFirst().performMouseInput {
          moveTo(center)
        }
        waitForIdle()
        ImageIO.write(
          onRoot().captureToImage().toAwtImage(),
          "png",
          File(exportDir, "web_inline_hover_$suffix.png"),
        )

        onAllNodesWithText("Orange", useUnmergedTree = true).onFirst().performClick()
        waitForIdle()
        ImageIO.write(
          onRoot().captureToImage().toAwtImage(),
          "png",
          File(exportDir, "web_inline_sync_$suffix.png"),
        )
      }
    }
  }
}
